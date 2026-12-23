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

package cn.zclabs.panova.infrastructure.ratelimit;

import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.cache.WindowLimit;
import cn.zclabs.panova.infrastructure.expression.MethodExpressionVariables;
import cn.zclabs.panova.infrastructure.expression.SpelExpressionEvaluator;
import cn.zclabs.panova.infrastructure.security.token.TokenHasher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 原子检查并递增多个限流计数，窗口从首次写入开始且不续期
 * 在默认顺序的事务切面之前执行，目标方法抛出异常后仍保留已增加的计数
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-24
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
@Order(Ordered.LOWEST_PRECEDENCE - 1)
public class RateLimitAspect {

    /**
     * 限流计数键的统一前缀
     */
    private static final String RATE_LIMIT_KEY_PREFIX = "panova:rate-limit:";

    private final RedisClient redisClient;

    /**
     * 构建限流键并合并重复键，业务值只参与摘要，不写入本切面的日志或 Redis 键名
     *
     * @param joinPoint 切入点
     * @param rateLimit 限流注解
     * @param window    各键共用的计数窗口
     * @return {@link List} Redis 限流键及各自上限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    private List<WindowLimit> buildLimits(ProceedingJoinPoint joinPoint, RateLimit rateLimit, Duration window) {
        Map<String, Integer> limitsByKey = new LinkedHashMap<>();
        // 1. 主键未配置时按方法限流，已配置时从当前调用参数计算业务键
        if (rateLimit.key().isEmpty()) {
            MethodSignature signature = (MethodSignature) joinPoint.getSignature();
            addLimit(limitsByKey, "%s:%s".formatted(signature.getDeclaringTypeName(), signature.getName()), rateLimit.max());
        } else {
            addLimit(limitsByKey, SpelExpressionEvaluator.evaluate(rateLimit.key(), MethodExpressionVariables.from(joinPoint)), rateLimit.max());
        }

        // 2. 第二个键可使用独立上限，未指定时沿用主键上限
        if (StringUtils.isNotBlank(rateLimit.secondaryKey())) {
            int secondaryMax = rateLimit.secondaryMax() > 0 ? rateLimit.secondaryMax() : rateLimit.max();
            addLimit(limitsByKey, SpelExpressionEvaluator.evaluate(rateLimit.secondaryKey(), MethodExpressionVariables.from(joinPoint)), secondaryMax);
        }

        // 3. 保持主键和第二个键的顺序，计数时按此顺序检查
        return limitsByKey.entrySet().stream()
            .map(entry -> new WindowLimit(entry.getKey(), entry.getValue(), window))
            .toList();
    }

    /**
     * 摘要限流表达式并合并重复键，重复键采用更小的上限
     *
     * @param limitsByKey 已整理的限流键
     * @param expression  限流表达式结果
     * @param max         当前键的窗口上限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    private static void addLimit(Map<String, Integer> limitsByKey, String expression, int max) {
        String redisKey = "%s%s".formatted(RATE_LIMIT_KEY_PREFIX, TokenHasher.sha256Hex(expression));
        limitsByKey.merge(redisKey, max, Math::min);
    }

    /**
     * 校验限流配置并在目标方法执行前统一计数，任一键超限时拒绝本次调用
     *
     * @param joinPoint 切入点
     * @param rateLimit 限流注解
     * @return {@link Object} 目标方法返回值
     * @throws Throwable 方法执行异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    @Around("@annotation(rateLimit)")
    public Object around(ProceedingJoinPoint joinPoint, RateLimit rateLimit) throws Throwable {
        // 1. 校验限流配置，并把注解声明的时间单位统一换算成 Redis 过期秒数
        if (rateLimit.max() < 1) {
            throw new IllegalStateException("限流上限必须大于 0");
        }
        long windowSeconds = rateLimit.timeUnit().toSeconds(rateLimit.window());
        if (windowSeconds < 1) {
            throw new IllegalStateException("限流窗口必须至少为 1 秒");
        }

        // 2. 按键的顺序组装限额，各键共用同一个窗口
        List<WindowLimit> limits = buildLimits(joinPoint, rateLimit, Duration.ofSeconds(windowSeconds));

        // 3. 先检查所有键，全部有余量时才统一计数
        WindowLimit.Result counted = redisClient.incrementWithinLimits(limits);

        // 4. 任一键达到上限便拦截，本次请求不会增加其他键的计数
        if (counted.blocked()) {
            ResultCode resultCode = rateLimit.resultCode();
            if (resultCode != ResultCode.RATE_LIMIT_EXCEEDED) {
                log.warn("请求被限流 keyCount={} limits={} windowSeconds={}",
                    limits.size(), limits.stream().map(WindowLimit::limit).toList(), windowSeconds);
            }
            throw BizException.i18n(resultCode, rateLimit.message());
        }

        // 5. 所有键均有余量时才执行目标方法
        return joinPoint.proceed();
    }
}
