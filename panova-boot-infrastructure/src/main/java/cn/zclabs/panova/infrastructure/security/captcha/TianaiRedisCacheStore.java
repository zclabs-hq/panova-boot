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

import cloud.tianai.captcha.cache.CacheStore;
import cloud.tianai.captcha.common.AnyMap;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.cache.RedisClient;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * tianai 验证码数据的 Redis 存储，替代 tianai 自带的本地缓存
 * <p>
 * 本地缓存会启动定时清理线程，多实例部署时在 A 实例生成的验证码也无法到 B 实例校验，所以统一存到 Redis
 * 校验数据（正确位置的比例、容错值和类型）序列化为 JSON 保存；读回后由 {@link AnyMap} 按需转换数值类型，
 * JSON 往返后浮点数变成 {@code Double} 不影响校验
 * <p>
 * 本类不是 Spring Bean，由 {@link BehaviorCaptchaManager} 创建；Redis 连接由 Spring 管理，{@link #close()} 不做处理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-14
 */
public class TianaiRedisCacheStore implements CacheStore {

    /**
     * Redis 操作工具
     */
    private final RedisClient redisClient;

    /**
     * 创建 Redis 存储
     *
     * @param redisClient Redis 操作工具
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    public TianaiRedisCacheStore(RedisClient redisClient) {
        this.redisClient = redisClient;
    }

    /**
     * 读取验证码数据，不删除
     *
     * @param key Redis 键
     * @return {@link AnyMap} 验证码数据；不存在时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    @Override
    public AnyMap getCache(String key) {
        return redisClient.getObject(key, AnyMap.class);
    }

    /**
     * 原子读取并删除验证码数据（{@code GETDEL}）；tianai 校验前调用，保证同一个验证码只能提交一次
     *
     * @param key Redis 键
     * @return {@link AnyMap} 验证码数据；不存在时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    @Override
    public AnyMap getAndRemoveCache(String key) {
        return parse(redisClient.getAndDelete(key));
    }

    /**
     * 保存验证码数据
     *
     * @param key      Redis 键
     * @param data     验证码数据
     * @param expire   有效期
     * @param timeUnit 有效期单位
     * @return {@code boolean} 序列化失败时为 false，tianai 会据此报生成失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    @Override
    public boolean setCache(String key, AnyMap data, Long expire, TimeUnit timeUnit) {
        String json = JsonUtils.toJson(data);
        if (json == null) {
            return false;
        }
        redisClient.set(key, json, toDuration(expire, timeUnit));
        return true;
    }

    /**
     * 计数加一；首次计数时设置有效期；验证码的生成和校验流程不会调用，为完整实现 tianai 接口而保留
     *
     * @param key      Redis 键
     * @param delta    增量
     * @param expire   有效期；为 null 时不设置
     * @param timeUnit 有效期单位
     * @return {@link Long} 计数后的值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    @Override
    public Long incr(String key, long delta, Long expire, TimeUnit timeUnit) {
        return expire == null
            ? redisClient.increment(key, delta)
            : redisClient.incrementInWindow(key, delta, toDuration(expire, timeUnit));
    }

    /**
     * 读取计数值
     *
     * @param key Redis 键
     * @return {@link Long} 计数值；不存在时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    @Override
    public Long getLong(String key) {
        return redisClient.getLong(key);
    }

    /**
     * Redis 连接由 Spring 管理，这里不需要释放资源
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    @Override
    public void close() {
    }

    /**
     * 把 Redis 中的 JSON 解析为 tianai 使用的 {@link AnyMap}
     *
     * @param json Redis 中保存的 JSON
     * @return {@link AnyMap} 验证码数据；键不存在时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    private static AnyMap parse(String json) {
        return JsonUtils.fromJson(json, AnyMap.class);
    }

    /**
     * 把 tianai 传入的有效期转换为 {@link Duration}
     *
     * @param expire   有效期数值
     * @param timeUnit 有效期单位
     * @return {@link Duration} 有效期
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    private static Duration toDuration(long expire, TimeUnit timeUnit) {
        return Duration.of(expire, timeUnit.toChronoUnit());
    }
}
