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

package cn.zclabs.panova.common.util;

import cn.zclabs.panova.common.constants.Chars;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;

import java.util.regex.Pattern;

/**
 * 校验电话号码，并统一为 E.164 格式
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PhoneUtils {

    /**
     * E.164 手机号：加号、国家码和号码，共 7 到 15 位数字
     */
    private static final Pattern E164_PATTERN = Pattern.compile("^\\+[1-9]\\d{6,14}$");

    /**
     * 中国大陆手机号，未带国家码时按 +86 补齐
     */
    private static final Pattern CN_MOBILE_PATTERN = Pattern.compile("^1\\d{10}$");

    /**
     * 手机号中允许出现的分隔符：空白、短横线和括号
     */
    private static final Pattern PHONE_SEPARATOR = Pattern.compile("[\\s\\-()]");

    /**
     * 中国大陆国家码
     */
    private static final String CN_COUNTRY_CODE = "+86";

    /**
     * 国际拨号前缀，统一号码格式时替换为加号
     */
    private static final String INTERNATIONAL_PREFIX = "00";

    /**
     * 手机号转成 E.164 格式后校验
     *
     * @param phone 原始电话号码
     * @return {@link String} E.164 手机号；格式不合法时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static String normalize(String phone) {
        if (StringUtils.isBlank(phone)) {
            return null;
        }
        String digits = PHONE_SEPARATOR.matcher(phone.strip()).replaceAll(Chars.EMPTY);
        if (digits.startsWith(INTERNATIONAL_PREFIX)) {
            digits = "+" + digits.substring(INTERNATIONAL_PREFIX.length());
        } else if (CN_MOBILE_PATTERN.matcher(digits).matches()) {
            digits = CN_COUNTRY_CODE + digits;
        }
        return E164_PATTERN.matcher(digits).matches() ? digits : null;
    }

}
