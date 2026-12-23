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
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 续期脚本必须先检查两个字段，不能在缓存已删时把旧内容写回 Redis
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-25
 */
class RedisClientHashRenewTest {

    @Test
    void renewsOnlyWhenBothFieldsRemainAndNeverWritesOldValues() {
        StringRedisTemplate template = mock(StringRedisTemplate.class);
        RedisClient client = new RedisClient(template);
        when(template.execute(ArgumentMatchers.<RedisScript<Long>>notNull(), eq(List.of("user:7")),
            eq("ctx:p"), eq("perm:p"), eq("5000")))
            .thenReturn(1L);

        assertTrue(client.hashExpireIfFieldsExist("user:7", "ctx:p", "perm:p", Duration.ofSeconds(5)));

        ArgumentCaptor<RedisScript<Long>> script = ArgumentCaptor.captor();
        verify(template).execute(script.capture(), eq(List.of("user:7")), eq("ctx:p"), eq("perm:p"), eq("5000"));
        String lua = script.getValue().getScriptAsString();
        assertTrue(lua.contains("HEXISTS"));
        assertTrue(lua.contains("PEXPIRE"));
        assertFalse(lua.contains("HSET"));
    }

    @Test
    void missingFieldAndSubMillisecondTimeoutCannotRenew() {
        StringRedisTemplate template = mock(StringRedisTemplate.class);
        RedisClient client = new RedisClient(template);

        assertFalse(client.hashExpireIfFieldsExist("user:7", "ctx:p", "perm:p", Duration.ofSeconds(5)));
        assertThrows(IllegalArgumentException.class,
            () -> client.hashExpireIfFieldsExist("user:7", "ctx:p", "perm:p", Duration.ofNanos(1)));
        verify(template).execute(ArgumentMatchers.<RedisScript<Long>>notNull(), eq(List.of("user:7")),
            eq("ctx:p"), eq("perm:p"), eq("5000"));
    }

    @Test
    void pairedWriteChecksOldFieldsBeforeReplacingBoth() {
        StringRedisTemplate template = mock(StringRedisTemplate.class);
        RedisClient client = new RedisClient(template);
        when(template.execute(ArgumentMatchers.<RedisScript<Long>>notNull(), eq(List.of("user:7")),
            eq("ctx:p"), eq("perm:p"), eq("1"), eq("old-ctx"), eq("0"), eq(""),
            eq("{\"id\":7}"), eq("[]"), eq("5000"))).thenReturn(1L);

        assertTrue(client.hashPutPairIfUnchanged("user:7",
            new RedisClient.HashFieldUpdate("ctx:p", "old-ctx", java.util.Map.of("id", 7)),
            new RedisClient.HashFieldUpdate("perm:p", null, List.of()), Duration.ofSeconds(5)));

        ArgumentCaptor<RedisScript<Long>> script = ArgumentCaptor.captor();
        verify(template).execute(script.capture(), eq(List.of("user:7")),
            eq("ctx:p"), eq("perm:p"), eq("1"), eq("old-ctx"), eq("0"), eq(""),
            eq("{\"id\":7}"), eq("[]"), eq("5000"));
        String lua = script.getValue().getScriptAsString();
        assertTrue(lua.indexOf("HGET") < lua.indexOf("HSET"));
        assertTrue(lua.contains("ARGV[3] == '0'"));
        assertTrue(lua.contains("ARGV[5] == '0'"));
        assertTrue(lua.contains("PEXPIRE"));
    }

    @Test
    void multiFieldWritePassesTtlFirstAndRejectsEmptyFields() {
        StringRedisTemplate template = mock(StringRedisTemplate.class);
        RedisClient client = new RedisClient(template);

        client.hashPutAllAndExpire("code:7", Map.of("h", "digest"), Duration.ofMinutes(5));

        ArgumentCaptor<RedisScript<Long>> script = ArgumentCaptor.captor();
        verify(template).execute(script.capture(), eq(List.of("code:7")), eq("300000"), eq("h"), eq("digest"));
        assertTrue(script.getValue().getScriptAsString().contains("unpack(ARGV, 2)"));
        assertThrows(IllegalArgumentException.class,
            () -> client.hashPutAllAndExpire("code:7", Map.of(), Duration.ofMinutes(5)));
    }

    @Test
    void pairReadUsesOneMultiGetAndRetainsMissingFieldPosition() {
        StringRedisTemplate template = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        HashOperations<String, Object, Object> hashes = mock(HashOperations.class);
        when(template.opsForHash()).thenReturn(hashes);
        when(hashes.multiGet("user:7", List.of("ctx:p", "perm:p")))
            .thenReturn(Arrays.asList("old-ctx", null));

        assertEquals(Arrays.asList("old-ctx", null),
            new RedisClient(template).hashGetPair("user:7", "ctx:p", "perm:p"));
        verify(hashes).multiGet("user:7", List.of("ctx:p", "perm:p"));
    }
}
