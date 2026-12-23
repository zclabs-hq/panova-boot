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

package cn.zclabs.panova.modules.system.infrastructure.message;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.DateTimeUtils;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.modules.system.api.message.dto.MessageMoneyDTO;
import cn.zclabs.panova.modules.system.api.message.dto.MessageTableDTO;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;

/**
 * 按接收人的语言和时区格式化原始变量，字符串示例值先按类型解析
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Component
@RequiredArgsConstructor
public class MessageVariableFormatter {

    /**
     * 金额没有币种时使用的默认币种
     */
    private static final String DEFAULT_CURRENCY = "CNY";

    /**
     * 中文时间格式
     */
    private static final DateTimeFormatter ZH_DATETIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    /**
     * 英文日期格式
     */
    private static final DateTimeFormatter EN_DATE = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH);

    /**
     * 英文时间格式
     */
    private static final DateTimeFormatter EN_DATETIME = DateTimeFormatter.ofPattern("MMM d, yyyy, h:mm a", Locale.ENGLISH);

    /**
     * 示例值中不带 T 的本地时间格式
     */
    private static final DateTimeFormatter PLAIN_DATETIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm[:ss]");

    /**
     * 表格示例值的行分隔符
     */
    private static final String SAMPLE_ROW_SEPARATOR = "\\R";

    /**
     * 表格示例值的列分隔符
     */
    private static final String SAMPLE_CELL_SEPARATOR = "\\|";

    private final MessageSource messageSource;

    /**
     * 按变量声明格式化一个非表格变量
     *
     * @param variable 变量声明
     * @param value    原始值；字符串按变量类型解析
     * @param locale   接收人语言
     * @param zone     接收人时区
     * @return {@link String} 格式化后的文本
     * @throws BizException 取值类型不匹配或超过最大长度时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public String format(MessageSceneDefinition.Variable variable, Object value, Locale locale, ZoneId zone) {
        try {
            return switch (variable.type()) {
                case STRING -> formatString(variable, value);
                case NUMBER -> NumberFormat.getNumberInstance(locale).format(toDecimal(value));
                case MONEY -> formatMoney(toMoney(value), locale);
                case DATE -> formatDate(toDate(value, zone), locale);
                case DATETIME -> formatDateTime(toInstant(value), locale, zone);
                case BOOLEAN -> formatBoolean(toBoolean(value), locale);
                case ENUM -> formatEnum(variable.enumKeyPrefix(), value, locale);
                case TABLE -> throw new IllegalArgumentException("表格变量由渲染器整体处理");
            };
        } catch (IllegalArgumentException | DateTimeParseException | ArithmeticException ex) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "message.variable.invalid", ex,
                variable.name());
        }
    }

    /**
     * 判断变量在区段中是否为真：没有值或空白字符串为假，BOOLEAN 按值判定，TABLE 有数据行为真，
     * 其余类型有值即为真，数值 0 也为真
     *
     * @param variable 变量声明
     * @param value    原始值，可为空
     * @return {@code boolean} 为真时 true
     * @throws BizException BOOLEAN 或 TABLE 的取值无法识别时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public boolean present(MessageSceneDefinition.Variable variable, Object value) {
        if (value == null || value instanceof CharSequence text && StringUtils.isBlank(text)) {
            return false;
        }
        return switch (variable.type()) {
            case BOOLEAN -> {
                try {
                    yield toBoolean(value);
                } catch (IllegalArgumentException ex) {
                    throw BizException.i18n(ResultCode.BAD_REQUEST, "message.variable.invalid", ex, variable.name());
                }
            }
            case TABLE -> !toTable(variable, value).rows().isEmpty();
            default -> true;
        };
    }

    /**
     * 转为表格；字符串示例值按行拆分，每行用竖线分隔单元格，第一行为表头
     *
     * @param variable 变量声明
     * @param value    原始值
     * @return {@link MessageTableDTO} 表格
     * @throws BizException 取值不是表格时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public MessageTableDTO toTable(MessageSceneDefinition.Variable variable, Object value) {
        if (value instanceof MessageTableDTO table) {
            return table;
        }
        if (value instanceof Map<?, ?> stored) {
            try {
                return restore(stored, MessageTableDTO.class);
            } catch (IllegalArgumentException ex) {
                throw BizException.i18n(ResultCode.BAD_REQUEST, "message.variable.invalid", ex, variable.name());
            }
        }
        if (value instanceof String sample && StringUtils.isNotBlank(sample)) {
            List<List<String>> lines = Arrays.stream(sample.strip().split(SAMPLE_ROW_SEPARATOR))
                .map(line -> Arrays.stream(line.split(SAMPLE_CELL_SEPARATOR, -1)).map(String::strip).toList())
                .toList();
            List<String> headers = lines.getFirst();
            List<List<Object>> rows = new ArrayList<>();
            for (List<String> line : lines.subList(1, lines.size())) {
                if (line.size() != headers.size()) {
                    throw BizException.i18n("message.variable.invalid", variable.name());
                }
                rows.add(new ArrayList<>(line));
            }
            return MessageTableDTO.of(headers, rows);
        }
        throw BizException.i18n("message.variable.invalid", variable.name());
    }

    /**
     * 按单元格的值类型格式化表格单元格：金额、数值、日期、时间点、真假按语言和时区输出，其余原样输出
     *
     * @param value  单元格的值，可为空
     * @param locale 接收人语言
     * @param zone   接收人时区
     * @return {@link String} 格式化后的文本；空值为空字符串
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public String formatCell(Object value, Locale locale, ZoneId zone) {
        return switch (value) {
            case null -> Chars.EMPTY;
            case MessageMoneyDTO money -> formatMoney(money, locale);
            case Number number -> NumberFormat.getNumberInstance(locale).format(toDecimal(number));
            case LocalDate date -> formatDate(date, locale);
            case Instant _, OffsetDateTime _, ZonedDateTime _, LocalDateTime _ ->
                formatDateTime(toInstant(value), locale, zone);
            case Boolean bool -> formatBoolean(bool, locale);
            default -> value.toString();
        };
    }

    /**
     * 表头可以是 i18n 键或直接显示的文字；找不到键时原样输出
     *
     * @param header 表头
     * @param locale 接收人语言
     * @return {@link String} 表头文字
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public String formatHeader(String header, Locale locale) {
        return header == null ? Chars.EMPTY : messageSource.getMessage(header, null, header, locale);
    }

    /**
     * 文本变量原样输出，超过声明的最大长度时拒绝
     *
     * @param variable 变量声明
     * @param value    原始值
     * @return {@link String} 文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private static String formatString(MessageSceneDefinition.Variable variable, Object value) {
        String text = value.toString();
        Integer maxLength = variable.maxLength();
        if (maxLength != null && text.codePointCount(0, text.length()) > maxLength) {
            throw BizException.i18n("message.variable.too-long", variable.name(), maxLength);
        }
        return text;
    }

    /**
     * 金额按币种和语言格式化，小数位取币种的标准位数
     *
     * @param money  金额
     * @param locale 语言
     * @return {@link String} 金额文字，例如 {@code ¥12,800.00}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private static String formatMoney(MessageMoneyDTO money, Locale locale) {
        Currency currency = Currency.getInstance(money.currency().toUpperCase(Locale.ROOT));
        NumberFormat format = NumberFormat.getCurrencyInstance(locale);
        format.setCurrency(currency);
        int digits = Math.max(currency.getDefaultFractionDigits(), 0);
        format.setMinimumFractionDigits(digits);
        format.setMaximumFractionDigits(digits);
        return format.format(money.amount());
    }

    /**
     * 日期按语言格式化
     *
     * @param date   日期
     * @param locale 语言
     * @return {@link String} 日期文字
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private static String formatDate(LocalDate date, Locale locale) {
        return (chinese(locale) ? DateTimeUtils.DEFAULT_DATE_FORMATTER : EN_DATE).format(date);
    }

    /**
     * 时间点换算到接收人时区后按语言格式化
     *
     * @param instant 时间点
     * @param locale  语言
     * @param zone    时区
     * @return {@link String} 时间文字
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private static String formatDateTime(Instant instant, Locale locale, ZoneId zone) {
        return (chinese(locale) ? ZH_DATETIME : EN_DATETIME).format(instant.atZone(zone));
    }

    /**
     * 真假按语言输出
     *
     * @param value  真假
     * @param locale 语言
     * @return {@link String} 是或否
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private String formatBoolean(boolean value, Locale locale) {
        return messageSource.getMessage(value ? "message.variable.boolean.true" : "message.variable.boolean.false",
            null, locale);
    }

    /**
     * 枚举按场景声明的 i18n 键前缀翻译，找不到翻译时输出枚举值本身
     *
     * @param keyPrefix 键前缀
     * @param value     枚举值或其名称
     * @param locale    语言
     * @return {@link String} 名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private String formatEnum(String keyPrefix, Object value, Locale locale) {
        String name = value instanceof Enum<?> item ? item.name() : value.toString();
        if (StringUtils.isBlank(keyPrefix)) {
            return name;
        }
        return messageSource.getMessage("%s.%s".formatted(keyPrefix, name), null, name, locale);
    }

    /**
     * 是否按中文格式输出
     *
     * @param locale 语言
     * @return {@code boolean} 中文为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private static boolean chinese(Locale locale) {
        return Locale.CHINESE.getLanguage().equals(locale.getLanguage());
    }

    /**
     * 转为数值
     *
     * @param value 数值或数字字符串
     * @return {@link BigDecimal} 数值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private static BigDecimal toDecimal(Object value) {
        return switch (value) {
            case BigDecimal decimal -> decimal;
            case Integer _, Long _, Short _, Byte _ -> BigDecimal.valueOf(((Number) value).longValue());
            case Number number -> new BigDecimal(number.toString());
            default -> new BigDecimal(value.toString().strip());
        };
    }

    /**
     * 消息保存到数据库后再读出，金额和表格变成了 JSON 对象，按字段还原
     *
     * @param stored 读出的对象
     * @param type   目标类型
     * @param <T>    目标类型
     * @return {@link Object} 还原后的值
     * @throws IllegalArgumentException 字段缺失或类型不对时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private static <T> T restore(Map<?, ?> stored, Class<T> type) {
        T value = JsonUtils.convertValue(stored, type);
        if (value == null) {
            throw new IllegalArgumentException("无法还原为 %s".formatted(type.getSimpleName()));
        }
        return value;
    }

    /**
     * 转为金额；只有数值时使用默认币种，字符串可以写作 {@code 12800.00 USD}
     * 消息保存后再读出时，金额是 JSON 对象，按字段还原
     *
     * @param value 金额、数值、字符串或保存后读出的对象
     * @return {@link MessageMoneyDTO} 金额
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private static MessageMoneyDTO toMoney(Object value) {
        if (value instanceof MessageMoneyDTO money) {
            return money;
        }
        if (value instanceof Map<?, ?> stored) {
            return restore(stored, MessageMoneyDTO.class);
        }
        if (value instanceof Number number) {
            return MessageMoneyDTO.of(toDecimal(number), DEFAULT_CURRENCY);
        }
        String[] parts = value.toString().strip().split("\\s+");
        return MessageMoneyDTO.of(new BigDecimal(parts[0]), parts.length > 1 ? parts[1] : DEFAULT_CURRENCY);
    }

    /**
     * 转为日期；时间点按接收人时区取日期
     *
     * @param value 日期、时间点或 ISO 日期字符串
     * @param zone  时区
     * @return {@link LocalDate} 日期
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private static LocalDate toDate(Object value, ZoneId zone) {
        if (value instanceof LocalDate date) {
            return date;
        }
        if (value instanceof String text) {
            return LocalDate.parse(text.strip());
        }
        return toInstant(value).atZone(zone).toLocalDate();
    }

    /**
     * 转为时间点；没有时区的本地时间按服务器时区理解；字符串支持 ISO 格式和 {@code yyyy-MM-dd HH:mm}
     *
     * @param value 时间值
     * @return {@link Instant} 时间点
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private static Instant toInstant(Object value) {
        return switch (value) {
            case Instant instant -> instant;
            case OffsetDateTime time -> time.toInstant();
            case ZonedDateTime time -> time.toInstant();
            case LocalDateTime time -> time.atZone(ZoneId.systemDefault()).toInstant();
            case String text -> parseInstant(text.strip());
            default -> throw new IllegalArgumentException("不支持的时间类型");
        };
    }

    /**
     * 解析时间字符串
     *
     * @param text 时间字符串
     * @return {@link Instant} 时间点
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private static Instant parseInstant(String text) {
        try {
            return OffsetDateTime.parse(text).toInstant();
        } catch (DateTimeParseException ignored) {
            LocalDateTime local = text.indexOf('T') > 0 ? LocalDateTime.parse(text)
                : LocalDateTime.parse(text, PLAIN_DATETIME);
            return local.atZone(ZoneId.systemDefault()).toInstant();
        }
    }

    /**
     * 转为真假；字符串接受 true、false、1、0
     *
     * @param value 真假或字符串
     * @return {@code boolean} 真假
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private static boolean toBoolean(Object value) {
        if (value instanceof Boolean bool) {
            return bool;
        }
        return switch (value.toString().strip().toLowerCase(Locale.ROOT)) {
            case "true", "1" -> true;
            case "false", "0" -> false;
            default -> throw new IllegalArgumentException("不是真假值");
        };
    }
}
