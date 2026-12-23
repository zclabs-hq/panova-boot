/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev). All rights reserved.
 *
 * This file is part of Panova and is licensed under the Panova Source License, Version 1.0.
 * Free for personal, non-commercial study and internal, non-production evaluation only.
 * Commercial use, production deployment, and customer delivery require prior authorization.
 *
 * Provided "AS IS", without warranty of any kind.
 * See the LICENSE file in the repository root for full terms and authorization requests.
 */

package cn.zclabs.panova.infrastructure.datascope.registry;

import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.util.CollectionUtils;
import cn.zclabs.panova.infrastructure.datascope.DataScopeColumn;
import cn.zclabs.panova.infrastructure.datascope.DataScopeTable;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlChars;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlIdentifiers;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTableRegistry;
import com.baomidou.mybatisplus.core.metadata.TableFieldInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.annotation.AnnotationUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/**
 * 启动后扫描标注 {@link DataScopeTable} 的 MyBatis 表元数据，校验并建立只读索引
 * 资源编码和表名须唯一，租户忽略表只能登记为 {@code PLATFORM} 资源
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Slf4j
public class DataResourceRegistry implements SmartInitializingSingleton {

    /**
     * 允许用于授权筛选的标量类型白名单，枚举类型额外放行
     */
    private static final Set<Class<?>> FILTER_SCALAR_TYPES = Set.of(
        String.class,
        UUID.class,
        Integer.class,
        int.class,
        Long.class,
        long.class,
        BigDecimal.class,
        Double.class,
        double.class,
        Float.class,
        float.class,
        Boolean.class,
        boolean.class,
        LocalDate.class,
        Instant.class
    );

    /**
     * 不追加统一租户条件的表，这些表只能注册为平台资源
     */
    private final TenantIgnoreTableRegistry tenantIgnoreTableRegistry;

    /**
     * 外部插件补充提供的数据资源
     */
    private final Collection<DataResourceProvider> providers;

    /**
     * 构造仅扫描本地 DO 注解的数据资源注册表
     *
     * @param tenantIgnoreTableRegistry 不追加租户条件的表目录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public DataResourceRegistry(TenantIgnoreTableRegistry tenantIgnoreTableRegistry) {
        this(tenantIgnoreTableRegistry, List.of());
    }

    /**
     * 构造同时支持本地 DO 扫描与外部提供方登记的数据资源注册表
     *
     * @param tenantIgnoreTableRegistry 不追加租户条件的表目录
     * @param providers                 外部数据资源提供方集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public DataResourceRegistry(TenantIgnoreTableRegistry tenantIgnoreTableRegistry,
                                Collection<DataResourceProvider> providers) {
        this.tenantIgnoreTableRegistry = tenantIgnoreTableRegistry;
        this.providers = CollectionUtils.copyList(providers == null ? List.of() : List.copyOf(providers));
    }

    /**
     * 按资源编码发布的不可变索引，编码按原值匹配
     */
    private volatile Map<String, DataResourceMetadata> byCode = Map.of();

    /**
     * 按去除 schema 和引号、转为小写的表名发布的不可变索引
     */
    private volatile Map<String, DataResourceMetadata> byTableName = Map.of();

    /**
     * 规范化表名后查找资源，供 SQL 拦截器判断该表是否受数据范围控制
     *
     * @param tableName 物理表名，可含 schema 或标识符引号；空值不匹配资源
     * @return {@link Optional} 已登记资源；未登记时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public Optional<DataResourceMetadata> findByTableName(String tableName) {
        if (StringUtils.isBlank(tableName)) {
            return Optional.empty();
        }
        return Optional.ofNullable(byTableName.get(normalizeTableName(tableName)));
    }

    /**
     * 按稳定编码原值查找资源，不去除空白或转换大小写
     *
     * @param code 资源编码，空值不匹配资源
     * @return {@link Optional} 已登记资源；未登记时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public Optional<DataResourceMetadata> findByCode(String code) {
        if (StringUtils.isBlank(code)) {
            return Optional.empty();
        }
        return Optional.ofNullable(byCode.get(code));
    }

    /**
     * 按编码取得已登记资源，供不能接受未知资源的授权和字段查询流程使用
     *
     * @param code 资源编码
     * @return {@link DataResourceMetadata} 已登记资源
     * @throws IllegalArgumentException 编码为空或未注册时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public DataResourceMetadata requireByCode(String code) {
        return findByCode(code).orElseThrow(() -> new IllegalArgumentException("未知数据资源：%s".formatted(code)));
    }

    /**
     * 返回全部已登记资源的只读列表，不保证启动扫描顺序
     *
     * @return {@link List} 资源快照，顺序由不可变索引的遍历顺序决定
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public List<DataResourceMetadata> list() {
        return List.copyOf(byCode.values());
    }

    /**
     * 返回已登记表名的只读集合，供拦截器预检 SQL 是否引用受控资源
     *
     * @return {@link Collection} 不含 schema 和标识符引号的小写表名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public Collection<String> tableNames() {
        return byTableName.keySet();
    }

    /**
     * 校验已初始化的 MyBatis 表元数据后发布只读索引，重复或无效声明阻止启动
     * 未进入 TableInfoHelper 的 DO 不参与扫描
     *
     * @throws IllegalStateException 资源编码或表名重复，或资源配置无效时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    @Override
    public void afterSingletonsInstantiated() {
        // 1. 只扫描 MyBatis 已初始化且显式声明数据资源的 DO
        Map<String, DataResourceMetadata> codes = new LinkedHashMap<>();
        Map<String, DataResourceMetadata> tables = new LinkedHashMap<>();
        for (TableInfo tableInfo : TableInfoHelper.getTableInfos()) {
            DataScopeTable annotation = AnnotationUtils.findAnnotation(tableInfo.getEntityType(), DataScopeTable.class);
            if (annotation == null) {
                continue;
            }

            // 2. 校验资源配置及编码、表名的唯一性，任一冲突都中止注册
            DataResourceMetadata resource = freeze(tableInfo, annotation);
            registerUnique(codes, tables, resource);
        }

        // 3. 注册外部插件提供的数据资源，允许无本地实体时仍暴露白名单筛选字段
        for (DataResourceProvider provider : providers) {
            if (provider == null) {
                continue;
            }
            for (DataResourceMetadata provided : ObjectUtils.getIfNull(provider.provide(), List.<DataResourceMetadata>of())) {
                DataResourceMetadata frozen = freezeProvided(provided);
                registerUnique(codes, tables, frozen);
            }
        }

        // 4. 全部资源校验通过后再发布不可变索引，避免配置错误时留下部分注册结果
        byCode = Map.copyOf(codes);
        byTableName = Map.copyOf(tables);
        log.info("数据资源注册完成, resourceCount={}", byCode.size());
    }

    /**
     * 登记单个数据资源到编码与物理表索引，任一重复即中止启动
     *
     * @param codes    编码索引
     * @param tables   物理表名索引
     * @param resource 已冻结数据资源
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static void registerUnique(Map<String, DataResourceMetadata> codes,
                                       Map<String, DataResourceMetadata> tables,
                                       DataResourceMetadata resource) {
        DataResourceMetadata previousCode = codes.putIfAbsent(resource.code(), resource);
        if (previousCode != null) {
            throw new IllegalStateException("数据资源编码重复：%s".formatted(resource.code()));
        }
        DataResourceMetadata previousTable = tables.putIfAbsent(resource.tableName(), resource);
        if (previousTable != null) {
            throw new IllegalStateException("数据资源物理表重复：%s".formatted(resource.tableName()));
        }
    }

    /**
     * 校验并规范化外部提供方声明的数据资源元数据
     *
     * @param provided 提供方原始资源声明
     * @return {@link DataResourceMetadata} 冻结后的数据资源
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private DataResourceMetadata freezeProvided(DataResourceMetadata provided) {
        // 1. 校验资源标识与适用工作区，租户忽略表只能登记为平台资源
        if (provided == null || StringUtils.isBlank(provided.code())
            || StringUtils.isBlank(provided.labelKey()) || StringUtils.isBlank(provided.tableName())) {
            throw new IllegalStateException("外部数据资源编码、展示名称键和物理表名不能为空");
        }
        String tableName = normalizeTableName(provided.tableName());
        if (tenantIgnoreTableRegistry.isIgnored(tableName) && provided.workspace() != WorkspaceType.PLATFORM) {
            throw new IllegalStateException("租户忽略表不能成为数据资源：%s".formatted(tableName));
        }

        // 2. 校验显式声明的授权筛选字段并冻结为不可变元数据
        List<DataResourceFilterField> explicitFields = freezeExplicitFilterFields(tableName, provided.explicitFilterFields());
        List<String> filterProperties = explicitFields.isEmpty()
            ? CollectionUtils.copyList(provided.filterFields())
            : explicitFields.stream().map(DataResourceFilterField::property).distinct().toList();
        return DataResourceMetadata.builder()
            .code(provided.code())
            .labelKey(provided.labelKey())
            .tableName(tableName)
            .entityType(provided.entityType())
            .ownerColumn(provided.ownerColumn())
            .orgColumn(provided.orgColumn())
            .deptColumn(provided.deptColumn())
            .filterFields(filterProperties)
            .explicitFilterFields(explicitFields)
            .workspace(provided.workspace())
            .build();
    }

    /**
     * 校验外部资源显式声明的授权筛选字段及其标量类型并按声明顺序去重
     *
     * @param tableName 物理表名
     * @param fields    显式字段定义列表
     * @return {@link List} 去重校验后的显式字段定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static List<DataResourceFilterField> freezeExplicitFilterFields(String tableName,
                                                                            List<DataResourceFilterField> fields) {
        if (ObjectUtils.isEmpty(fields)) {
            return List.of();
        }
        Map<String, DataResourceFilterField> deduplicated = new LinkedHashMap<>();
        for (DataResourceFilterField field : fields) {
            if (field == null || StringUtils.isBlank(field.property()) || StringUtils.isBlank(field.column())) {
                throw new IllegalStateException("数据资源授权筛选属性与列名不能为空：%s".formatted(tableName));
            }
            requireFilterScalar(tableName, field.property(), field.type());
            deduplicated.putIfAbsent(field.property(), field);
        }
        return List.copyOf(deduplicated.values());
    }

    /**
     * 校验资源声明，将支持的归属属性映射为物理列并保存授权筛选属性
     * 租户忽略表只能登记为 {@code PLATFORM} 资源
     *
     * @param tableInfo  已初始化的 DO 表元数据
     * @param annotation 资源声明
     * @return {@link DataResourceMetadata} 已校验资源
     * @throws IllegalStateException 展示信息、工作区或归属及授权筛选属性配置无效时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private DataResourceMetadata freeze(TableInfo tableInfo, DataScopeTable annotation) {
        // 1. 校验资源标识和适用工作区，租户忽略表只能参与平台资源授权
        if (StringUtils.isBlank(annotation.code()) || StringUtils.isBlank(annotation.labelKey())) {
            throw new IllegalStateException("数据资源编码和展示名称键不能为空：%s".formatted(tableInfo.getEntityType().getName()));
        }
        String tableName = normalizeTableName(tableInfo.getTableName());
        if (tenantIgnoreTableRegistry.isIgnored(tableName) && annotation.workspace() != WorkspaceType.PLATFORM) {
            throw new IllegalStateException("租户忽略表不能成为数据资源：%s".formatted(tableName));
        }

        // 2. 按归属维度查找物理列，只有明确声明不支持的维度才允许缺省
        Set<DataScopeColumn> unsupported = enumSet(annotation.unsupportedColumns());
        String ownerColumn = findColumn(tableInfo, unsupported, annotation.ownerProperty(), DataScopeColumn.OWNER);
        String organizationColumn = findColumn(tableInfo, unsupported, annotation.orgProperty(), DataScopeColumn.ORG);
        String departmentColumn = findColumn(tableInfo, unsupported, annotation.deptProperty(), DataScopeColumn.DEPT);

        // 3. 校验授权筛选字段，再将全部配置保存为资源元数据
        List<String> filterFields = freezeFilterFields(tableInfo, annotation.filterFields());
        return DataResourceMetadata.builder()
            .code(annotation.code())
            .labelKey(annotation.labelKey())
            .tableName(tableName)
            .entityType(tableInfo.getEntityType())
            .ownerColumn(ownerColumn)
            .orgColumn(organizationColumn)
            .deptColumn(departmentColumn)
            .filterFields(filterFields)
            .workspace(annotation.workspace())
            .build();
    }

    /**
     * 按声明顺序去重授权筛选属性，校验本表字段及其标量类型
     * <p>
     * 空数组表示该资源不开放授权筛选，已声明的属性必须存在且类型在白名单内
     *
     * @param tableInfo  DO 表元数据，包含主键和普通字段映射
     * @param properties 注解声明的属性
     * @return {@link List} 去重后的属性名，未声明字段时为空列表
     * @throws IllegalStateException 属性为空、不存在或类型不受支持时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static List<String> freezeFilterFields(TableInfo tableInfo, String[] properties) {
        // 1. 未声明字段时不开放授权筛选，否则按声明顺序保留首次出现的属性
        if (ObjectUtils.isEmpty(properties)) {
            return List.of();
        }
        List<String> fields = Arrays.stream(properties).distinct().toList();

        // 2. 逐项校验属性映射和标量类型，任一无效声明都阻止该资源注册
        for (String property : fields) {
            if (StringUtils.isBlank(property)) {
                throw new IllegalStateException("数据资源授权筛选属性不能为空：%s".formatted(tableInfo.getTableName()));
            }
            requireFilterScalar(tableInfo.getTableName(), property, propertyType(tableInfo, property));
        }
        return fields;
    }

    /**
     * 授权筛选字段只允许使用枚举或白名单中的标量类型
     *
     * @param tableName 物理表名
     * @param property  授权筛选属性名
     * @param type      Java 类型
     * @throws IllegalStateException 字段类型为空或不受支持时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static void requireFilterScalar(String tableName, String property, Class<?> type) {
        if (type == null || (!type.isEnum() && !FILTER_SCALAR_TYPES.contains(type))) {
            throw new IllegalStateException("数据资源授权筛选属性无法映射为标量：%s.%s"
                .formatted(tableName, property));
        }
    }

    /**
     * 查找授权属性的 Java 类型，优先识别主键，未知属性拒绝注册
     *
     * @param tableInfo 持久化表元数据
     * @param property  授权字段对应的实体属性名
     * @return {@link Class} 主键或普通字段的类型
     * @throws IllegalStateException 属性不在主键或普通字段映射中时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static Class<?> propertyType(TableInfo tableInfo, String property) {
        if (property.equals(tableInfo.getKeyProperty())) {
            return tableInfo.getKeyType();
        }
        return tableInfo.getFieldList().stream()
            .filter(field -> property.equals(field.getProperty()))
            .map(TableFieldInfo::getPropertyType)
            .findFirst()
            .orElseThrow(() -> new IllegalStateException(
                "数据资源授权筛选属性不存在：%s.%s".formatted(tableInfo.getTableName(), property)));
    }

    /**
     * 将归属属性绑定到主键或普通字段的物理列，明确不支持的维度不解析列名
     *
     * @param tableInfo   持久化表元数据
     * @param unsupported 资源声明不支持的权限列
     * @param property    显式或默认的实体属性
     * @param scopeColumn 待绑定的权限列角色
     * @return {@link String} 物理列名，明确不支持时为 {@code null}
     * @throws IllegalStateException 支持的归属维度未配置属性或属性不存在时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static String findColumn(TableInfo tableInfo, Set<DataScopeColumn> unsupported,
                                     String property, DataScopeColumn scopeColumn) {
        if (unsupported.contains(scopeColumn)) {
            return null;
        }
        if (StringUtils.isBlank(property)) {
            throw new IllegalStateException("数据权限属性不能为空：%s.%s".formatted(tableInfo.getTableName(), scopeColumn));
        }
        if (property.equals(tableInfo.getKeyProperty())) {
            return tableInfo.getKeyColumn();
        }
        return tableInfo.getFieldList().stream()
            .filter(field -> property.equals(field.getProperty()))
            .map(TableFieldInfo::getColumn)
            .findFirst()
            .orElseThrow(() -> new IllegalStateException(
                "数据资源缺少归属属性：%s.%s -> %s".formatted(tableInfo.getTableName(), scopeColumn, property)));
    }

    /**
     * 将不支持的归属维度复制为独立枚举集合，空数组表示没有豁免维度
     *
     * @param columns 注解中的权限列数组
     * @return {@link Set} 独立的枚举集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static Set<DataScopeColumn> enumSet(DataScopeColumn[] columns) {
        if (ObjectUtils.isEmpty(columns)) {
            return EnumSet.noneOf(DataScopeColumn.class);
        }
        return EnumSet.copyOf(Arrays.asList(columns));
    }

    /**
     * 移除表名的 schema 前缀和标识符引号，再按 Locale.ROOT 转为小写
     * <p>
     * 索引只保留最后一段表名，不同 schema 下的同名表会被当作同一登记键
     *
     * @param tableName 表元数据中的物理表名
     * @return {@link String} 用于资源匹配的表名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static String normalizeTableName(String tableName) {
        String name = tableName.substring(tableName.lastIndexOf(SqlChars.QUALIFIER_SEPARATOR) + 1);
        return SqlIdentifiers.unquote(name).toLowerCase(Locale.ROOT);
    }
}
