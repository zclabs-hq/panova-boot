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

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.filter.FilterDefaultValueMode;
import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.infrastructure.tablefilter.FilterScalarType;
import org.apache.commons.lang3.StringUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static cn.zclabs.panova.infrastructure.tablefilter.compile.FilterExpressionCompilation.invalid;

/**
 * 高级筛选值的类型转换与边界检查
 * <p>
 * 把协议中的文本、数字、日期、集合或区间转换为可绑定的 Java 值，字段是否开放由字段清单判断
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-13
 */
public final class TableFilterValueParser {

    /**
     * 文本筛选值的长度上限，按 String.length 的 UTF-16 代码单元计数
     */
    private static final int MAX_TEXT_LENGTH = 500;

    /**
     * 校验字段默认值时多值规则的上限，取代码内置值；查询时按生效的系统设置
     */
    private static final int DEFAULT_MAX_MULTI_VALUES = TableFilterLimits.defaults().maxMultiValues();

    /**
     * 相对日期默认值允许回溯的最大天数
     */
    private static final int MAX_RELATIVE_DAYS = 3650;

    private TableFilterValueParser() {
    }

    /**
     * 按操作符、字段类型和当前多选上限，把查询值转成服务端能比较的类型
     *
     * @param value          原始筛选值
     * @param operator       筛选操作符
     * @param type           字段标量类型
     * @param path           错误节点路径
     * @param maxMultiValues 单条多值规则允许的最大值数量
     * @return {@link Object} 转好的单值、列表或区间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    public static Object parse(Object value, FilterOperator operator, FilterScalarType type, String path,
                               int maxMultiValues) {
        // 按操作符声明的值结构选择校验方式，同类操作符共用一套转换规则
        return switch (operator.valueShape()) {
            case NONE -> {
                if (value != null) {
                    throw invalid("table.filter.value.not-required", path);
                }
                yield null;
            }
            case MULTIPLE -> parseMultipleValues(value, type, path, maxMultiValues);
            case RANGE -> parseRangeValue(value, operator, type, path);
            case SCALAR -> parseScalar(value, type, path);
        };
    }

    /**
     * 校验非空集合及数量上限，再转换每个元素，保留原顺序和重复项
     *
     * @param value          原始筛选值
     * @param type           字段标量类型
     * @param path           错误节点路径
     * @param maxMultiValues 单条多值规则允许的最大值数量
     * @return {@link List} 转换后的值列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static List<?> parseMultipleValues(Object value, FilterScalarType type, String path,
                                               int maxMultiValues) {
        if (!(value instanceof Collection<?> collection) || collection.isEmpty()) {
            throw invalid("table.filter.value.multi.required", path);
        }
        if (collection.size() > maxMultiValues) {
            throw invalid("table.filter.value.multi.max", path, maxMultiValues);
        }
        return collection.stream().map(item -> parseScalar(item, type, path)).toList();
    }

    /**
     * 校验区间协议并转换起止值
     * <p>
     * 相对日期在本次编译中换算为明确时间，不改写传入的快捷范围对象
     *
     * @param value    原始筛选值
     * @param operator 筛选操作符
     * @param type     字段标量类型
     * @param path     错误节点路径
     * @return {@link RangeValue} 转换后的区间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static RangeValue parseRangeValue(Object value, FilterOperator operator, FilterScalarType type,
                                              String path) {
        if (!(value instanceof Map<?, ?> range)) {
            throw invalid("table.filter.value.range.incomplete", path);
        }
        if (range.containsKey("mode")) {
            return toAbsoluteDateRange(range, operator, type, path);
        }
        if (!range.containsKey("start") || !range.containsKey("end")) {
            throw invalid("table.filter.value.range.incomplete", path);
        }

        Object start = parseScalar(range.get("start"), type, path);
        Object end = parseScalar(range.get("end"), type, path);
        assertRangeOrder(start, end, type, path);
        return new RangeValue(start, end);
    }

    /**
     * 校验字段配置中的可选默认值
     * <p>
     * 需要值的操作符允许不配置默认值；相对日期只用于日期区间，查询时由服务端解析为明确起止值
     *
     * @param value    默认值
     * @param operator 默认操作符
     * @param type     字段标量类型
     * @param path     错误字段名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    public static void validateDefaultValue(Object value, FilterOperator operator, FilterScalarType type,
                                            String path) {
        if (!operator.requiresValue()) {
            parse(value, operator, type, path, DEFAULT_MAX_MULTI_VALUES);
            return;
        }
        if (value == null) {
            return;
        }
        // 相对日期保留快捷范围，查询时再计算绝对时间
        if (value instanceof Map<?, ?> map && map.containsKey("mode")) {
            validateRelativeDate(map, operator, type, path);
            return;
        }
        parse(value, operator, type, path, DEFAULT_MAX_MULTI_VALUES);
    }

    /**
     * 判断需要值的操作符是否尚未形成有效条件
     * <p>
     * 完全没填的条件从查询里移除，填了一半、或形态不匹配，仍交给 {@link #parse} 报错
     *
     * @param value    原始筛选值
     * @param operator 筛选操作符
     * @return {@code boolean} 是否应按无条件处理
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    public static boolean isVacantValue(Object value, FilterOperator operator) {
        return switch (operator.valueShape()) {
            case NONE -> false;
            case MULTIPLE -> value == null || (value instanceof Collection<?> collection && collection.isEmpty());
            case RANGE -> isVacantRange(value);
            case SCALAR -> value == null || (value instanceof String text && StringUtils.isBlank(text));
        };
    }

    /**
     * 读取区间协议 {@code {start, end}} 的两端，保留原始类型
     * <p>
     * 审批条件按变量的实际类型比较，只取端点不做类型转换；不是该结构、缺一端或端点是空白文本时返回空
     *
     * @param value 原始区间值
     * @return {@link RangeValue} 区间两端；结构不完整时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    public static RangeValue rangeEndpoints(Object value) {
        if (!(value instanceof Map<?, ?> range) || range.containsKey("mode")) {
            return null;
        }
        Object start = range.get("start");
        Object end = range.get("end");
        if (isBlankRangeEndpoint(start) || isBlankRangeEndpoint(end)) {
            return null;
        }
        return new RangeValue(start, end);
    }

    /**
     * 区间两端都没填时按无条件处理
     *
     * @param value 原始筛选值
     * @return {@code boolean} 两端都未填写时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static boolean isVacantRange(Object value) {
        if (value == null) {
            return true;
        }
        if (!(value instanceof Map<?, ?> range)) {
            return false;
        }
        if (range.containsKey("mode")) {
            return false;
        }
        return isBlankRangeEndpoint(range.get("start")) && isBlankRangeEndpoint(range.get("end"));
    }

    /**
     * 判断区间端点是否尚未填写
     *
     * @param value 区间端点
     * @return {@code boolean} 空值或空白文本时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static boolean isBlankRangeEndpoint(Object value) {
        return value == null || value instanceof String text && StringUtils.isBlank(text);
    }

    /**
     * 将相对日期转换为起止值：DATE 使用当前用户时区的自然日，DATETIME 从当前时间点回推整天时长
     *
     * @param value    相对日期对象
     * @param operator 筛选操作符
     * @param type     字段标量类型
     * @param path     错误节点路径
     * @return {@link RangeValue} 起止日期
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static RangeValue toAbsoluteDateRange(Map<?, ?> value, FilterOperator operator, FilterScalarType type, String path) {
        validateRelativeDate(value, operator, type, path);
        int days = toBigDecimal(value.get("days")).intValueExact();
        if (type == FilterScalarType.DATE) {
            // 日期按自然日，近 7 天包含今天，所以减 days-1
            LocalDate end = LocalDate.now(TimeZones.zoneOf(UserContextHolder.get().timeZone()));
            return new RangeValue(end.minusDays(days - 1L), end);
        }
        // 日期时间按时间点往回推 days，右端是现在
        Instant end = Instant.now();
        return new RangeValue(end.minus(java.time.Duration.ofDays(days)), end);
    }

    /**
     * 校验相对日期默认值的协议和范围
     *
     * @param value    默认值对象
     * @param operator 默认操作符
     * @param type     字段标量类型
     * @param path     错误字段名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static void validateRelativeDate(Map<?, ?> value, FilterOperator operator, FilterScalarType type, String path) {
        boolean rangeOperator = operator.valueShape() == FilterOperator.ValueShape.RANGE;
        boolean dateType = type == FilterScalarType.DATE || type == FilterScalarType.DATETIME;
        boolean relativeDays = FilterDefaultValueMode.RELATIVE_DAYS.name().equals(value.get("mode"));
        if (!rangeOperator || !dateType || value.size() != 2 || !relativeDays) {
            throw invalid("table.filter.value.relative-date.range-only", path);
        }
        try {
            int days = toBigDecimal(value.get("days")).intValueExact();
            if (days < 1 || days > MAX_RELATIVE_DAYS) {
                throw invalid("table.filter.value.relative-date.days-range", path);
            }
        } catch (ArithmeticException | NumberFormatException exception) {
            throw invalid("table.filter.value.relative-date.days-integer", path);
        }
    }

    /**
     * 把单个筛选值转成字段声明的类型
     *
     * @param value 原始筛选值
     * @param type  字段标量类型
     * @param path  错误节点路径
     * @return {@link Object} 转换后的筛选值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static Object parseScalar(Object value, FilterScalarType type, String path) {
        if (value == null) {
            throw invalid("table.filter.value.required", path);
        }

        try {
            return switch (type) {
                case TEXT -> parseText(value, path);
                case UUID -> parseUuid(value, path);
                case INTEGER -> toBigDecimal(value).intValueExact();
                case LONG -> toBigDecimal(value).longValueExact();
                case DECIMAL -> toBigDecimal(value);
                case BOOLEAN -> parseBoolean(value, path);
                case DATE -> LocalDate.parse(requireText(value, path));
                case DATETIME -> Instant.parse(requireText(value, path));
            };
        } catch (ArithmeticException | NumberFormatException | DateTimeParseException exception) {
            throw invalid("table.filter.value.type.invalid", path);
        }
    }

    /**
     * 校验文本值的内容和长度
     *
     * @param value 原始筛选值
     * @param path  错误节点路径
     * @return {@link String} 可用于查询的文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static String parseText(Object value, String path) {
        String text = requireText(value, path);
        if (StringUtils.isBlank(text)) {
            throw invalid("table.filter.value.text.empty", path);
        }
        if (text.length() > MAX_TEXT_LENGTH) {
            throw invalid("table.filter.value.text.too-long", path);
        }
        return text;
    }

    /**
     * 把页面输入转成 JDBC 可按 UUID 类型绑定的值
     *
     * @param value 页面输入
     * @param path  当前字段路径
     * @return {@link UUID} 值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static UUID parseUuid(Object value, String path) {
        try {
            return UUID.fromString(requireText(value, path));
        } catch (IllegalArgumentException exception) {
            throw invalid("table.filter.value.type.invalid", path);
        }
    }

    /**
     * 要求值为文本
     *
     * @param value 原始筛选值
     * @param path  错误节点路径
     * @return {@link String} 文本值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static String requireText(Object value, String path) {
        if (!(value instanceof String text)) {
            throw invalid("table.filter.value.type.invalid", path);
        }
        return text;
    }

    /**
     * 要求值为布尔值
     *
     * @param value 原始筛选值
     * @param path  错误节点路径
     * @return {@link Boolean} 布尔值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static Boolean parseBoolean(Object value, String path) {
        if (!(value instanceof Boolean booleanValue)) {
            throw invalid("table.filter.value.boolean.required", path);
        }
        return booleanValue;
    }

    /**
     * 将 Number 或非空白数字文本转换为 BigDecimal，不去除文本首尾空格
     *
     * @param value 原始筛选值
     * @return {@link BigDecimal} 高精度数值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static BigDecimal toBigDecimal(Object value) {
        if (value instanceof Number number) {
            return new BigDecimal(number.toString());
        }
        if (value instanceof String text && StringUtils.isNotBlank(text)) {
            return new BigDecimal(text);
        }
        throw new NumberFormatException("not a number");
    }

    /**
     * 按已转好的标量类型校验区间顺序
     *
     * @param start 起始值
     * @param end   结束值
     * @param type  字段标量类型
     * @param path  错误节点路径
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static void assertRangeOrder(Object start, Object end, FilterScalarType type, String path) {
        int comparison = switch (type) {
            case TEXT -> ((String) start).compareTo((String) end);
            case UUID -> ((UUID) start).compareTo((UUID) end);
            case INTEGER -> ((Integer) start).compareTo((Integer) end);
            case LONG -> ((Long) start).compareTo((Long) end);
            case DECIMAL -> ((BigDecimal) start).compareTo((BigDecimal) end);
            case BOOLEAN -> ((Boolean) start).compareTo((Boolean) end);
            case DATE -> ((LocalDate) start).compareTo((LocalDate) end);
            case DATETIME -> ((Instant) start).compareTo((Instant) end);
        };
        if (comparison > 0) {
            throw invalid("table.filter.value.range.order-invalid", path);
        }
    }

    /**
     * 转好类型后的区间值
     *
     * @param start 起始值
     * @param end   结束值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    public record RangeValue(Object start, Object end) {
    }
}
