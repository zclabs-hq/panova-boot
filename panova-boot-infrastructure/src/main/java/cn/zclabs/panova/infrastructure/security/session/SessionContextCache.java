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

package cn.zclabs.panova.infrastructure.security.session;

import cn.dev33.satoken.SaManager;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.security.AuthRedisKeys;
import cn.zclabs.panova.infrastructure.security.token.TokenHasher;
import cn.zclabs.panova.infrastructure.sensitive.SensitiveType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 按访问令牌缓存会话上下文，键格式为 {@code panova:auth:session:{sha256(tokenValue)}}
 * 各设备独立切换工作区，缓存有效期由 Sa-Token 或调用方提供，缓存不代替令牌校验
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-21
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SessionContextCache {

    /**
     * 当前登录租户信息的 Redis 键模板：{@code panova:auth:session:{sha256(tokenValue)}}
     *
     * @since 1.0.0 - 2026-03-21
     */
    private static final String KEY_TEMPLATE = AuthRedisKeys.PREFIX + "session:%s";

    /**
     * Sa-Token 配置为永不过期时的缓存有效期，缓存过期后由 {@link UserContextProvider} 从登录记录恢复
     */
    private static final Duration NEVER_EXPIRE_FALLBACK_TTL = Duration.ofDays(30);

    private final RedisClient redisClient;

    /**
     * 保存指定令牌的会话上下文，有效期取当前 Sa-Token 配置，从本次写入开始计算
     * 配置为永不过期时使用 30 天缓存，不查询该令牌的实际剩余时长
     *
     * @param tokenValue 登录令牌值
     * @param session    会话
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    public void save(String tokenValue, UserContext.Session session) {
        save(tokenValue, session, accessTokenTimeout());
    }

    /**
     * 保存指定令牌的会话上下文，由调用方提供有效期
     * 代入登录或恢复缓存时，应由调用方与令牌剩余有效期保持一致，本方法不再核对
     *
     * @param tokenValue 登录令牌值
     * @param session    会话
     * @param ttl        缓存存活时长，应与登录令牌的剩余有效期一致
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    public void save(String tokenValue, UserContext.Session session, Duration ttl) {
        redisClient.setObject(buildKey(tokenValue), session, ttl);
        log.debug("写入会话上下文缓存, contextType={}, tenantId={}", session.contextType(), session.tenantId());
    }

    /**
     * 读取指定 token 的会话上下文缓存
     *
     * @param tokenValue 登录令牌值
     * @return {@link Optional} 会话上下文；缓存缺失或无法解析时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    public Optional<UserContext.Session> get(String tokenValue) {
        return Optional.ofNullable(redisClient.getObject(buildKey(tokenValue), UserContext.Session.class));
    }

    /**
     * 一次读取多个访问令牌的会话上下文，供心跳等批量核对场景使用，不逐个令牌往返
     *
     * @param tokenValues 访问令牌明文集合
     * @return {@link Map} 令牌到会话上下文；缓存缺失的令牌不在结果中
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    public Map<String, UserContext.Session> getAll(Collection<String> tokenValues) {
        Map<String, String> tokenByKey = tokenValues.stream().distinct()
            .collect(Collectors.toMap(this::buildKey, Function.identity()));
        Map<String, UserContext.Session> result = new HashMap<>();
        redisClient.getObjects(tokenByKey.keySet(), UserContext.Session.class)
            .forEach((key, session) -> result.put(tokenByKey.get(key), session));
        return result;
    }

    /**
     * 删除指定登录令牌的当前租户缓存，退出登录或会话被强制下线时调用
     *
     * @param tokenValue 登录令牌值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    public void evict(String tokenValue) {
        redisClient.delete(buildKey(tokenValue));
        log.debug("驱逐会话上下文缓存, token={}", SensitiveType.maskToken(tokenValue));
    }

    /**
     * 生成指定登录令牌的 Redis 键，键中使用 SHA-256 摘要，不保存完整 JWT
     *
     * @param tokenValue 登录令牌值
     * @return {@link String} Redis key
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    private String buildKey(String tokenValue) {
        return KEY_TEMPLATE.formatted(TokenHasher.sha256Hex(tokenValue));
    }

    /**
     * 读取普通登录的配置有效期；配置值非正数时回退为 30 天
     * 缓存缺失后的会话恢复由 {@link UserContextProvider} 负责
     *
     * @return {@link Duration} 缓存超时时间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    private Duration accessTokenTimeout() {
        long timeout = SaManager.getConfig().getTimeout();
        // Sa-Token 的永不过期标记不能直接作为 Redis TTL，改用固定的缓存有效期
        return timeout > 0 ? Duration.ofSeconds(timeout) : NEVER_EXPIRE_FALLBACK_TTL;
    }
}
