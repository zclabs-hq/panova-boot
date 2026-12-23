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

import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.security.AuthRedisKeys;

import java.time.Duration;

/**
 * 登录令牌的 Redis 基类，使用 32 位无连字符 UUID，不建立正式登录态
 * 键格式为 {@code panova:auth:{keyType}:{tokenValue}}，子类负责绑定值的编码和解析
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
public abstract class AbstractRedisTokenManager {

    /**
     * 登录相关令牌的 Redis 键模板：{@code panova:auth:{keyType}:{tokenValue}}
     */
    private static final String KEY_TEMPLATE = AuthRedisKeys.PREFIX + "%s:%s";

    /**
     * 读写带有效期的令牌记录
     */
    protected final RedisClient redisClient;

    /**
     * 注入令牌存储与签发配置，具体令牌类型由子类定义
     *
     * @param redisClient 令牌 Redis 存储客户端
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    protected AbstractRedisTokenManager(RedisClient redisClient) {
        this.redisClient = redisClient;
    }

    /**
     * 返回 Redis 键中的令牌类型，如 {@code refresh-token} 或 {@code pre-auth}
     *
     * @return {@link String} 令牌类型段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    protected abstract String keyType();

    /**
     * 生成长度为 32 个字符的无连字符 UUID 令牌，并把关联数据写入 Redis
     *
     * @param value   令牌绑定值（如 {@code userId:tenantId}）
     * @param timeout 存活时间
     * @return {@link String} 新签发的令牌值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    protected String issueToken(String value, Duration timeout) {
        String tokenValue = UuidUtils.compactUuid();
        redisClient.set(buildKey(tokenValue), value, timeout);
        return tokenValue;
    }

    /**
     * 读取令牌绑定值，不删除记录或延长有效期
     *
     * @param tokenValue 令牌值
     * @return {@link String} 绑定值；键不存在返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    protected String readValue(String tokenValue) {
        return redisClient.get(buildKey(tokenValue));
    }

    /**
     * 原子读取并删除令牌绑定值（Redis {@code GETDEL}），用于读取后立即作废的一次性令牌，
     * 并发下同一令牌只有一个调用方拿到值
     *
     * @param tokenValue 令牌值
     * @return {@link String} 绑定值；键不存在返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    protected String readAndDeleteValue(String tokenValue) {
        return redisClient.getAndDelete(buildKey(tokenValue));
    }

    /**
     * 删除令牌对应的 Redis 键
     *
     * @param tokenValue 令牌值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    protected void deleteToken(String tokenValue) {
        redisClient.delete(buildKey(tokenValue));
    }

    /**
     * 生成令牌使用的 Redis 键
     *
     * @param tokenValue 令牌值
     * @return {@link String} Redis 键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    protected String buildKey(String tokenValue) {
        return KEY_TEMPLATE.formatted(keyType(), tokenValue);
    }
}
