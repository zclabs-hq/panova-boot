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

package cn.zclabs.panova.infrastructure.tablefilter.compile;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.enums.DataScopeType;
import cn.zclabs.panova.common.filter.*;
import cn.zclabs.panova.infrastructure.datascope.DataScopeOwnershipField;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlCondition;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlParameterMarker;
import cn.zclabs.panova.infrastructure.tablefilter.FilterFieldSource;
import cn.zclabs.panova.infrastructure.tablefilter.FilterScalarType;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterFieldCatalog;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterFieldDefinition;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.ObjectProvider;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * 按 {@link DataResourceMetadata} 字段白名单和归属列编译授权筛选
 * <p>
 * 归属字段由 {@link DataScopeOwnershipField} 提供，取值是范围类型，条件由调用方按范围类型生成；业务字段只接受固定值
 * 不读取表格页面标识或用户筛选开关；条件缺失、没有可用字段，或编译结果为空白、{@code 1 = 1}、{@code 1 = 0} 时返回无行条件
 * 字段、操作符或值校验失败仍抛出异常，不在本类捕获
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-13
 */
@RequiredArgsConstructor
public class ResourceFilterCompiler {

    /**
     * 保存前试编译使用的表别名，结果不会执行
     */
    private static final String VALIDATION_QUALIFIER = "ds_auth";

    /**
     * 保存前试编译时代替归属字段的范围条件，带一个参数以免被当成常量条件，只用于判断条件是否有效
     */
    private static final SqlCondition VALIDATION_SCOPE_CONDITION =
        new SqlCondition("1 = " + SqlParameterMarker.at(0), List.of(1L));

    /**
     * 上限从哪读，没有实现就用代码默认值
     */
    private final ObjectProvider<TableFilterLimitProvider> limitProvider;

    /**
     * 列出资源在角色授权筛选里可选的字段，角色数据权限的字段接口直接返回这份列表
     * <p>
     * 前面是 {@code @DataScopeTable} 的 filterFields 中能对上物理列的业务字段，
     * 后面是默认提供的归属人、所属组织、所属部门；资源在 unsupportedColumns 中声明不支持的维度不会出现
     *
     * @param resource 数据资源
     * @return {@link List} 字段规格，业务字段在前，归属字段在后
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    public List<FilterFieldDefinition> resourceFields(DataResourceMetadata resource) {
        return fieldsOf(resource, resourceBindings(resource));
    }

    /**
     * 编译授权筛选，不依赖表格页面标识或页面权限
     * 别名由调用方从可信 SQL 提供，本方法只检查其是否为空白
     *
     * @param resource        数据资源
     * @param qualifier       调用方已确认可用的 SQL 别名
     * @param filter          授权筛选
     * @param scopeConditions 按范围类型生成归属字段条件，用户没有对应归属时返回无行条件
     * @return {@link SqlCondition} 编译条件；缺少必要输入，或结果为空白或常量条件时返回无行条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    public SqlCondition compileResourceCondition(DataResourceMetadata resource, String qualifier,
                                                 FilterExpression.Group filter,
                                                 Function<DataScopeType, SqlCondition> scopeConditions) {
        return compile(resource, qualifier, filter, scopeConditions);
    }

    /**
     * 保存角色规则前试编译授权筛选，归属字段统一用占位条件代替
     * <p>
     * 结果只用于判断条件是否有效，不随操作者本人有没有组织、部门而变化
     *
     * @param resource 数据资源
     * @param filter   授权筛选
     * @return {@link SqlCondition} 试编译条件；条件无效时返回无行条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    public SqlCondition validateResourceCondition(DataResourceMetadata resource, FilterExpression.Group filter) {
        return compile(resource, VALIDATION_QUALIFIER, filter, _ -> VALIDATION_SCOPE_CONDITION);
    }

    /**
     * 用归属字段和业务白名单编译授权筛选
     *
     * @param resource        数据资源
     * @param qualifier       SQL 别名
     * @param filter          授权筛选
     * @param scopeConditions 按范围类型生成归属字段条件
     * @return {@link SqlCondition} 编译条件；缺少必要输入，或结果为空白或常量条件时返回无行条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private SqlCondition compile(DataResourceMetadata resource, String qualifier, FilterExpression.Group filter,
                                 Function<DataScopeType, SqlCondition> scopeConditions) {
        // 1. 缺少资源、条件或别名时直接拒绝授权，不能退化成不加筛选
        if (resource == null || filter == null || ObjectUtils.isEmpty(filter.getChildren())
            || StringUtils.isBlank(qualifier)) {
            return SqlCondition.noRows();
        }

        // 2. 记下业务字段对应的物理列，规则引用了未登记的列时拒绝；归属字段的条件按范围类型生成，不需要列
        List<ResourceFieldBinding> resourceBindings = resourceBindings(resource);
        Map<String, ResourceFieldBinding> bindings = new LinkedHashMap<>();
        resourceBindings.forEach(binding -> bindings.putIfAbsent(binding.property(), binding));

        // 3. 可用字段和 resourceFields 返回的是同一份，规则只能引用页面上选得到的字段
        Map<String, EffectiveFilterField> fields = new LinkedHashMap<>();
        fieldsOf(resource, resourceBindings)
            .forEach(spec -> fields.putIfAbsent(spec.fieldKey(), toEffectiveField(spec)));
        if (fields.isEmpty()) {
            return SqlCondition.noRows();
        }

        // 4. 编译整棵表达式，结果是空白或常量条件时按无行处理，这类条件起不到限制作用
        ResourceCompilation compilation = new ResourceCompilation(resource.code(), qualifier, fields, bindings, scopeConditions);
        String sql = compilation.compileRoot(filter);
        SqlCondition condition = new SqlCondition(sql, new ArrayList<>(compilation.params));
        if (isIneffectiveAuthorizationCondition(condition)) {
            return SqlCondition.noRows();
        }
        return condition;
    }

    /**
     * 拼出授权筛选的全部可用字段，页面上的字段列表和编译时的可用字段都从这里取，两边始终一致
     *
     * @param resource 数据资源
     * @param bindings 业务白名单的列和类型
     * @return {@link List} 字段规格，业务字段在前，归属字段在后
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static List<FilterFieldDefinition> fieldsOf(DataResourceMetadata resource,
                                                        List<ResourceFieldBinding> bindings) {
        // 业务字段来自开发者在 filterFields 中登记的属性
        Stream<FilterFieldDefinition> businessFields = bindings.stream().map(ResourceFilterCompiler::toDefinition);

        // 归属字段默认提供，unsupportedColumns 声明不支持的维度没有物理列，supportedBy 不会返回对应字段
        Stream<FilterFieldDefinition> ownershipFields = DataScopeOwnershipField.supportedBy(resource)
            .stream().map(ResourceFilterCompiler::toDefinition);

        return Stream.concat(businessFields, ownershipFields).toList();
    }

    /**
     * 一次读取主表元数据，按白名单收集能对上的列和类型
     *
     * @param resource 数据资源
     * @return {@link List} 属性、物理列和类型；没有元数据或白名单时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static List<ResourceFieldBinding> resourceBindings(DataResourceMetadata resource) {
        if (resource == null) {
            return List.of();
        }

        // 1. 外部插件显式声明了物理列绑定时直接使用
        if (ObjectUtils.isNotEmpty(resource.explicitFilterFields())) {
            return resource.explicitFilterFields().stream()
                .filter(field -> StringUtils.isNotBlank(field.column()))
                .map(field -> new ResourceFieldBinding(field.property(), field.column(), field.type()))
                .toList();
        }
        if (ObjectUtils.isEmpty(resource.filterFields())) {
            return List.of();
        }
        TableInfo tableInfo = TableInfoHelper.getTableInfo(resource.entityType());
        if (tableInfo == null) {
            return List.of();
        }

        // 2. 本地实体仅从资源声明的授权字段白名单派生目录，不扩展为主表全部属性
        return resource.filterFields().stream()
            .map(property -> bindingOf(tableInfo, property))
            .filter(Objects::nonNull)
            .filter(binding -> binding.column() != null)
            .toList();
    }

    /**
     * 优先匹配主键属性，再查普通字段；未注册属性返回空值
     *
     * @param tableInfo 资源主表元数据
     * @param property  授权字段对应实体属性
     * @return {@link ResourceFieldBinding} 列和类型，未匹配时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static ResourceFieldBinding bindingOf(TableInfo tableInfo, String property) {
        if (property.equals(tableInfo.getKeyProperty())) {
            return new ResourceFieldBinding(property, tableInfo.getKeyColumn(), tableInfo.getKeyType());
        }
        return tableInfo.getFieldList().stream()
            .filter(field -> property.equals(field.getProperty()))
            .findFirst()
            .map(field -> new ResourceFieldBinding(property, field.getColumn(), field.getPropertyType()))
            .orElse(null);
    }

    /**
     * 按物理列对应的 Java 类型生成可授权字段规格
     *
     * @param binding 属性、物理列和类型
     * @return {@link FilterFieldDefinition} 字段规格
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static FilterFieldDefinition toDefinition(ResourceFieldBinding binding) {
        FilterScalarType scalarType = FilterFieldCatalog.scalarTypeOf(binding.type());
        return FilterFieldDefinition.builder()
            .fieldKey(binding.property())
            .fieldName(binding.property())
            .source(FilterFieldSource.RESULT_FIELD)
            .valueKind(scalarType.getDefaultValueKind())
            .scalarType(scalarType)
            .operators(scalarType.operators())
            .defaultOperator(scalarType.defaultOperator())
            .optionType(FilterOptionType.NONE)
            .sortable(false)
            .submitTarget(FilterSubmitTarget.FILTER)
            .property(binding.property())
            .advancedFilterable(true)
            .build();
    }

    /**
     * 把归属字段转成字段规格，可选值是该字段登记的范围类型
     *
     * @param field 归属字段
     * @return {@link FilterFieldDefinition} 字段规格
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static FilterFieldDefinition toDefinition(DataScopeOwnershipField field) {
        return FilterFieldDefinition.builder()
            .fieldKey(field.name())
            .fieldName(field.name())
            .i18nKey(field.getLabelKey())
            .source(FilterFieldSource.RESULT_FIELD)
            .valueKind(FilterValueKind.OPTION)
            .scalarType(FilterScalarType.TEXT)
            .operators(DataScopeOwnershipField.OPERATORS)
            .defaultOperator(FilterOperator.EQ)
            .optionType(FilterOptionType.FIXED)
            .options(field.getScopeTypes().stream().map(Enum::name).toList())
            .sortable(false)
            .submitTarget(FilterSubmitTarget.FILTER)
            .property(field.name())
            .advancedFilterable(true)
            .build();
    }

    /**
     * 由字段规格生成运行时字段，提交位置固定为筛选表达式
     *
     * @param spec 字段规格
     * @return {@link EffectiveFilterField} 运行时字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static EffectiveFilterField toEffectiveField(FilterFieldDefinition spec) {
        return EffectiveFilterField.builder()
            .spec(spec)
            .operators(spec.operators())
            .submitTarget(FilterSubmitTarget.FILTER)
            .build();
    }

    /**
     * 识别空白条件，以及无参数的常量 {@code 1 = 1}、{@code 1 = 0}
     * 只剥除外围括号和合并空白，不分析任意布尔表达式是否恒真
     *
     * @param condition 编译结果
     * @return {@code boolean} 命中上述空条件形式时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static boolean isIneffectiveAuthorizationCondition(SqlCondition condition) {
        if (condition == null || StringUtils.isBlank(condition.sql())) {
            return true;
        }
        if (!condition.params().isEmpty()) {
            return false;
        }
        String normalized = condition.sql().trim().replaceAll("\\s+", Chars.SPACE);
        // 嵌套空分组会包成 (1 = 1)，同样视为未收紧任何行
        while (normalized.startsWith(Chars.LEFT_PAREN) && normalized.endsWith(Chars.RIGHT_PAREN)) {
            normalized = normalized.substring(1, normalized.length() - 1).trim();
        }
        return SqlCondition.ALL_ROWS_SQL.equalsIgnoreCase(normalized)
            || SqlCondition.NO_ROWS_SQL.equalsIgnoreCase(normalized);
    }

    /**
     * 白名单属性及其物理列和 Java 类型
     *
     * @param property 实体属性
     * @param column   物理列名
     * @param type     属性类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private record ResourceFieldBinding(String property, String column, Class<?> type) {
    }

    /**
     * 把授权筛选编译成当前 SQL 别名上的物理列，参数使用 {@link SqlParameterMarker}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private final class ResourceCompilation extends FilterExpressionCompilation {

        /**
         * 当前 SQL 别名
         */
        private final String qualifier;

        /**
         * 授权字段白名单，键为实体属性
         */
        private final Map<String, ResourceFieldBinding> bindings;

        /**
         * 按范围类型生成归属字段条件
         */
        private final Function<DataScopeType, SqlCondition> scopeConditions;

        /**
         * 按 SQL 出现顺序保存的参数
         */
        private final List<Object> params = new ArrayList<>();

        /**
         * 创建一次授权筛选编译
         *
         * @param tableKey        资源编码
         * @param qualifier       当前 SQL 别名
         * @param fields          白名单字段
         * @param bindings        属性到物理列的白名单
         * @param scopeConditions 按范围类型生成归属字段条件
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        private ResourceCompilation(String tableKey, String qualifier, Map<String, EffectiveFilterField> fields,
                                    Map<String, ResourceFieldBinding> bindings,
                                    Function<DataScopeType, SqlCondition> scopeConditions) {
            super(tableKey, fields, FilterExpressionCompilation.currentLimits(limitProvider), false);
            this.qualifier = qualifier;
            this.bindings = bindings;
            this.scopeConditions = scopeConditions;
        }

        /**
         * 归属字段按选中的范围类型生成条件，等于保留该范围内的记录，不等于排除这些记录；业务字段按原值生成条件
         * <p>
         * 例如“所属部门 等于 本部门及下级”和角色直接选择“本部门及下级”生成的 SQL 相同
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        @Override
        protected String compileCondition(String fieldKey, FilterOperator operator, Object value,
                                          FilterScalarType type, String path) {
            // 业务字段按物理列和原值生成条件
            DataScopeOwnershipField field = DataScopeOwnershipField.find(fieldKey).orElse(null);
            if (field == null) {
                return super.compileCondition(fieldKey, operator, value, type, path);
            }

            // 1. 值必须是该字段登记的范围类型，手填的 ID 或其他字段的范围类型都拒绝
            DataScopeType scopeType = field.scopeTypeOf(value)
                .orElseThrow(() -> invalid("table.filter.value.type.invalid", path));

            // 2. 按范围类型生成条件；用户没有对应的组织或部门时，等于和不等于都不成立，不会因此看到更多数据
            SqlCondition scope = scopeConditions.apply(scopeType);
            if (scope.isNoRows()) {
                return SqlCondition.NO_ROWS_SQL;
            }

            // 3. 范围条件的参数从 0 开始编号，要先按已有参数的数量重编号，再把参数追加到后面
            String sql = Chars.LEFT_PAREN + SqlParameterMarker.rebase(scope.sql(), params.size()) + Chars.RIGHT_PAREN;
            params.addAll(scope.params());

            // 4. 不等于对整个范围条件取反
            return operator == FilterOperator.NE ? "NOT " + sql : sql;
        }

        /**
         * {@inheritDoc}
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        @Override
        protected String bind(Object value) {
            params.add(value);
            return SqlParameterMarker.at(params.size() - 1);
        }

        /**
         * {@inheritDoc}
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        @Override
        protected String column(String fieldKey, String path) {
            ResourceFieldBinding binding = bindings.get(fieldKey);
            String column = binding == null ? null : binding.column();
            if (column == null) {
                logRejection(tableKey, fieldKey, "resource-column-unavailable");
                throw invalid("table.filter.rule.field.not-filterable", path);
            }
            if ("tenant_id".equalsIgnoreCase(column)) {
                logRejection(tableKey, fieldKey, "authorization-tenant-column");
                throw invalid("table.filter.rule.tenant-field.forbidden", path);
            }
            return qualifier + Chars.DOT + column;
        }
    }
}
