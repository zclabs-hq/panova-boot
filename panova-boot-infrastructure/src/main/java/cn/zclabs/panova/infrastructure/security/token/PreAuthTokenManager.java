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

import cn.zclabs.panova.infrastructure.cache.RedisClient;
import com.google.common.primitives.Longs;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;

/**
 * 保存登录选租户所需的一次性 {@code preAuthToken}，读取后立即删除
 * 键值格式为 {@code panova:auth:pre-auth:{tokenValue} → userId}，正式登录由调用方完成
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
@Slf4j
@Component
public class PreAuthTokenManager extends AbstractRedisTokenManager {

    /**
     * 预登录令牌有效期，令牌只用于多租户成员登录后选择租户，不作为正式访问令牌
     */
    private static final Duration TTL = Duration.ofMinutes(5);

    /**
     * 构造预登录令牌管理器
     *
     * @param redisClient Redis 操作工具
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public PreAuthTokenManager(RedisClient redisClient) {
        super(redisClient);
    }

    /**
     * 返回预登录令牌的 Redis 类型段
     *
     * @return {@link String} 固定为 {@code pre-auth}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @Override
    protected String keyType() {
        return "pre-auth";
    }

    /**
     * 签发预登录令牌并存入 Redis（短期有效）
     *
     * @param userId 已通过密码校验的用户 ID
     * @return {@link String} 预登录令牌值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public String issue(Long userId) {
        String preAuthToken = issueToken(Long.toString(userId), TTL);
        log.debug("签发预登录令牌, userId={}", userId);
        return preAuthToken;
    }

    /**
     * 原子读取并删除令牌后解析用户 ID，后续校验失败也不恢复，保证一次性使用
     *
     * @param preAuthToken 预登录令牌值
     * @return {@link Optional} 绑定的用户 ID；空白令牌、记录缺失或绑定值无法解析时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public Optional<Long> consume(String preAuthToken) {
        if (StringUtils.isBlank(preAuthToken)) {
            return Optional.empty();
        }
        String value = readAndDeleteValue(preAuthToken);
        if (value == null) {
            return Optional.empty();
        }
        Long userId = Longs.tryParse(value);
        if (userId == null) {
            log.warn("预登录令牌数据格式异常，已清理记录");
        }
        return Optional.ofNullable(userId);
    }
}
