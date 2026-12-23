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
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 列表缓存读取：命中时不调用加载函数，未命中时写入并返回不可修改的列表
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-25
 */
class RedisClientListLoadTest {

    /** 测试用过期时间 */
    private static final Duration TIMEOUT = Duration.ofMinutes(10);

    @Test
    void cachedListIncludingEmptyListSkipsTheLoader() {
        StringRedisTemplate template = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = valueOperations(template);
        when(values.get("k")).thenReturn("[1,2]");
        when(values.get("empty")).thenReturn("[]");
        RedisClient client = new RedisClient(template);

        assertEquals(List.of(1L, 2L), client.getListOrLoad("k", Long.class, TIMEOUT, () -> {
            throw new AssertionError("命中缓存时不应加载");
        }));
        assertEquals(List.of(), client.getListOrLoad("empty", Long.class, TIMEOUT, () -> {
            throw new AssertionError("空列表也算命中");
        }));
        verify(values, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void missingKeyLoadsWritesAndReturnsAnImmutableCopy() {
        StringRedisTemplate template = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = valueOperations(template);
        RedisClient client = new RedisClient(template);

        List<Long> loaded = client.getListOrLoad("k", Long.class, TIMEOUT, () -> new ArrayList<>(List.of(3L)));

        assertEquals(List.of(3L), loaded);
        assertThrows(UnsupportedOperationException.class, () -> loaded.add(4L));
        verify(values).set("k", "[3]", TIMEOUT);
    }

    @SuppressWarnings("unchecked")
    private static ValueOperations<String, String> valueOperations(StringRedisTemplate template) {
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(template.opsForValue()).thenReturn(values);
        return values;
    }
}
