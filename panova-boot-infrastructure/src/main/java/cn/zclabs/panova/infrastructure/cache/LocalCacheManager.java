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

package cn.zclabs.panova.infrastructure.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.extern.slf4j.Slf4j;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * 按名称管理进程内 Caffeine 缓存，未注册时使用默认配置
 * 自定义容量和过期策略须在首次使用前注册，重复注册不覆盖原配置
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-25
 */
@Slf4j
public final class LocalCacheManager {

    /**
     * 默认最大缓存条数
     */
    private static final long DEFAULT_MAX_SIZE = 10_000L;

    /**
     * 默认写入后过期时间
     */
    private static final Duration DEFAULT_EXPIRE = Duration.ofMinutes(10);

    /**
     * 命名空间 → 缓存实例映射
     */
    private static final ConcurrentMap<String, Cache<String, Object>> CACHE_MAP = new ConcurrentHashMap<>();

    private LocalCacheManager() {
    }

    // ==================== 缓存注册 ====================

    /**
     * 注册一个命名缓存（如已存在则跳过）
     *
     * @param name             缓存命名空间
     * @param maxSize          最大条数
     * @param expireAfterWrite 写入后过期时间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public static void register(String name, long maxSize, Duration expireAfterWrite) {
        CACHE_MAP.computeIfAbsent(name, _ -> {
            log.info("注册本地缓存: name={}, maxSize={}, expire={}", name, maxSize, expireAfterWrite);
            return buildCache(maxSize, expireAfterWrite);
        });
    }

    // ==================== 读写操作 ====================

    /**
     * 从命名缓存获取值
     *
     * @param name 缓存命名空间
     * @param key  缓存键
     * @param <T>  值泛型
     * @return {@code T} 缓存值；不存在返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    @SuppressWarnings("unchecked")
    public static <T> T get(String name, String key) {
        return (T) getOrCreate(name).getIfPresent(key);
    }

    /**
     * 缓存未命中时调用 loader，非空结果保存到该键，空结果不缓存
     * 不缓存加载失败，加载器异常向调用方传播
     *
     * @param name   缓存命名空间
     * @param key    缓存键
     * @param loader 缓存中没有数据时调用的读取函数
     * @param <T>    值泛型
     * @return {@code T} 缓存值或加载后的值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    @SuppressWarnings("unchecked")
    public static <T> T getOrLoad(String name, String key, java.util.function.Supplier<T> loader) {
        return (T) getOrCreate(name).get(key, _ -> loader.get());
    }

    /**
     * 写入命名缓存，空值直接跳过，不删除或覆盖该键已有的值
     *
     * @param name  缓存命名空间
     * @param key   缓存键
     * @param value 缓存值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public static void put(String name, String key, Object value) {
        Optional.ofNullable(value).ifPresent(v -> getOrCreate(name).put(key, v));
    }

    // ==================== 删除缓存 ====================

    /**
     * 删除指定缓存键
     *
     * @param name 缓存命名空间
     * @param key  缓存键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public static void invalidate(String name, String key) {
        Optional.ofNullable(CACHE_MAP.get(name)).ifPresent(cache -> cache.invalidate(key));
    }

    /**
     * 清空指定命名空间的条目，保留缓存实例及已注册的容量和过期策略
     *
     * @param name 缓存命名空间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public static void invalidateAll(String name) {
        Optional.ofNullable(CACHE_MAP.get(name)).ifPresent(Cache::invalidateAll);
    }

    /**
     * 清空所有命名空间的条目，不删除已注册的缓存实例
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public static void invalidateAll() {
        CACHE_MAP.values().forEach(Cache::invalidateAll);
    }

    // ==================== 统计信息 ====================

    /**
     * 获取指定命名空间的预估缓存条数
     *
     * @param name 缓存命名空间
     * @return {@code long} 预估条数；命名空间不存在返回 0
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public static long estimatedSize(String name) {
        return Optional.ofNullable(CACHE_MAP.get(name)).map(Cache::estimatedSize).orElse(0L);
    }

    // ==================== 内部方法 ====================

    /**
     * 获取命名缓存，未注册时按默认容量和过期策略创建
     *
     * @param name 本地缓存命名空间
     * @return {@link Cache} 该命名空间的缓存实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    private static Cache<String, Object> getOrCreate(String name) {
        return CACHE_MAP.computeIfAbsent(name, _ -> buildCache(DEFAULT_MAX_SIZE, DEFAULT_EXPIRE));
    }

    /**
     * 按指定容量和写入后过期时间创建缓存实例，读取不会延长条目的有效期
     *
     * @param maxSize          最大条目数
     * @param expireAfterWrite 写入后的过期时间
     * @return {@link Cache} Caffeine 缓存实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    private static Cache<String, Object> buildCache(long maxSize, Duration expireAfterWrite) {
        return Caffeine.newBuilder().maximumSize(maxSize).expireAfterWrite(expireAfterWrite).build();
    }
}
