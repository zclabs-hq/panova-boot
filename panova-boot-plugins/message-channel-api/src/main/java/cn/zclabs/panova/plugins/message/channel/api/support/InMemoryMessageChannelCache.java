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

package cn.zclabs.panova.plugins.message.channel.api.support;

import cn.zclabs.panova.plugins.message.channel.api.spi.MessageChannelCache;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 基于进程内存的默认缓存实现，仅在容器未提供 Redis 缓存实现或单元测试时回退使用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
public final class InMemoryMessageChannelCache implements MessageChannelCache {

    /**
     * 内存缓存允许的最大有效期上限，避免超长 Duration 计算纳秒时溢出
     */
    private static final Duration MAX_IN_MEMORY_TTL = Duration.ofDays(3650);

    /**
     * 缓存条目表
     */
    private final Map<String, Entry> entries = new ConcurrentHashMap<>();

    /**
     * 内存锁表
     */
    private final Map<String, Entry> locks = new ConcurrentHashMap<>();

    @Override
    public String get(String key) {
        if (key == null) {
            return null;
        }
        Entry entry = entries.get(key);
        if (entry == null) {
            return null;
        }
        if (entry.expired()) {
            entries.remove(key, entry);
            return null;
        }
        return entry.value;
    }

    @Override
    public void set(String key, String value, Duration ttl) {
        if (key == null || value == null || isInvalidTtl(ttl)) {
            return;
        }
        entries.entrySet().removeIf(entry -> entry.getValue().expired());
        entries.put(key, new Entry(value, computeExpiresAt(ttl)));
    }

    @Override
    public void delete(String key) {
        if (key == null) {
            return;
        }
        entries.remove(key);
    }

    @Override
    public void deleteIfEquals(String key, String expectedValue) {
        if (key == null || expectedValue == null) {
            return;
        }
        Entry existing = entries.get(key);
        if (existing == null) {
            return;
        }
        if (existing.expired() || existing.value.equals(expectedValue)) {
            entries.remove(key, existing);
        }
    }

    @Override
    public boolean tryLock(String lockKey, String owner, Duration ttl) {
        if (lockKey == null || owner == null || isInvalidTtl(ttl)) {
            return false;
        }
        locks.entrySet().removeIf(entry -> entry.getValue().expired());
        long expireAt = computeExpiresAt(ttl);
        Entry created = new Entry(owner, expireAt);
        Entry existing = locks.putIfAbsent(lockKey, created);
        if (existing == null) {
            return true;
        }
        if (existing.expired()) {
            return locks.replace(lockKey, existing, created);
        }
        return false;
    }

    @Override
    public void unlock(String lockKey, String owner) {
        if (lockKey == null || owner == null) {
            return;
        }
        Entry existing = locks.get(lockKey);
        if (existing != null && existing.value.equals(owner)) {
            locks.remove(lockKey, existing);
        }
    }

    /**
     * 判断有效期是否缺失或非正数
     *
     * @param ttl 有效期
     * @return {@code boolean} 非法时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static boolean isInvalidTtl(Duration ttl) {
        return ttl == null || ttl.isNegative() || ttl.isZero();
    }

    /**
     * 计算单调过期纳秒时间戳，对超大有效期做安全上限约束
     *
     * @param ttl 有效期
     * @return {@code long} 过期纳秒时间戳
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static long computeExpiresAt(Duration ttl) {
        long ttlNanos = ttl.compareTo(MAX_IN_MEMORY_TTL) > 0 ? MAX_IN_MEMORY_TTL.toNanos() : ttl.toNanos();
        return System.nanoTime() + ttlNanos;
    }

    /**
     * 带单调过期时间的内存缓存条目
     *
     * @param value     缓存值
     * @param expiresAt 过期时间戳（纳秒）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
        private record Entry(String value, long expiresAt) {

        /**
         * 创建缓存条目
         *
         * @param value     缓存值
         * @param expiresAt 过期时间戳（纳秒）
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-06
         */
        private Entry {
        }

            /**
             * 判断条目是否已过期
             *
             * @return {@code boolean} 已过期返回 true
             * @author payne.zhuang
             * @since 1.0.0 - 2026-12-06
             */
            private boolean expired() {
                return System.nanoTime() - expiresAt >= 0L;
            }
        }
}
