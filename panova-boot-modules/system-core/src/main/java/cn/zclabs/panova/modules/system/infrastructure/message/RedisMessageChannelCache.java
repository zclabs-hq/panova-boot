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

package cn.zclabs.panova.modules.system.infrastructure.message;

import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.plugins.message.channel.api.spi.MessageChannelCache;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.BooleanUtils;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 基于 {@link RedisClient} 的消息渠道插件缓存与短期互斥锁实现
 * <p>
 * 供企业微信、飞书、钉钉等消息渠道插件缓存应用令牌和用户标识映射，Redis 不可用时记录警告，发送流程仍可直接请求令牌
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisMessageChannelCache implements MessageChannelCache {

    private final RedisClient redisClient;

    @Override
    public String get(String key) {
        if (key == null) {
            return null;
        }
        try {
            return redisClient.get(key);
        } catch (RuntimeException ex) {
            log.warn("读取消息渠道缓存失败, key={}", key, ex);
            return null;
        }
    }

    @Override
    public void set(String key, String value, Duration ttl) {
        if (key == null || value == null || ttl == null || ttl.isNegative() || ttl.isZero()) {
            return;
        }
        try {
            redisClient.set(key, value, ttl);
        } catch (RuntimeException ex) {
            log.warn("写入消息渠道缓存失败, key={}", key, ex);
        }
    }

    @Override
    public void delete(String key) {
        if (key == null) {
            return;
        }
        try {
            redisClient.delete(key);
        } catch (RuntimeException ex) {
            log.warn("删除消息渠道缓存失败, key={}", key, ex);
        }
    }

    @Override
    public void deleteIfEquals(String key, String expectedValue) {
        if (key == null || expectedValue == null) {
            return;
        }
        try {
            redisClient.deleteIfValueEquals(key, expectedValue);
        } catch (RuntimeException ex) {
            log.warn("条件删除消息渠道缓存失败, key={}", key, ex);
        }
    }

    @Override
    public boolean tryLock(String lockKey, String owner, Duration ttl) {
        if (lockKey == null || owner == null || ttl == null || ttl.isNegative() || ttl.isZero()) {
            return false;
        }
        try {
            return BooleanUtils.isTrue(redisClient.setIfAbsent(lockKey, owner, ttl));
        } catch (RuntimeException ex) {
            log.warn("获取消息渠道刷新锁失败，按放行降级, lockKey={}", lockKey, ex);
            return true;
        }
    }

    @Override
    public void unlock(String lockKey, String owner) {
        if (lockKey == null || owner == null) {
            return;
        }
        try {
            redisClient.deleteIfValueEquals(lockKey, owner);
        } catch (RuntimeException ex) {
            log.warn("释放消息渠道刷新锁失败, lockKey={}", lockKey, ex);
        }
    }
}
