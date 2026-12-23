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

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 窗口计数必须在同一个脚本里自增并设置过期时间，多键限额按顺序传参并映射结果，计数读取在键不存在时返回 null
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-25
 */
class RedisClientCounterTest {

    @Test
    @SuppressWarnings("unchecked")
    void versionPairReadsBothCountersTogetherAndDefaultsMissingValuesToZero() {
        StringRedisTemplate template = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(template.opsForValue()).thenReturn(values);
        when(values.multiGet(List.of("global", "tenant:10")))
            .thenReturn(Arrays.asList(null, "7")).thenReturn(Arrays.asList("3", null));
        RedisClient client = new RedisClient(template);

        assertEquals("0:7", client.getVersionPair("global", "tenant:10"));
        assertEquals("3:0", client.getVersionPair("global", "tenant:10"));
    }

    @Test
    void incrementInWindowSetsExpiryInSameScript() {
        StringRedisTemplate template = mock(StringRedisTemplate.class);
        RedisClient client = new RedisClient(template);
        when(template.execute(ArgumentMatchers.<RedisScript<Long>>notNull(), eq(List.of("count:7")), eq("1"), eq("900000")))
            .thenReturn(1L);

        assertEquals(1L, client.incrementInWindow("count:7", 1L, Duration.ofMinutes(15)));

        ArgumentCaptor<RedisScript<Long>> script = ArgumentCaptor.captor();
        verify(template).execute(script.capture(), eq(List.of("count:7")), eq("1"), eq("900000"));
        String lua = script.getValue().getScriptAsString();
        assertTrue(lua.contains("INCRBY"));
        assertTrue(lua.contains("PEXPIRE"));
    }

    @Test
    @SuppressWarnings("rawtypes")
    void incrementWithinLimitsPassesLimitsThenWindowsAndMapsBlockedKey() {
        StringRedisTemplate template = mock(StringRedisTemplate.class);
        RedisClient client = new RedisClient(template);
        List<WindowLimit> limits = List.of(new WindowLimit("resend:7", 1, Duration.ofSeconds(60)),
            new WindowLimit("daily:7", 10, Duration.ofDays(1)));
        when(template.execute(ArgumentMatchers.<RedisScript<List>>notNull(), eq(List.of("resend:7", "daily:7")),
            eq("1"), eq("10"), eq("60000"), eq("86400000")))
            .thenReturn(List.of(0L, 0L), List.of(2L, 41_200L));

        assertFalse(client.incrementWithinLimits(limits).blocked());
        WindowLimit.Result blocked = client.incrementWithinLimits(limits);

        assertEquals(new WindowLimit.Result(1, 41_200L), blocked);
        ArgumentCaptor<RedisScript<List>> script = ArgumentCaptor.captor();
        verify(template, times(2)).execute(script.capture(), eq(List.of("resend:7", "daily:7")),
            eq("1"), eq("10"), eq("60000"), eq("86400000"));
        String lua = script.getValue().getScriptAsString();
        assertTrue(lua.contains("incr"));
        assertTrue(lua.contains("pexpire"));
    }

    @Test
    void windowLimitAndEmptyLimitsAreRejected() {
        RedisClient client = new RedisClient(mock(StringRedisTemplate.class));

        assertThrows(IllegalArgumentException.class, () -> new WindowLimit("count:7", 1, Duration.ofNanos(1)));
        assertThrows(IllegalArgumentException.class, () -> client.incrementWithinLimits(List.of()));
    }

    @Test
    @SuppressWarnings("unchecked")
    void getLongParsesValueAndReturnsNullWhenMissing() {
        StringRedisTemplate template = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOperations = mock(ValueOperations.class);
        when(template.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("count:7")).thenReturn("12");
        RedisClient client = new RedisClient(template);

        assertEquals(12L, client.getLong("count:7"));
        assertNull(client.getLong("count:8"));
    }
}
