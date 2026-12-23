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
import cn.zclabs.panova.infrastructure.security.token.TokenHasher;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 双键限流与键摘要测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-25
 */
@ExtendWith(MockitoExtension.class)
class RateLimitAspectTest {

    @Mock
    private RedisClient redisClient;

    @Mock
    private ProceedingJoinPoint joinPoint;

    @Mock
    private MethodSignature signature;

    @Test
    void primaryAndSecondaryKeysAreHashedBeforeRedis() throws Throwable {
        RateLimit rateLimit = bindSampleCall();
        when(joinPoint.proceed()).thenReturn("ok");
        when(redisClient.incrementWithinLimits(anyList())).thenReturn(WindowLimit.Result.PASSED);

        Object result = new RateLimitAspect(redisClient).around(joinPoint, rateLimit);

        assertEquals("ok", result);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<WindowLimit>> limits = ArgumentCaptor.forClass(List.class);
        verify(redisClient).incrementWithinLimits(limits.capture());
        assertEquals(List.of(
            new WindowLimit("panova:rate-limit:" + TokenHasher.sha256Hex("account:admin"), 10, Duration.ofMinutes(1)),
            new WindowLimit("panova:rate-limit:" + TokenHasher.sha256Hex("ip:null"), 60, Duration.ofMinutes(1))),
            limits.getValue());
        assertFalse(limits.getValue().stream().anyMatch(limit -> limit.key().contains("admin") || limit.key().contains("ip:")));
    }

    @Test
    void defaultLimitRejectsWithBadRequestWithoutCallingTarget() throws Throwable {
        RateLimit rateLimit = bindSampleCall();
        when(redisClient.incrementWithinLimits(anyList())).thenReturn(new WindowLimit.Result(1, 30_000L));

        RateLimitAspect aspect = new RateLimitAspect(redisClient);

        BizException failure = assertThrows(BizException.class, () -> aspect.around(joinPoint, rateLimit));
        assertEquals(ResultCode.BAD_REQUEST.getCode(), failure.getCode());
        verify(joinPoint, never()).proceed();
    }

    private RateLimit bindSampleCall() throws NoSuchMethodException {
        Method method = RateLimitAspectTest.class.getDeclaredMethod("sample", String.class);
        when(joinPoint.getSignature()).thenReturn(signature);
        when(signature.getMethod()).thenReturn(method);
        when(joinPoint.getArgs()).thenReturn(new Object[]{"admin"});
        return method.getAnnotation(RateLimit.class);
    }

    @RateLimit(key = "'account:' + #account", max = 10, secondaryKey = "'ip:' + #clientIp", secondaryMax = 60)
    @SuppressWarnings("unused")
    private String sample(String account) {
        return account;
    }
}
