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
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisHashCommands;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.IntStream;

import static org.mockito.AdditionalMatchers.aryEq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 从多个 Hash 删除同一组字段时按批走管道，回调收到普通连接也能执行，不依赖 StringRedisConnection
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-25
 */
class RedisClientHashBatchDeleteTest {

    @Test
    void deletesFieldsFromEveryKeyThroughPlainConnectionInBoundedBatches() {
        StringRedisTemplate template = mock(StringRedisTemplate.class);
        RedisConnection connection = mock(RedisConnection.class);
        RedisHashCommands hashCommands = mock(RedisHashCommands.class);
        when(connection.hashCommands()).thenReturn(hashCommands);
        when(template.executePipelined(any(RedisCallback.class))).thenAnswer(invocation -> {
            RedisCallback<?> callback = invocation.getArgument(0);
            callback.doInRedis(connection);
            return List.of();
        });

        new RedisClient(template).hashDeleteInBatches(keys(501), "ctx:7", "perm:7");

        verify(template, times(2)).executePipelined(any(RedisCallback.class));
        verify(hashCommands, times(501)).hDel(any(byte[].class), any(byte[].class), any(byte[].class));
        verify(hashCommands).hDel(aryEq(utf8("panova:auth:user:0")), aryEq(utf8("ctx:7")), aryEq(utf8("perm:7")));
        verify(hashCommands).hDel(aryEq(utf8("panova:auth:user:500")), aryEq(utf8("ctx:7")), aryEq(utf8("perm:7")));
    }

    private static List<String> keys(int count) {
        return IntStream.range(0, count).mapToObj("panova:auth:user:%d"::formatted).toList();
    }

    private static byte[] utf8(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }
}
