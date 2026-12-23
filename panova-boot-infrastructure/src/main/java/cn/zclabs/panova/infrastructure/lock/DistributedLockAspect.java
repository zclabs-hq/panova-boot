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

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.expression.MethodExpressionVariables;
import cn.zclabs.panova.infrastructure.expression.SpelExpressionEvaluator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.BooleanUtils;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 通过 Redis 的带有效期条件写入获取锁，持有锁时执行目标方法，结束后按持有者标识释放
 * <p>
 * 获取失败时按固定间隔轮询，不自动续租；表达式结果直接与锁键前缀拼接
 * <p>
 * 切面顺序排在事务前面：同一方法同时声明事务时，先拿锁再开事务，事务提交后才释放锁
 * 若事务在外层执行，等待锁时可能占用数据库连接，且锁会先于事务提交释放，后续请求可能读到尚未提交的数据状态
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-24
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
@Order(Ordered.LOWEST_PRECEDENCE - 1)
public class DistributedLockAspect {

    /**
     * 轮询获锁的等待间隔，避免连续重试冲击 Redis
     *
     * @since 1.0.0 - 2026-01-24
     */
    private static final Duration SPIN_INTERVAL = Duration.ofMillis(50);

    private final RedisClient redisClient;

    /**
     * 获取固定租约锁后执行目标方法，正常返回或抛出异常后均尝试释放锁
     *
     * @param joinPoint 切入点
     * @param lock      分布式锁注解
     * @return {@link Object} 方法执行结果
     * @throws Throwable 方法执行异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    @Around("@annotation(lock)")
    public Object around(ProceedingJoinPoint joinPoint, DistributedLock lock) throws Throwable {
        String lockKey = lock.prefix() + SpelExpressionEvaluator.evaluate(lock.key(), MethodExpressionVariables.from(joinPoint));
        String lockValue = UuidUtils.uuid();
        Duration waitTime = Duration.of(lock.waitTime(), lock.timeUnit().toChronoUnit());
        Duration leaseTime = Duration.of(lock.leaseTime(), lock.timeUnit().toChronoUnit());

        boolean acquired = tryLock(lockKey, lockValue, waitTime, leaseTime);
        if (!acquired) {
            throw BizException.i18n(lock.message());
        }

        try {
            return joinPoint.proceed();
        } finally {
            unlock(lockKey, lockValue);
        }
    }

    /**
     * 至少尝试一次条件写入，失败后间隔重试，等待超时或线程中断时返回失败
     * 中断时恢复线程中断标记，租约只控制已获得锁的有效期
     *
     * @param key       锁键
     * @param value     锁值（用于安全释放）
     * @param waitTime  等待时间
     * @param leaseTime 租约时间
     * @return {@code boolean} 获取成功返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    private boolean tryLock(String key, String value, Duration waitTime, Duration leaseTime) {
        long waitMillis = waitTime.toMillis();
        long deadline = System.currentTimeMillis() + waitMillis;

        // 1. 在等待窗口内轮询尝试加锁，等待时间为零时也尝试一次
        do {
            Boolean success = redisClient.setIfAbsent(key, value, leaseTime);
            if (BooleanUtils.isTrue(success)) {
                log.debug("[分布式锁] 获锁成功, key={}", key);
                return true;
            }

            // 2. 本次未获锁则短暂休眠，避免高频请求增加 Redis 压力
            try {
                Thread.sleep(SPIN_INTERVAL);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        } while (System.currentTimeMillis() < deadline);

        // 3. 等待超时仍未获锁，返回失败
        log.warn("[分布式锁] 获取锁失败: key={}, waitMs={}", key, waitMillis);
        return false;
    }

    /**
     * 原子核对持有者标识并删除锁，不删除已经由其他请求重新获取的锁
     *
     * @param key   锁键
     * @param value 锁值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    private void unlock(String key, String value) {
        if (redisClient.deleteIfValueEquals(key, value)) {
            log.debug("[分布式锁] 释放成功, key={}", key);
        } else {
            log.warn("[分布式锁] 释放锁失败，锁可能已过期或由其他线程持有: key={}", key);
        }
    }
}
