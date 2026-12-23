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

package cn.zclabs.panova.modules.system.application.service;

import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.modules.system.api.customfield.SysCustomFieldApi;
import cn.zclabs.panova.modules.system.api.dict.SysDictApi;
import cn.zclabs.panova.modules.system.domain.entity.SysCustomFieldDef;
import cn.zclabs.panova.modules.system.infrastructure.customfield.CustomFieldEntityRegistry;
import cn.zclabs.panova.modules.system.infrastructure.fieldpermission.FieldPermissionCatalog;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.BooleanUtils;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 按字段权限校验新增和导入的值，编辑时只合并允许修改的字段
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Service
@RequiredArgsConstructor
public class SysCustomFieldApiService implements SysCustomFieldApi {

    /**
     * 数值文本最大长度，防止极端长数字串或超大指数占用解析资源
     */
    private static final int MAX_DECIMAL_TEXT_LENGTH = 64;

    /**
     * 十进制数值最大有效位数（同时约束整数部分展开位数，拦截超大指数表示）
     */
    private static final int MAX_DECIMAL_PRECISION = 38;

    /**
     * 十进制数值最大小数位数
     */
    private static final int MAX_DECIMAL_SCALE = 18;

    private final CustomFieldEntityRegistry customFieldEntityRegistry;

    private final SysDictApi sysDictApi;

    private final FieldPermissionAuthorizer fieldPermissionAuthorizer;
    private final FieldPermissionCatalog fieldPermissionCatalog;

    @Override
    public Map<String, Object> validateForCreate(String entityCode, Map<String, Object> rawValues) {
        return validateBatchForCreate(entityCode, Collections.singletonList(rawValues)).getFirst();
    }

    @Override
    public List<Map<String, Object>> validateBatchForCreate(String entityCode, List<Map<String, Object>> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        List<SysCustomFieldDef> definitions = fieldPermissionCatalog.listEnabledCustomDefs(entityCode);
        Map<String, FieldPermissionLevel> levels = fieldPermissionAuthorizer.getResourceLevels(entityCode);
        List<SysCustomFieldDef> required = definitions.stream()
            .filter(def -> BooleanUtils.isTrue(def.getRequired()))
            .toList();
        if (required.stream().anyMatch(def -> !isWritable(def, levels))) {
            throw BizException.i18n(ResultCode.DATA_PERMISSION_DENIED, "system.custom-field.value.required-hidden");
        }
        // 没有扩展列的导入文件仍须先检查必填字段
        if (required.isEmpty() && rows.stream().allMatch(ObjectUtils::isEmpty)) {
            return Collections.nCopies(rows.size(), Map.of());
        }
        Map<String, SysCustomFieldDef> writable = writableDefinitions(definitions, levels);
        Map<String, Set<String>> dictValues = new HashMap<>();
        return rows.stream().map(row -> {
            assertWritableKeys(row, writable);
            return normalizeRow(writable, required, row, dictValues);
        }).toList();
    }

    @Override
    public Map<String, Object> mergeForUpdate(String entityCode, Map<String, Object> existingValues,
                                              Map<String, Object> submittedPatch) {
        Map<String, Object> merged = new LinkedHashMap<>(Objects.requireNonNullElse(existingValues, Map.of()));
        if (ObjectUtils.isEmpty(submittedPatch)) {
            return merged;
        }
        Map<String, SysCustomFieldDef> writable = writableDefinitions(
            fieldPermissionCatalog.listEnabledCustomDefs(entityCode), fieldPermissionAuthorizer.getResourceLevels(entityCode));
        assertWritableKeys(submittedPatch, writable);

        // 只有显式 null 才能清空可选字段，漏传的键保留原值
        Map<String, Set<String>> dictValues = new HashMap<>();
        submittedPatch.forEach((key, raw) -> {
            SysCustomFieldDef def = writable.get(key);
            if (raw == null) {
                if (BooleanUtils.isTrue(def.getRequired())) {
                    throw BizException.i18n("system.custom-field.value.required", def.getLabel());
                }
                merged.remove(key);
                return;
            }
            if (raw instanceof CharSequence text && StringUtils.isBlank(text)) {
                throw BizException.i18n("system.custom-field.value.invalid", def.getLabel());
            }
            merged.put(key, normalizeValue(def, raw, dictValues));
        });
        return merged;
    }

    @Override
    public void assertImportable(String entityCode) {
        List<SysCustomFieldDef> definitions = fieldPermissionCatalog.listEnabledCustomDefs(entityCode);
        if (definitions.isEmpty()) {
            return;
        }
        boolean supportsImport = customFieldEntityRegistry.findByEntityCode(entityCode)
            .map(provider -> provider.supportsCustomFieldImport())
            .orElse(false);
        Map<String, FieldPermissionLevel> levels = supportsImport
            ? fieldPermissionAuthorizer.getResourceLevels(entityCode) : Map.of();
        if (definitions.stream().anyMatch(def ->
            BooleanUtils.isTrue(def.getRequired()) && (!supportsImport || !isWritable(def, levels)))) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "system.custom-field.import.required-unsupported");
        }
    }

    /**
     * 选出当前用户能写入的字段，供同批单据复用
     *
     * @param definitions 启用的字段定义
     * @param levels      当前用户的字段权限
     * @return {@link Map} 按原始字段键索引的可写定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private static Map<String, SysCustomFieldDef> writableDefinitions(List<SysCustomFieldDef> definitions,
                                                                      Map<String, FieldPermissionLevel> levels) {
        return definitions.stream()
            .filter(def -> isWritable(def, levels))
            .collect(Collectors.toMap(SysCustomFieldDef::getFieldKey, def -> def));
    }

    /**
     * 新增和编辑都按提交键校验，传空值也不能绕过权限检查
     *
     * @param values   提交的扩展字段
     * @param writable 当前用户可写的字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private static void assertWritableKeys(Map<String, Object> values, Map<String, SysCustomFieldDef> writable) {
        if (ObjectUtils.isNotEmpty(values) && !writable.keySet().containsAll(values.keySet())) {
            throw BizException.i18n(ResultCode.DATA_PERMISSION_DENIED, "system.custom-field.value.not-editable");
        }
    }

    /**
     * 新增时允许省略空白文本，数字 0 和布尔值 false 都是有效值
     *
     * @param raw 原始字段值
     * @return {@code boolean} 为 {@code null} 或空白文本时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private static boolean isBlankValue(Object raw) {
        return Objects.isNull(raw) || (raw instanceof CharSequence text && StringUtils.isBlank(text));
    }

    /**
     * 未启用字段权限的自定义字段默认可写
     *
     * @param def    自定义字段定义
     * @param levels 当前用户的字段权限映射
     * @return {@code boolean} 可写时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private static boolean isWritable(SysCustomFieldDef def, Map<String, FieldPermissionLevel> levels) {
        if (!BooleanUtils.isTrue(def.getPermissionControlled())) {
            return true;
        }
        String key = FieldPermissionAuthorizer.CUSTOM_FIELD_PREFIX + def.getFieldKey();
        return levels.get(key) == FieldPermissionLevel.EDITABLE;
    }

    /**
     * 只检查必填字段和本行实际提交的值
     *
     * @param writable   可写字段索引
     * @param required   当前实体的必填字段
     * @param rawValues  本行提交的扩展值
     * @param dictValues 本批次已经读取的字典值
     * @return {@link Map} 按字段类型转换后的值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private Map<String, Object> normalizeRow(Map<String, SysCustomFieldDef> writable, List<SysCustomFieldDef> required,
                                             Map<String, Object> rawValues, Map<String, Set<String>> dictValues) {
        Map<String, Object> source = Objects.requireNonNullElse(rawValues, Map.of());
        for (SysCustomFieldDef def : required) {
            if (isBlankValue(source.get(def.getFieldKey()))) {
                throw BizException.i18n("system.custom-field.value.required", def.getLabel());
            }
        }
        if (source.isEmpty()) {
            return Map.of();
        }
        Map<String, Object> normalized = new LinkedHashMap<>();
        source.forEach((key, raw) -> {
            if (!isBlankValue(raw)) {
                normalized.put(key, normalizeValue(writable.get(key), raw, dictValues));
            }
        });
        return normalized;
    }

    /**
     * 按字段类型校验输入，并转换为保存时使用的类型
     *
     * @param def        字段定义
     * @param raw        非空原始值
     * @param dictValues 本次校验已读取的字典值
     * @return {@link Object} 转换后的字段值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private Object normalizeValue(SysCustomFieldDef def, Object raw, Map<String, Set<String>> dictValues) {
        return switch (def.getFieldType()) {
            case TEXT -> {
                if (!(raw instanceof CharSequence text)) {
                    throw BizException.i18n("system.custom-field.value.invalid", def.getLabel());
                }
                String value = text.toString();
                if (value.length() > SysCustomFieldDef.MAX_TEXT_LENGTH) {
                    throw BizException.i18n("system.custom-field.value.text-too-long",
                        def.getLabel(), SysCustomFieldDef.MAX_TEXT_LENGTH);
                }
                yield value;
            }
            case NUMBER -> {
                try {
                    yield parseDecimal(def, raw).longValueExact();
                } catch (ArithmeticException exception) {
                    throw BizException.i18n("system.custom-field.value.invalid", def.getLabel());
                }
            }
            case DECIMAL -> parseDecimal(def, raw);
            case DATE -> {
                if (raw instanceof LocalDate date) {
                    yield date.format(DateTimeFormatter.ISO_LOCAL_DATE);
                }
                if (raw instanceof CharSequence text) {
                    // ISO_LOCAL_DATE 按 STRICT 模式解析，2 月 30 日这类不存在的日期会被拒绝，不会被调整为相近的有效日期
                    try {
                        yield LocalDate.parse(text.toString().trim(), DateTimeFormatter.ISO_LOCAL_DATE)
                            .format(DateTimeFormatter.ISO_LOCAL_DATE);
                    } catch (DateTimeParseException exception) {
                        throw BizException.i18n("system.custom-field.value.invalid", def.getLabel());
                    }
                }
                throw BizException.i18n("system.custom-field.value.invalid", def.getLabel());
            }
            case BOOLEAN -> {
                Boolean parsed = raw instanceof Boolean bool ? bool : parseStrictBoolean(raw);
                if (Objects.isNull(parsed)) {
                    throw BizException.i18n("system.custom-field.value.invalid", def.getLabel());
                }
                yield parsed;
            }
            case SELECT -> {
                if (!(raw instanceof CharSequence text)
                    || ObjectUtils.isEmpty(def.getOptions()) || !def.getOptions().contains(text.toString())) {
                    throw BizException.i18n("system.custom-field.value.invalid", def.getLabel());
                }
                yield text.toString();
            }
            case DICT -> {
                if (!(raw instanceof CharSequence text)) {
                    throw BizException.i18n("system.custom-field.value.invalid", def.getLabel());
                }
                String value = text.toString();
                Set<String> allowed = dictValues.computeIfAbsent(def.getDictCode(), code -> sysDictApi.listByCode(code)
                    .stream().map(item -> item.getValue()).collect(Collectors.toSet()));
                if (!allowed.contains(value)) {
                    throw BizException.i18n("system.custom-field.value.invalid", def.getLabel());
                }
                yield value;
            }
        };
    }

    /**
     * 将数值或数字文本解析为 BigDecimal，NUMBER 与 DECIMAL 共用
     *
     * @param def 字段定义
     * @param raw 原始值
     * @return {@link BigDecimal} 合法数值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static BigDecimal parseDecimal(SysCustomFieldDef def, Object raw) {
        if (!(raw instanceof Number) && !(raw instanceof CharSequence)) {
            throw BizException.i18n("system.custom-field.value.invalid", def.getLabel());
        }
        String text = String.valueOf(raw).trim();
        if (text.length() > MAX_DECIMAL_TEXT_LENGTH) {
            throw BizException.i18n("system.custom-field.value.invalid", def.getLabel());
        }

        // 科学计数法的文本可能很短，还要检查展开后的整数位数
        try {
            BigDecimal decimal = new BigDecimal(text);
            long expandedIntegerDigits = (long) decimal.precision() - decimal.scale();
            if (decimal.precision() > MAX_DECIMAL_PRECISION
                || decimal.scale() > MAX_DECIMAL_SCALE
                || expandedIntegerDigits > MAX_DECIMAL_PRECISION) {
                throw BizException.i18n("system.custom-field.value.invalid", def.getLabel());
            }
            return decimal;
        } catch (NumberFormatException exception) {
            throw BizException.i18n("system.custom-field.value.invalid", def.getLabel());
        }
    }

    /**
     * 只接受 true、false 两种文本（忽略大小写与首尾空白），其他写法如 yes、1 不做转换
     *
     * @param raw 原始值
     * @return {@link Boolean} 解析结果，无法识别时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static Boolean parseStrictBoolean(Object raw) {
        String text = raw instanceof CharSequence seq ? StringUtils.trim(seq.toString()) : null;
        if (Boolean.TRUE.toString().equalsIgnoreCase(text)) {
            return Boolean.TRUE;
        }
        return Boolean.FALSE.toString().equalsIgnoreCase(text) ? Boolean.FALSE : null;
    }
}
