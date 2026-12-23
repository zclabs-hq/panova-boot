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

import cn.zclabs.panova.common.util.HashUtils;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;

/**
 * 登录行为验证码的一次性通行令牌 {@code captchaToken}
 * <p>
 * 用户通过行为验证码后签发，绑定提交验证码时填写的账号；登录时校验并删除；存储结构为
 * {@code panova:auth:captcha-pass:{tokenValue} → 账号摘要}，Redis 中不保存账号明文
 * 令牌只能用一次，换一个账号使用时同样会被删除并判定无效，避免一次验证被拿去尝试多个账号
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-15
 */
@Slf4j
@Component
public class CaptchaPassTokenManager extends AbstractRedisTokenManager {

    /**
     * 构造验证码通行令牌管理器
     *
     * @param redisClient Redis 操作工具
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    public CaptchaPassTokenManager(RedisClient redisClient) {
        super(redisClient);
    }

    /**
     * 返回验证码通行令牌的 Redis 类型段
     *
     * @return {@link String} 固定为 {@code captcha-pass}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    @Override
    protected String keyType() {
        return "captcha-pass";
    }

    /**
     * 为通过验证码的账号签发通行令牌
     *
     * @param account 提交验证码时填写的登录账号
     * @param ttl     令牌有效期
     * @return {@link String} 通行令牌
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    public String issue(String account, Duration ttl) {
        return issueToken(HashUtils.sha256Hex(account), ttl);
    }

    /**
     * 读取并删除通行令牌，再核对绑定账号；无论核对结果如何，令牌读取后都已删除
     *
     * @param captchaToken 通行令牌
     * @param account      本次登录的账号
     * @return {@code boolean} 令牌存在且绑定的是该账号时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    public boolean consume(String captchaToken, String account) {
        if (StringUtils.isAnyBlank(captchaToken, account)) {
            return false;
        }

        // 1. 读出令牌绑定的账号摘要并同时删除，令牌只能用一次；不存在说明已用过或已过期
        String boundDigest = readAndDeleteValue(captchaToken);
        if (boundDigest == null) {
            return false;
        }

        // 2. 用恒定时间比较（MessageDigest.isEqual）核对账号摘要，避免通过响应耗时推测摘要内容；不一致时令牌同样已作废
        boolean matched = MessageDigest.isEqual(boundDigest.getBytes(StandardCharsets.UTF_8),
            HashUtils.sha256Hex(account).getBytes(StandardCharsets.UTF_8));
        if (!matched) {
            log.warn("验证码通行令牌与登录账号不一致，已作废");
        }
        return matched;
    }
}
