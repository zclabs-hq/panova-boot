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
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 通配符删除和指定键删除都按有限批次提交，返回实际删除数量
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-25
 */
class RedisClientPatternDeleteTest {

    @Test
    @SuppressWarnings("unchecked")
    void deletesMatchingKeysInBoundedBatches() {
        StringRedisTemplate template = mock(StringRedisTemplate.class);
        Cursor<String> cursor = mock(Cursor.class);
        AtomicInteger index = new AtomicInteger();
        List<Integer> batchSizes = new ArrayList<>();
        when(template.scan(any(ScanOptions.class))).thenReturn(cursor);
        when(cursor.hasNext()).thenAnswer(ignored -> index.get() < 1001);
        when(cursor.next()).thenAnswer(ignored -> "panova:auth:user:%d".formatted(index.getAndIncrement()));
        when(template.delete(any(Collection.class))).thenAnswer(invocation -> {
            Collection<?> keys = invocation.getArgument(0);
            batchSizes.add(keys.size());
            return (long) keys.size();
        });

        assertEquals(1001L, new RedisClient(template).deleteByPattern("panova:auth:user:*"));
        assertEquals(List.of(500, 500, 1), batchSizes);
    }

    @Test
    @SuppressWarnings("unchecked")
    void deletesGivenKeysInBoundedBatches() {
        StringRedisTemplate template = mock(StringRedisTemplate.class);
        List<Integer> batchSizes = new ArrayList<>();
        when(template.delete(any(Collection.class))).thenAnswer(invocation -> {
            Collection<?> keys = invocation.getArgument(0);
            batchSizes.add(keys.size());
            return (long) keys.size();
        });
        RedisClient client = new RedisClient(template);

        assertEquals(0L, client.deleteInBatches(List.of()));
        assertEquals(List.of(), batchSizes);
        assertEquals(500L, client.deleteInBatches(keys(500)));
        assertEquals(1001L, client.deleteInBatches(keys(1001)));
        assertEquals(List.of(500, 500, 500, 1), batchSizes);
    }

    private static List<String> keys(int count) {
        return IntStream.range(0, count).mapToObj("panova:auth:user:%d"::formatted).toList();
    }
}
