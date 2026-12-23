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

package cn.zclabs.panova.infrastructure.security.token;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.util.HashUtils;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;


/**
 * 计算访问令牌或刷新令牌的 SHA-256 摘要，供登录记录和会话缓存使用
 * 本类只计算摘要，不写数据库，也不决定其他存储是否保留令牌原文
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TokenHasher {

    /**
     * 按 UTF-8 字节计算 SHA-256 摘要，输出 64 个小写十六进制字符
     * 空白输入返回空字符串；非空白输入保留原字符，不先去除首尾空格
     *
     * @param token 明文令牌
     * @return {@link String} 64 个字符的摘要；入参空白时返回 {@code ""}
     * @throws IllegalStateException JVM 未注册 SHA-256 实现时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public static String sha256Hex(String token) {
        if (StringUtils.isBlank(token)) {
            return Chars.EMPTY;
        }
        return HashUtils.sha256Hex(token);
    }
}
