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

package cn.zclabs.panova.infrastructure.lock;

import java.lang.annotation.*;
import java.util.concurrent.TimeUnit;

/**
 * 通过 Spring 代理在方法执行前获取 Redis 固定租约锁，方法结束后按持有者标识释放
 * <p>
 * 不提供自动续租，方法执行超过租约时锁可能已经释放；同类内部调用不经过代理切面
 *
 * <pre>{@code
 * &#64;DistributedLock(key = "'order:' + #orderId", waitTime = 3, leaseTime = 10)
 * public void processOrder(Long orderId) { ... }
 * }</pre>
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-24
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface DistributedLock {

    /**
     * 获取锁失败时默认使用的提示消息键，调用方据此识别抢锁失败
     */
    String DEFAULT_MESSAGE = "common.lock.busy";

    /**
     * 锁的 key，支持 SpEL 表达式
     *
     * @return {@link String} 锁键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    String key();

    /**
     * 锁 key 前缀
     *
     * @return {@link String} 前缀，默认 {@code panova:lock:}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    String prefix() default "panova:lock:";

    /**
     * 等待获取锁的最大时间
     *
     * @return {@code long} 等待时间，默认 3
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    long waitTime() default 3;

    /**
     * 锁的固定有效期，到期后由 Redis 自动删除，不随目标方法的执行时间延长
     *
     * @return {@code long} 租约时间，默认 10
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    long leaseTime() default 10;

    /**
     * 等待时间和锁租约共用的单位
     *
     * @return {@link TimeUnit} 时间单位，默认秒
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    TimeUnit timeUnit() default TimeUnit.SECONDS;

    /**
     * 获取锁失败时的提示消息
     *
     * @return {@link String} 提示消息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    String message() default DEFAULT_MESSAGE;
}
