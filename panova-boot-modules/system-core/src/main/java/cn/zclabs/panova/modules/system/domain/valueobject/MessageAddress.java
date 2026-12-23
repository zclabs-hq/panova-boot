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

package cn.zclabs.panova.modules.system.domain.valueobject;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.util.EmailUtils;
import com.google.common.primitives.Ints;
import org.apache.commons.lang3.StringUtils;

import java.util.regex.Pattern;

/**
 * 用于去重的外部接收地址，邮箱去空白并转小写，手机号去空格和连字符
 * 页面和日志仅显示 {@link #mask()}
 *
 * @param channel 渠道，EMAIL 或 SMS
 * @param value   规范化后的地址
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
public record MessageAddress(MessageChannel channel, String value) {

    /**
     * 地址最大长度，取邮箱地址的通用上限
     */
    public static final int MAX_LENGTH = 254;

    /**
     * 手机号格式，可带国际区号前缀 +
     */
    private static final Pattern PHONE = Pattern.compile("^\\+?\\d{6,20}$");

    /**
     * 手机号中允许出现、规范化时去掉的分隔符
     */
    private static final Pattern PHONE_SEPARATOR = Pattern.compile("[\\s-]");

    /**
     * 规范化并校验地址
     *
     * @param channel 渠道
     * @param raw     原始地址
     * @return {@link MessageAddress} 地址；渠道不支持外部地址或格式不正确时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    public static MessageAddress of(MessageChannel channel, String raw) {
        if (channel == null || !channel.supportsExternalAddress() || StringUtils.isBlank(raw)) {
            return null;
        }
        String normalized = channel == MessageChannel.EMAIL
            ? EmailUtils.normalize(raw)
            : PHONE_SEPARATOR.matcher(raw.strip()).replaceAll(Chars.EMPTY);
        if (normalized == null || normalized.length() > MAX_LENGTH
            || (channel != MessageChannel.EMAIL && !PHONE.matcher(normalized).matches())) {
            return null;
        }
        return new MessageAddress(channel, normalized);
    }

    /**
     * 去重键，同一渠道下相同地址只发一次
     *
     * @return {@link String} 渠道加地址
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    public String key() {
        return "%s:%s".formatted(channel.name(), value);
    }

    /**
     * 脱敏展示值：邮箱保留首字符和域名，手机号保留前 3 位和后 4 位
     *
     * @return {@link String} 脱敏后的地址
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    public String mask() {
        if (channel == MessageChannel.EMAIL) {
            int at = value.indexOf(Chars.AT);
            return "%s%s%s".formatted(value.charAt(0), Chars.FOUR_CHAR_MASK, value.substring(at));
        }
        int keepTail = 4;
        int keepHead = Ints.constrainToRange(value.length() - keepTail - 1, 0, 3);
        return "%s%s%s".formatted(value.substring(0, keepHead), Chars.FOUR_CHAR_MASK,
            value.substring(value.length() - keepTail));
    }
}
