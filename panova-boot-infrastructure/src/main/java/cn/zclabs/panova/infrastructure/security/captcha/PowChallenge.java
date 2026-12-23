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

package cn.zclabs.panova.infrastructure.security.captcha;

/**
 * 登录页自动计算所需的参数和签名，JSON 结构遵循 ALTCHA v2 协议
 *
 * @param parameters 计算参数，签名覆盖其中全部字段
 * @param signature  计算参数的 HMAC 签名
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-14
 */
public record PowChallenge(Parameters parameters, String signature) {

    /**
     * 浏览器计算使用的参数；从 0 开始逐个尝试计数器，直到计算出的密钥以 {@code keyPrefix} 开头
     *
     * @param algorithm    计算密钥使用的算法
     * @param nonce        随机串，与计数器拼接后参与密钥计算
     * @param salt         随机盐，同时作为防重放标识
     * @param cost         密钥计算的迭代次数
     * @param keyLength    计算出的密钥的字节数
     * @param keyPrefix    计算出的密钥需要匹配的前缀（十六进制）
     * @param keySignature 正确计算出的密钥的 HMAC 签名，服务端据此校验计算结果而不必重复计算
     * @param expiresAt    过期时间，Unix 秒
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    public record Parameters(
        String algorithm,
        String nonce,
        String salt,
        int cost,
        int keyLength,
        String keyPrefix,
        String keySignature,
        long expiresAt) {
    }
}
