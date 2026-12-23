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

package cn.zclabs.panova.plugins.message.channel.api.spi;

import java.time.Duration;

/**
 * 消息渠道插件共用的缓存与互斥锁扩展点，默认由系统模块基于 Redis 实现
 * <p>
 * 用于跨实例共享第三方平台应用令牌以及用户标识映射缓存，避免插件直接依赖基础设施模块
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
public interface MessageChannelCache {

    /**
     * 读取缓存的字符串值
     *
     * @param key 缓存键
     * @return {@link String} 缓存值；不存在或已过期时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    String get(String key);

    /**
     * 写入缓存的字符串值并设置有效期
     *
     * @param key   缓存键
     * @param value 缓存值
     * @param ttl   有效期，须大于零
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    void set(String key, String value, Duration ttl);

    /**
     * 删除缓存键
     *
     * @param key 缓存键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    void delete(String key);

    /**
     * 当前缓存值与期望值一致时删除缓存键，避免误删其他线程刚写入的新值
     *
     * @param key           缓存键
     * @param expectedValue 期望的当前缓存值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    void deleteIfEquals(String key, String expectedValue);

    /**
     * 尝试获取短期互斥锁，防止并发刷新同一应用令牌
     *
     * @param lockKey 锁键
     * @param owner   本次持锁标识
     * @param ttl     锁过期时间
     * @return {@code boolean} 获取成功返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    boolean tryLock(String lockKey, String owner, Duration ttl);

    /**
     * 按持锁标识释放互斥锁，仅当锁仍由当前标识持有时删除
     *
     * @param lockKey 锁键
     * @param owner   本次持锁标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    void unlock(String lockKey, String owner);
}
