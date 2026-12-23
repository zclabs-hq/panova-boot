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

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * 摘要计算工具，用于生成定长的去重键、缓存键、指纹和不同用途的子密钥，不用于密码存储
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
public final class HashUtils {

    /**
     * SHA-256 算法名
     */
    private static final String SHA_256 = "SHA-256";

    /**
     * HMAC-SHA256 算法名
     */
    private static final String HMAC_SHA_256 = "HmacSHA256";

    private HashUtils() {
    }

    /**
     * 按 UTF-8 字节计算 SHA-256，输出 64 个小写十六进制字符
     *
     * @param input 原文，不能为 null；允许空字符串
     * @return {@link String} 摘要
     * @throws IllegalStateException 运行环境没有 SHA-256 实现时抛出；Java 规范要求每个运行环境都提供，正常不会发生
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance(SHA_256);
            return HexFormat.of().formatHex(digest.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    /**
     * 用密钥对原文计算 HMAC-SHA256，密钥和原文都按 UTF-8 编码，输出 64 个小写十六进制字符
     *
     * @param key   密钥，不能为 null 或空字符串
     * @param input 原文，不能为 null；允许空字符串
     * @return {@link String} 消息认证码
     * @throws IllegalStateException 运行环境不支持 HMAC-SHA256，或密钥初始化失败时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static String hmacSha256Hex(String key, String input) {
        return HexFormat.of().formatHex(hmacSha256(key, input));
    }

    /**
     * 用密钥对原文计算 HMAC-SHA256，返回原始字节，供签名比对直接使用
     * 密钥和原文均按 UTF-8 编码
     *
     * @param key   密钥，不能为 null 或空字符串
     * @param input 原文，不能为 null；允许空字符串
     * @return {@code byte[]} 32 字节的消息认证码
     * @throws IllegalStateException 运行环境不支持 HMAC-SHA256，或密钥初始化失败时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static byte[] hmacSha256(String key, String input) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA_256);
            mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), HMAC_SHA_256));
            return mac.doFinal(input.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
