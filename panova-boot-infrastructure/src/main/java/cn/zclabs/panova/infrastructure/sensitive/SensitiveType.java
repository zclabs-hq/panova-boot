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

package cn.zclabs.panova.infrastructure.sensitive;

import cn.zclabs.panova.common.constants.Chars;
import org.apache.commons.lang3.StringUtils;

import java.util.function.UnaryOperator;

/**
 * 定义敏感字符串的掩码规则，字段是否脱敏由调用方授权策略决定
 * 字段掩码保留空白输入，{@link #maskToken(String)} 始终完整遮罩，仅供日志使用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
public enum SensitiveType {

    /**
     * 手机号：保留前 3 位与后 4 位，中间固定 4 颗星 例：{@code 13800138000} → {@code 138****8000}
     */
    PHONE(SensitiveType::maskPhone),

    /**
     * 邮箱保留本地名首字符和完整域名，如 {@code a***@example.com}，本地名仅一位时改为 {@code *@example.com}
     */
    EMAIL(SensitiveType::maskEmail),

    /**
     * 身份证保留前 6 位和后 4 位，中间按实际长度填充星号
     */
    ID_CARD(SensitiveType::maskIdCard),

    /**
     * 银行卡：保留前 4 位与后 4 位，中间按实际长度填充星号 例：16 位 {@code 6222021234567890} → {@code 6222********7890}
     */
    BANK_CARD(SensitiveType::maskBankCard);

    /**
     * 当前敏感类型对应的文本脱敏规则
     */
    private final UnaryOperator<String> masker;

    /**
     * 为敏感字段类型绑定脱敏函数
     *
     * @param masker 当前类型采用的字符串脱敏策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    SensitiveType(UnaryOperator<String> masker) {
        this.masker = masker;
    }

    /**
     * 执行脱敏；空值或纯空白字符串原样返回，由上游决定是否替换为占位符
     *
     * @param plain 明文字符串
     * @return {@link String} 脱敏后的字符串
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public String mask(String plain) {
        if (StringUtils.isBlank(plain)) {
            return plain;
        }
        return masker.apply(plain);
    }

    /**
     * 对日志中的令牌和密钥打码，保留前四位与后四位
     *
     * @param token 明文令牌或密钥，可为空
     * @return {@link String} 打码结果；空白或长度不超过八位时返回 {@code ***}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public static String maskToken(String token) {
        if (StringUtils.isBlank(token) || token.length() <= 8) {
            return Chars.MASK;
        }
        return token.substring(0, 4) + Chars.FOUR_CHAR_MASK + token.substring(token.length() - 4);
    }

    /**
     * 电话号码保留前三位和后四位；长度不足时全部遮蔽
     *
     * @param phone 已由上层排除空白的电话号码
     * @return {@link String} 遮蔽中间部分后的号码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    private static String maskPhone(String phone) {
        // 保留前 3 + 后 4 位，长度不足以隐藏中间任意一位时整体打码，避免原文全量输出
        if (phone.length() <= 7) {
            return repeat(phone.length());
        }
        return phone.substring(0, 3) + Chars.FOUR_CHAR_MASK + phone.substring(phone.length() - 4);
    }

    /**
     * 脱敏邮箱地址，保留首个字符和域名
     *
     * @param email 原始邮箱地址
     * @return {@link String} 脱敏后的邮箱地址
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    private static String maskEmail(String email) {
        int atIndex = email.indexOf(Chars.AT);
        if (atIndex <= 0) {
            return repeat(email.length());
        }
        String local = email.substring(0, atIndex);
        String domain = email.substring(atIndex);
        if (local.length() == 1) {
            return Chars.ASTERISK + domain;
        }
        return local.charAt(0) + Chars.MASK + domain;
    }

    /**
     * 脱敏身份证号，保留前六位和后四位
     *
     * @param idCard 原始身份证号
     * @return {@link String} 脱敏后的身份证号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    private static String maskIdCard(String idCard) {
        // 保留前 6 + 后 4 位，长度等于两端保留位数时中段无字符可打码，整体打码避免原文全量输出
        if (idCard.length() <= 10) {
            return repeat(idCard.length());
        }
        int starCount = idCard.length() - 10;
        return idCard.substring(0, 6) + StringUtils.repeat(Chars.ASTERISK, starCount) + idCard.substring(idCard.length() - 4);
    }

    /**
     * 脱敏银行卡号，保留前四位和后四位
     *
     * @param bankCard 原始银行卡号
     * @return {@link String} 脱敏后的银行卡号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    private static String maskBankCard(String bankCard) {
        // 保留前 4 + 后 4 位，长度等于两端保留位数时中段无字符可打码，整体打码避免原文全量输出
        if (bankCard.length() <= 8) {
            return repeat(bankCard.length());
        }
        int starCount = bankCard.length() - 8;
        return bankCard.substring(0, 4) + StringUtils.repeat(Chars.ASTERISK, starCount) + bankCard.substring(bankCard.length() - 4);
    }

    /**
     * 生成指定长度的掩码
     *
     * @param length 掩码长度
     * @return {@link String} 由星号组成的字符串
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    private static String repeat(int length) {
        return StringUtils.repeat(Chars.ASTERISK, length);
    }
}
