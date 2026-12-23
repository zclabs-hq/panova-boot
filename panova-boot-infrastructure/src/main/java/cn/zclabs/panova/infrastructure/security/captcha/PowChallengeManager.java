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

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.util.HashUtils;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.security.AuthRedisKeys;
import cn.zclabs.panova.infrastructure.security.SecurityProperties;
import lombok.extern.slf4j.Slf4j;
import org.altcha.altcha.v2.Altcha;
import org.apache.commons.lang3.BooleanUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;

/**
 * 生成并校验 ALTCHA v2 登录挑战，按签名核对答案，每份挑战仅可使用一次
 * 根据 {@code panova.security.captcha-hmac-key} 计算不同用途的签名密钥，未配置时随机生成且仅适用于单实例；难度和有效期由调用方提供
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-15
 */
@Slf4j
@Component
public class PowChallengeManager {

    /**
     * 计算密钥使用的算法；每次尝试执行一次 SHA-256，计数器上限控制搜索范围
     */
    private static final String ALGORITHM = "SHA-256";

    /**
     * 每次尝试计算密钥时的迭代次数
     */
    private static final int COST = 1;

    /**
     * 客户端提交的登录安全校验数据长度上限；超长时直接拒绝，避免解析过大的 JSON
     */
    public static final int MAX_PAYLOAD_LENGTH = 4096;

    /**
     * 签名密钥最短长度
     */
    private static final int MIN_HMAC_KEY_LENGTH = 32;

    /**
     * 已使用校验参数的标记键：{@code panova:auth:pow-used:{salt 摘要}}
     */
    private static final String USED_KEY_TEMPLATE = AuthRedisKeys.PREFIX + "pow-used:%s";

    /**
     * Redis 操作工具，记录已使用的校验参数
     */
    private final RedisClient redisClient;

    /**
     * 签名计算参数的子密钥
     */
    private final String challengeSecret;

    /**
     * 用于签名正确答案密钥的子密钥
     */
    private final String keySecret;

    /**
     * 计数器随机源
     */
    private final SecureRandom random = new SecureRandom();

    /**
     * 读取签名密钥，并按不同用途生成两把子密钥；配置了但长度不足时启动失败
     *
     * @param securityProperties 应用安全配置
     * @param redisClient        Redis 操作工具，记录已使用的校验参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    public PowChallengeManager(SecurityProperties securityProperties, RedisClient redisClient) {
        this.redisClient = redisClient;
        String masterKey = readMasterKey(securityProperties.getCaptchaHmacKey());
        this.challengeSecret = HashUtils.hmacSha256Hex(masterKey, "panova:pow:challenge");
        this.keySecret = HashUtils.hmacSha256Hex(masterKey, "panova:pow:key");
    }

    /**
     * 生成本次登录使用的校验参数和签名
     *
     * @param maxNumber 计数器上限，服务端在 [maxNumber / 2, maxNumber) 内随机选定答案
     * @param ttl       校验参数有效期
     * @return {@link PowChallenge} 已签名的校验参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    public PowChallenge createChallenge(int maxNumber, Duration ttl) {
        // 1. 在搜索范围的后一半随机选定计数器，避免答案过于靠近搜索起点
        int lowerBound = maxNumber / 2;
        int counter = lowerBound + random.nextInt(maxNumber - lowerBound);

        // 2. 由 ALTCHA 算出该计数器对应的密钥前缀，并用两把子密钥分别签名计算参数和正确答案对应的密钥
        Altcha.CreateChallengeOptions options = new Altcha.CreateChallengeOptions()
            .algorithm(ALGORITHM)
            .cost(COST)
            .counter(counter)
            .expiresInSeconds(ttl.toSeconds())
            .hmacSignatureSecret(challengeSecret)
            .hmacKeySignatureSecret(keySecret);
        Altcha.Challenge challenge;
        try {
            challenge = Altcha.createChallenge(options);
        } catch (Exception ex) {
            throw new IllegalStateException("生成登录安全校验参数失败", ex);
        }

        // 3. 只把计算参数和签名交给前端，正确的计数器不出现在返回值中
        return CaptchaAssembler.INSTANCE.toPowChallenge(challenge);
    }

    /**
     * 校验客户端提交的登录安全校验数据，通过后将这份校验参数标记为已使用
     *
     * @param payload 客户端提交的 Base64 字符串，包含校验参数及计算结果
     * @return {@code boolean} 签名有效、未过期、计算结果正确且首次使用时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    public boolean verify(String payload) {
        // 1. 先拒绝空字符串和超长提交内容，减少后续 JSON 解析处理的数据量
        if (StringUtils.isBlank(payload) || payload.length() > MAX_PAYLOAD_LENGTH) {
            return false;
        }

        // 2. 解析提交数据，再校验签名、有效期和计算结果；格式错误按校验失败处理
        Altcha.Payload parsed;
        Altcha.VerifySolutionResult result;
        try {
            parsed = Altcha.parsePayload(payload);
            result = Altcha.verifySolution(parsed.challenge(), parsed.solution(), challengeSecret, keySecret, null);
        } catch (Exception ex) {
            log.debug("登录安全校验数据无法解析", ex);
            return false;
        }
        if (!result.verified()) {
            log.debug("登录安全校验未通过 expired={} invalidSignature={} invalidSolution={}",
                result.expired(), result.invalidSignature(), result.invalidSolution());
            return false;
        }

        // 3. 用 salt 摘要记录已使用的校验参数，保留到校验参数过期；已有标记说明这份校验参数已使用，拒绝重复提交
        Altcha.ChallengeParameters params = parsed.challenge().parameters();
        String saltDigest = HashUtils.sha256Hex(params.salt());
        long remainingSeconds = params.expiresAt().longValue() - Instant.now().getEpochSecond();
        Duration keepFor = Duration.ofSeconds(Math.max(1L, remainingSeconds));
        Boolean firstUse = redisClient.setIfAbsent(USED_KEY_TEMPLATE.formatted(saltDigest), Chars.ONE, keepFor);
        if (BooleanUtils.isNotTrue(firstUse)) {
            log.warn("登录安全校验数据被重复提交 saltDigest={}", saltDigest);
            return false;
        }
        return true;
    }

    /**
     * 返回配置的签名密钥；未配置时随机生成一个仅本进程有效的密钥
     *
     * @param configuredKey 配置的签名密钥，可为空
     * @return {@link String} 签名密钥
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    private String readMasterKey(String configuredKey) {
        if (StringUtils.isBlank(configuredKey)) {
            log.warn("未配置 PANOVA_CAPTCHA_HMAC_KEY，登录安全校验使用本次启动随机生成的密钥；多实例部署必须配置相同的密钥");
            byte[] bytes = new byte[MIN_HMAC_KEY_LENGTH];
            random.nextBytes(bytes);
            return HexFormat.of().formatHex(bytes);
        }
        if (configuredKey.length() < MIN_HMAC_KEY_LENGTH) {
            throw new IllegalStateException("panova.security.captcha-hmac-key 至少需要 %d 个字符".formatted(MIN_HMAC_KEY_LENGTH));
        }
        return configuredKey;
    }
}
