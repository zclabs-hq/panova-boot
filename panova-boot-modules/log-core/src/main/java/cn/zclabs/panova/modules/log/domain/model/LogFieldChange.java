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

package cn.zclabs.panova.modules.log.domain.model;

import cn.zclabs.panova.common.util.JsonUtils;
import lombok.Builder;
import org.apache.commons.lang3.ObjectUtils;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * log_data_change.changes 中的单个字段，键名与触发器 log_data_change_diff 写入的一致
 *
 * @param field         物理列名
 * @param valueType     值的 JSON 类型
 * @param before        变更前的值；脱敏字段为空
 * @param after         变更后的值；脱敏字段为空
 * @param beforePresent 旧行快照是否存在，新增时为 false
 * @param afterPresent  新行快照是否存在，删除时为 false
 * @param masked        是否为只记录发生变化的脱敏字段
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@Builder
public record LogFieldChange(String field, String valueType, Object before, Object after,
                             Boolean beforePresent, Boolean afterPresent, Boolean masked) {

    /**
     * 字段变更 JSON 的列名键 {@code field}
     */
    private static final String KEY_FIELD = "field";

    /**
     * 字段变更 JSON 的变更前值键 {@code before}
     */
    private static final String KEY_BEFORE = "before";

    /**
     * 字段变更 JSON 的变更后值键 {@code after}
     */
    private static final String KEY_AFTER = "after";

    /**
     * 字段变更 JSON 的脱敏标记键 {@code masked}
     */
    private static final String KEY_MASKED = "masked";

    /**
     * 字段变更 JSON 的值类型键 {@code value_type}
     */
    private static final String KEY_VALUE_TYPE = "value_type";

    /**
     * 字段变更 JSON 的变更前是否存在键 {@code before_present}
     */
    private static final String KEY_BEFORE_PRESENT = "before_present";

    /**
     * 字段变更 JSON 的变更后是否存在键 {@code after_present}
     */
    private static final String KEY_AFTER_PRESENT = "after_present";

    /**
     * 解析变化明细，跳过数组中的 null 项；原文为空或不是数组时返回空列表
     *
     * @param changes jsonb 数组原文
     * @return {@link List} 字段变更
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    @SuppressWarnings("unchecked")
    public static List<LogFieldChange> parseAll(String changes) {
        List<Map<String, Object>> items = (List<Map<String, Object>>) (List<?>) JsonUtils.fromJsonList(changes, Map.class);
        if (ObjectUtils.isEmpty(items)) {
            return List.of();
        }
        return items.stream().filter(Objects::nonNull).map(LogFieldChange::of).toList();
    }

    /**
     * 从单项 JSON 取值，整行快照是否存在以 SQL 写入的标记为准
     *
     * @param item 非空字段变更
     * @return {@link LogFieldChange} 字段变更
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    private static LogFieldChange of(Map<String, Object> item) {
        return LogFieldChange.builder()
            .field(asText(item.get(KEY_FIELD)))
            .valueType(asText(item.get(KEY_VALUE_TYPE)))
            .before(item.get(KEY_BEFORE))
            .after(item.get(KEY_AFTER))
            .beforePresent(asBoolean(item.get(KEY_BEFORE_PRESENT)))
            .afterPresent(asBoolean(item.get(KEY_AFTER_PRESENT)))
            .masked(asBoolean(item.get(KEY_MASKED)))
            .build();
    }

    /**
     * 对象转文本
     *
     * @param value 原始值
     * @return {@link String} 文本；空值返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    private static String asText(Object value) {
        return Objects.toString(value, null);
    }

    /**
     * 对象转布尔
     *
     * @param value 原始值
     * @return {@link Boolean} 空值返回 {@code null}，布尔值原样返回，其余值仅文本 true 忽略大小写时为真
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    private static Boolean asBoolean(Object value) {
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value == null) {
            return null;
        }
        return Boolean.valueOf(String.valueOf(value));
    }
}
