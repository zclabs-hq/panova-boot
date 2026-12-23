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

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 校验邮箱并统一大小写
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class EmailUtils {

    /**
     * 邮箱格式：本地部分最长 64 个字符，域名至少包含一个点
     */
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]{1,64}@[^@\\s]+\\.[^@\\s]+$");

    /**
     * 邮箱去掉首尾空白并转小写后校验基本格式，总长度由使用方按存储约束校验
     *
     * @param email 原始邮箱
     * @return {@link String} 小写邮箱；为空或格式不合法时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static String normalize(String email) {
        if (StringUtils.isBlank(email)) {
            return null;
        }
        String normalized = email.strip().toLowerCase(Locale.ROOT);
        return EMAIL_PATTERN.matcher(normalized).matches() ? normalized : null;
    }

}
