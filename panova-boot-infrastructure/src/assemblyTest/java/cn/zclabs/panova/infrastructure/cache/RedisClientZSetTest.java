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
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 校验 {@link RedisClient#zsetAddObjectAndTrim} 的超时空值校验与整数/浮点分值格式化边界
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
class RedisClientZSetTest {

    @Test
    void rejectsNullOrNonPositiveTimeoutBeforeCallingRedis() {
        StringRedisTemplate template = mock(StringRedisTemplate.class);
        RedisClient client = new RedisClient(template);

        assertThrows(IllegalArgumentException.class,
            () -> client.zsetAddObjectAndTrim("zset:key", Map.of("k", "v"), 1.0, 0.0, null));
        assertThrows(IllegalArgumentException.class,
            () -> client.zsetAddObjectAndTrim("zset:key", Map.of("k", "v"), 1.0, 0.0, Duration.ZERO));
        assertThrows(IllegalArgumentException.class,
            () -> client.zsetAddObjectAndTrim("zset:key", Map.of("k", "v"), 1.0, 0.0, Duration.ofMillis(-1)));
        verifyNoInteractions(template);
    }

    @Test
    @SuppressWarnings("unchecked")
    void readsOnlyOneMemberForLatestAndKeepsOlderValidDataIfTheNewestIsDamaged() {
        StringRedisTemplate template = mock(StringRedisTemplate.class);
        ZSetOperations<String, String> sorted = mock(ZSetOperations.class);
        when(template.opsForZSet()).thenReturn(sorted);
        RedisClient client = new RedisClient(template);

        when(sorted.reverseRangeByScore("trend", 10D, 20D, 0L, 1L)).thenReturn(Set.of("20"));
        assertEquals(20, client.zsetLatestObjectByScore("trend", 10D, 20D, Integer.class).orElseThrow());
        verify(sorted).reverseRangeByScore("trend", 10D, 20D, 0L, 1L);
        verifyNoMoreInteractions(sorted);

        when(sorted.reverseRangeByScore("damaged", 10D, 20D, 0L, 1L)).thenReturn(Set.of("broken"));
        when(sorted.rangeByScore("damaged", 10D, 20D)).thenReturn(Set.of("18", "broken"));
        assertEquals(18, client.zsetLatestObjectByScore("damaged", 10D, 20D, Integer.class).orElseThrow());
    }

    @Test
    void formatsExactIntegersWithoutScientificNotationAndGuardsLongMaxRoundingEdge() {
        StringRedisTemplate template = mock(StringRedisTemplate.class);
        RedisClient client = new RedisClient(template);

        client.zsetAddObjectAndTrim("zset:key", Map.of("id", 1),
            1733560000000.0, Long.MIN_VALUE, Duration.ofSeconds(10));
        client.zsetAddObjectAndTrim("zset:key", Map.of("id", 2),
            (double) Long.MAX_VALUE, 1.5, Duration.ofSeconds(10));

        ArgumentCaptor<String> scoreCaptor = ArgumentCaptor.captor();
        ArgumentCaptor<String> maxTrimCaptor = ArgumentCaptor.captor();
        verify(template).execute(
            ArgumentMatchers.<RedisScript<Long>>notNull(),
            eq(List.of("zset:key")),
            scoreCaptor.capture(),
            eq("{\"id\":1}"),
            maxTrimCaptor.capture(),
            eq("10000"));
        verify(template).execute(
            ArgumentMatchers.<RedisScript<Long>>notNull(),
            eq(List.of("zset:key")),
            scoreCaptor.capture(),
            eq("{\"id\":2}"),
            maxTrimCaptor.capture(),
            eq("10000"));

        assertEquals("1733560000000", scoreCaptor.getAllValues().getFirst());
        assertEquals(Long.toString(Long.MIN_VALUE), maxTrimCaptor.getAllValues().getFirst());
        // (double) Long.MAX_VALUE 舍入到 2^63，不能被截断为 Long.MAX_VALUE
        assertEquals(Double.toString((double) Long.MAX_VALUE), scoreCaptor.getAllValues().get(1));
        assertEquals("1.5", maxTrimCaptor.getAllValues().get(1));
    }
}
