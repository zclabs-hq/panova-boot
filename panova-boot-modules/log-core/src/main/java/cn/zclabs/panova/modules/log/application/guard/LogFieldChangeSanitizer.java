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

package cn.zclabs.panova.modules.log.application.guard;

import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceRegistry;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionRegistry;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlIdentifiers;
import cn.zclabs.panova.modules.log.api.dto.DataChangeHistoryItemDTO;
import cn.zclabs.panova.modules.log.domain.model.LogFieldChange;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.google.common.base.CaseFormat;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * 按当前查看人的字段级权限过滤数据变更日志中的 {@link FieldPermissionLevel#HIDDEN} 列，
 * 通过数据资源目录按物理表名桥接字段权限，避免日志模块直接依赖业务模块
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Component
public class LogFieldChangeSanitizer {

    /**
     * 变更明细 JSON 中记录物理列名的键名 {@code field}
     */
    private static final String KEY_FIELD = "field";

    /**
     * 变更明细 JSON 中记录变更前值的键名 {@code before}
     */
    private static final String KEY_BEFORE = "before";

    /**
     * 变更明细 JSON 中记录变更后值的键名 {@code after}
     */
    private static final String KEY_AFTER = "after";

    /**
     * 扩展字段物理列名（小写）
     */
    private static final String EXT_FIELDS_COLUMN = "ext_fields";

    /**
     * 扩展字段 Java 属性名（小写）
     */
    private static final String EXT_FIELDS_PROPERTY = "extfields";

    /**
     * 空变更明细数组 JSON 文本
     */
    private static final String EMPTY_CHANGES_JSON = "[]";

    /**
     * 数据资源目录，用于由物理表名反查资源编码和实体类型
     */
    private final DataResourceRegistry dataResourceRegistry;

    /**
     * 字段权限资源目录，用于获取资源下受控字段定义
     */
    private final FieldPermissionRegistry fieldPermissionRegistry;

    /**
     * 字段级权限授权器，用于获取当前查看人的字段权限级别
     */
    private final FieldPermissionAuthorizer fieldPermissionAuthorizer;

    /**
     * 数据资源目录和字段权限组件可选，缺少组件时保留原字段变更记录
     *
     * @param dataResourceRegistryProvider      数据资源目录提供器
     * @param fieldPermissionRegistryProvider   字段权限目录提供器
     * @param fieldPermissionAuthorizerProvider 字段权限授权器提供器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Autowired
    public LogFieldChangeSanitizer(ObjectProvider<DataResourceRegistry> dataResourceRegistryProvider,
                                   ObjectProvider<FieldPermissionRegistry> fieldPermissionRegistryProvider,
                                   ObjectProvider<FieldPermissionAuthorizer> fieldPermissionAuthorizerProvider) {
        this(
            dataResourceRegistryProvider.getIfAvailable(),
            fieldPermissionRegistryProvider.getIfAvailable(),
            fieldPermissionAuthorizerProvider.getIfAvailable()
        );
    }

    /**
     * 直接传入数据资源目录与字段权限组件构造裁剪器，便于单元测试装配
     *
     * @param dataResourceRegistry      数据资源目录，可为空
     * @param fieldPermissionRegistry   字段权限目录，可为空
     * @param fieldPermissionAuthorizer 字段权限授权器，可为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public LogFieldChangeSanitizer(DataResourceRegistry dataResourceRegistry,
                                   FieldPermissionRegistry fieldPermissionRegistry,
                                   FieldPermissionAuthorizer fieldPermissionAuthorizer) {
        this.dataResourceRegistry = dataResourceRegistry;
        this.fieldPermissionRegistry = fieldPermissionRegistry;
        this.fieldPermissionAuthorizer = fieldPermissionAuthorizer;
    }

    /**
     * 创建不做任何字段裁剪的空实现，适用于不关注字段权限的测试夹具
     *
     * @return {@link LogFieldChangeSanitizer} 空实现裁剪器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public static LogFieldChangeSanitizer passThrough() {
        return new LogFieldChangeSanitizer((DataResourceRegistry) null, null, null);
    }

    /**
     * 查找当前查看人在指定物理表上的裁剪规则，覆盖隐藏固定列和扩展字段可见范围
     *
     * @param tableName 物理表名
     * @return {@link SanitizeRule} 物理表字段裁剪规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public SanitizeRule sanitizeRule(String tableName) {
        // 1. 按物理表名定位数据资源与字段权限资源，依赖缺失或未登记资源时不做裁剪
        if (StringUtils.isBlank(tableName)
            || ObjectUtils.anyNull(dataResourceRegistry, fieldPermissionRegistry, fieldPermissionAuthorizer)) {
            return SanitizeRule.EMPTY;
        }
        Optional<DataResourceMetadata> dataResource = dataResourceRegistry.findByTableName(tableName);
        if (dataResource.isEmpty()) {
            return SanitizeRule.EMPTY;
        }
        Optional<FieldPermissionRegistry.ResourceMetadata> fieldResource =
            fieldPermissionRegistry.findByCode(dataResource.get().code());
        if (fieldResource.isEmpty()) {
            return SanitizeRule.EMPTY;
        }

        // 2. 分离隐藏的固定物理列与 ext.* 动态键，并读取可见自定义字段白名单
        String resourceCode = fieldResource.get().resourceCode();
        Map<String, FieldPermissionLevel> levels = fieldPermissionAuthorizer.getResourceLevels(resourceCode);
        Set<String> hiddenKeys = FieldPermissionAuthorizer.hiddenFieldKeys(levels);
        Map<String, String> propertyToColumn = buildPropertyColumnMap(dataResource.get().entityType());
        Set<String> hiddenCols = new LinkedHashSet<>();
        Set<String> hiddenExtKeys = new LinkedHashSet<>();
        for (String key : hiddenKeys) {
            if (key.startsWith(FieldPermissionAuthorizer.CUSTOM_FIELD_PREFIX)) {
                hiddenExtKeys.add(key);
                continue;
            }
            Optional.ofNullable(columnNameForField(key, propertyToColumn)).ifPresent(hiddenCols::add);
        }
        Optional<Set<String>> visibleExtKeys = fieldPermissionAuthorizer.visibleCustomFieldKeys(resourceCode);
        if (hiddenCols.isEmpty() && hiddenExtKeys.isEmpty() && visibleExtKeys.isEmpty()) {
            return SanitizeRule.EMPTY;
        }
        return new SanitizeRule(Set.copyOf(hiddenCols), visibleExtKeys.map(Set::copyOf), Set.copyOf(hiddenExtKeys));
    }

    /**
     * 按裁剪规则过滤字段变更明细，隐藏固定列并逐键裁剪 {@code ext_fields}
     *
     * @param changes 原始字段变更明细列表
     * @param rule    物理表字段裁剪规则
     * @return {@link List} 裁剪后的字段变更明细列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public List<LogFieldChange> sanitizeFieldChanges(List<LogFieldChange> changes, SanitizeRule rule) {
        if (ObjectUtils.isEmpty(changes) || Objects.isNull(rule) || rule.hasNoRestrictions()) {
            return changes;
        }
        List<LogFieldChange> result = new ArrayList<>(changes.size());
        for (LogFieldChange change : changes) {
            if (Objects.isNull(change) || isHiddenColumn(change.field(), rule.hiddenColumns())) {
                continue;
            }
            if (isExtFieldsColumn(change.field()) && rule.restrictsExtFields()) {
                sanitizeExtDiff(change.before(), change.after(), rule)
                    .map(diff -> LogFieldChange.builder()
                        .field(change.field())
                        .valueType(change.valueType())
                        .before(diff.before())
                        .after(diff.after())
                        .beforePresent(change.beforePresent())
                        .afterPresent(change.afterPresent())
                        .masked(change.masked())
                        .build())
                    .ifPresent(result::add);
                continue;
            }
            result.add(change);
        }
        return result;
    }

    /**
     * 按裁剪规则过滤变更列名数组；{@code ext_fields} 的明细全部被剔除时一并隐藏该列名
     *
     * @param columns          原始列名列表
     * @param rule             物理表字段裁剪规则
     * @param extFieldsVisible 裁剪后的变更明细中是否仍包含 {@code ext_fields}
     * @return {@link List} 过滤后的列名列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public List<String> sanitizeColumnNames(List<String> columns, SanitizeRule rule, boolean extFieldsVisible) {
        if (ObjectUtils.isEmpty(columns) || Objects.isNull(rule) || rule.hasNoRestrictions()) {
            return columns;
        }
        return columns.stream()
            .filter(column -> !isHiddenColumn(column, rule.hiddenColumns()))
            .filter(column -> extFieldsVisible || !rule.restrictsExtFields() || !isExtFieldsColumn(column))
            .toList();
    }

    /**
     * 过滤履历明细和列名，仅在扩展字段仍有可见变更时保留对应列名
     *
     * @param history 履历响应项
     * @param rule    物理表字段裁剪规则
     * @return {@link DataChangeHistoryItemDTO} 当前查看人可见的履历项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public DataChangeHistoryItemDTO sanitizeHistoryItem(DataChangeHistoryItemDTO history, SanitizeRule rule) {
        if (Objects.isNull(history) || Objects.isNull(rule) || rule.hasNoRestrictions()) {
            return history;
        }
        List<?> items = Objects.requireNonNullElse(JsonUtils.fromJsonList(history.getChanges(), Map.class), List.of());
        List<Map<?, ?>> retained = new ArrayList<>(items.size());
        boolean extVisible = false;
        for (Object entry : items) {
            if (!(entry instanceof Map<?, ?> item)) {
                continue;
            }
            String field = Objects.toString(item.get(KEY_FIELD), null);
            if (isHiddenColumn(field, rule.hiddenColumns())) {
                continue;
            }
            if (!rule.restrictsExtFields() || !isExtFieldsColumn(field)) {
                retained.add(item);
                continue;
            }
            Optional<ExtDiff> diff = sanitizeExtDiff(item.get(KEY_BEFORE), item.get(KEY_AFTER), rule);
            if (diff.isEmpty()) {
                continue;
            }
            Map<Object, Object> copy = new LinkedHashMap<>(item);
            copy.put(KEY_BEFORE, diff.get().before());
            copy.put(KEY_AFTER, diff.get().after());
            retained.add(copy);
            extVisible = true;
        }
        if (StringUtils.isNotBlank(history.getChanges())) {
            history.setChanges(retained.isEmpty() ? EMPTY_CHANGES_JSON
                : StringUtils.defaultIfBlank(JsonUtils.toJson(retained), EMPTY_CHANGES_JSON));
        }
        history.setChangedFields(sanitizeColumnNames(history.getChangedFields(), rule, extVisible));
        return history;
    }

    /**
     * 检查裁剪后的变更明细中是否仍包含 {@code ext_fields} 列
     *
     * @param changes 裁剪后的字段变更明细
     * @return {@code boolean} 仍存在可见扩展字段变更时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public static boolean containsExtFieldsChange(List<LogFieldChange> changes) {
        return ObjectUtils.isNotEmpty(changes) && changes.stream()
            .anyMatch(change -> Objects.nonNull(change) && isExtFieldsColumn(change.field()));
    }

    /**
     * 复用统一解析逻辑裁剪 {@code ext_fields} 前后快照；任一侧无法解析或裁剪后无可见差异时返回空
     *
     * @param rawBefore 原始变更前值
     * @param rawAfter  原始变更后值
     * @param rule      物理表裁剪规则
     * @return {@link Optional} 仍有可见差异的 {@code before}/{@code after} 映射对
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private static Optional<ExtDiff> sanitizeExtDiff(Object rawBefore, Object rawAfter, SanitizeRule rule) {
        // 1. 分别解析并裁剪前后扩展字段，任一侧损坏或非对象则整体隐藏
        Set<String> visibleExtKeys = rule.visibleExtKeys().orElse(null);
        Optional<Map<String, Object>> beforeOpt = FieldPermissionAuthorizer.parseAndFilterExtFields(
            rawBefore, visibleExtKeys, rule.hiddenExtKeys());
        Optional<Map<String, Object>> afterOpt = FieldPermissionAuthorizer.parseAndFilterExtFields(
            rawAfter, visibleExtKeys, rule.hiddenExtKeys());
        if (beforeOpt.isEmpty() || afterOpt.isEmpty()) {
            return Optional.empty();
        }
        // 2. 两侧为空或裁剪后完全一致，说明本次变更只涉及隐藏键，直接隐藏整条明细
        Map<String, Object> before = beforeOpt.get();
        Map<String, Object> after = afterOpt.get();
        if (Objects.equals(before, after)) {
            return Optional.empty();
        }
        return Optional.of(new ExtDiff(before, after));
    }

    /**
     * 判断物理列名是否属于扩展字段列
     *
     * @param columnName 原始物理列名
     * @return {@code boolean} 命中 {@code ext_fields} 或 {@code extFields} 时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private static boolean isExtFieldsColumn(String columnName) {
        String normalized = normalizeColumnName(columnName);
        return EXT_FIELDS_COLUMN.equals(normalized) || EXT_FIELDS_PROPERTY.equals(normalized);
    }

    /**
     * 构建实体的属性名到数据库列名映射，MyBatis 元数据不可用时返回空映射，由调用方按字段名推算列名
     *
     * @param entityType 实体 DO 类型
     * @return {@link Map} 属性名到数据库列名的映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static Map<String, String> buildPropertyColumnMap(Class<?> entityType) {
        if (Objects.isNull(entityType)) {
            return Map.of();
        }
        TableInfo tableInfo = TableInfoHelper.getTableInfo(entityType);
        if (Objects.isNull(tableInfo)) {
            return Map.of();
        }
        Map<String, String> map = new HashMap<>();
        if (StringUtils.isNotBlank(tableInfo.getKeyProperty()) && StringUtils.isNotBlank(tableInfo.getKeyColumn())) {
            map.put(tableInfo.getKeyProperty(), tableInfo.getKeyColumn());
        }
        tableInfo.getFieldList().stream()
            .filter(fieldInfo -> StringUtils.isNotBlank(fieldInfo.getProperty())
                && StringUtils.isNotBlank(fieldInfo.getColumn()))
            .forEach(fieldInfo -> map.put(fieldInfo.getProperty(), fieldInfo.getColumn()));
        return map;
    }

    /**
     * 将受控字段键转换为规范化的小写物理列名，优先取 MyBatis 列映射，未配置映射时将驼峰字段名转为下划线列名
     *
     * @param fieldKey         受控字段属性名
     * @param propertyToColumn 属性到列映射表
     * @return {@link String} 规范化后的小写物理列名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static String columnNameForField(String fieldKey, Map<String, String> propertyToColumn) {
        if (StringUtils.isBlank(fieldKey)) {
            return null;
        }
        String mapped = propertyToColumn.get(fieldKey);
        String raw = StringUtils.isNotBlank(mapped)
            ? mapped
            : CaseFormat.LOWER_CAMEL.to(CaseFormat.LOWER_UNDERSCORE, fieldKey);
        return normalizeColumnName(raw);
    }

    /**
     * 判断日志记录中的列名是否命中隐藏列集合
     *
     * @param columnName    日志中的物理列名
     * @param hiddenColumns 隐藏列名集合
     * @return {@code boolean} 命中隐藏列时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static boolean isHiddenColumn(String columnName, Set<String> hiddenColumns) {
        String normalized = normalizeColumnName(columnName);
        return Objects.nonNull(normalized) && hiddenColumns.contains(normalized);
    }

    /**
     * 去掉数据库标识符引号并按 {@link Locale#ROOT} 转为小写，使同一列名的不同写法可以匹配
     *
     * @param columnName 原始物理列名
     * @return {@link String} 规范化后的小写列名，输入为空白时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static String normalizeColumnName(String columnName) {
        if (StringUtils.isBlank(columnName)) {
            return null;
        }
        return SqlIdentifiers.unquote(columnName.trim()).toLowerCase(Locale.ROOT);
    }

    /**
     * 扩展字段前后快照的可见裁剪结果
     *
     * @param before 裁剪后的变更前值
     * @param after  裁剪后的变更后值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private record ExtDiff(Map<String, Object> before, Map<String, Object> after) {
    }

    /**
     * 物理表字段变更日志裁剪规则
     *
     * @param hiddenColumns  隐藏的固定物理列名集合（小写）
     * @param visibleExtKeys 可见自定义字段原始键白名单，为空表示未接管动态目录
     * @param hiddenExtKeys  隐藏的自定义字段权限键，保留 {@code ext.} 前缀
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public record SanitizeRule(
        Set<String> hiddenColumns,
        Optional<Set<String>> visibleExtKeys,
        Set<String> hiddenExtKeys
    ) {

        /**
         * 不做任何裁剪的空规则
         */
        public static final SanitizeRule EMPTY = new SanitizeRule(Set.of(), Optional.empty(), Set.of());

        /**
         * 判断当前规则是否既无隐藏固定列也无扩展字段限制
         *
         * @return {@code boolean} 无需裁剪时返回 {@code true}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-20
         */
        public boolean hasNoRestrictions() {
            return hiddenColumns.isEmpty() && !restrictsExtFields();
        }

        /**
         * 判断当前规则是否需要逐键裁剪 {@code ext_fields}
         *
         * @return {@code boolean} 存在白名单或隐藏动态键时返回 {@code true}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-20
         */
        public boolean restrictsExtFields() {
            return visibleExtKeys.isPresent() || !hiddenExtKeys.isEmpty();
        }
    }
}
