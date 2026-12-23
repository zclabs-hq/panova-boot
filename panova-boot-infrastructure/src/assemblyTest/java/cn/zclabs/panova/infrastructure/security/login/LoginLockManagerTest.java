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

package cn.zclabs.panova.infrastructure.security.login;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.util.HashUtils;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.security.login.LoginLockManager.FailureStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 登录失败计数、锁定、IP 失败计数与管理员解锁测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-15
 */
@ExtendWith(MockitoExtension.class)
class LoginLockManagerTest {

    /**
     * 测试使用的登录身份
     */
    private static final String SUBJECT = "ACCOUNT:admin";

    /**
     * 登录身份摘要，用于断言 Redis 键名
     */
    private static final String DIGEST = HashUtils.sha256Hex(SUBJECT);

    /**
     * 测试使用的客户端 IP
     */
    private static final String CLIENT_IP = "203.0.113.7";

    /**
     * 客户端 IP 摘要，用于断言 Redis 键名
     */
    private static final String IP_DIGEST = HashUtils.sha256Hex(CLIENT_IP);

    @Mock
    private RedisClient redisClient;

    /**
     * 被测对象
     */
    private LoginLockManager manager;

    @BeforeEach
    void setUp() {
        manager = new LoginLockManager(redisClient);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void recordFailurePassesHashedKeysAndConfiguredLimits() {
        when(redisClient.executeScript(ArgumentMatchers.<RedisScript<List>>any(), anyList(), eq("86400"), eq("5"), eq("900"), eq("86400")))
            .thenReturn(List.of(4L, 900L));

        assertEquals(new FailureStatus(4, 900L), record());

        ArgumentCaptor<List<String>> keys = ArgumentCaptor.forClass(List.class);
        verify(redisClient).executeScript(ArgumentMatchers.<RedisScript<List>>any(), keys.capture(), eq("86400"), eq("5"), eq("900"), eq("86400"));
        assertEquals(List.of("panova:auth:login-fail:" + DIGEST, "panova:auth:login-lock:" + DIGEST), keys.getValue());
        assertFalse(keys.getValue().stream().anyMatch(key -> key.contains("admin")));
    }

    @Test
    @SuppressWarnings("rawtypes")
    void recordFailureReportsLockWhenNoAttemptsRemain() {
        when(redisClient.executeScript(ArgumentMatchers.<RedisScript<List>>any(), anyList(), eq("86400"), eq("5"), eq("900"), eq("86400")))
            .thenReturn(List.of(0L, 1800L));

        FailureStatus status = record();

        assertTrue(status.locked());
        assertEquals(1800L, status.lockSeconds());
    }

    @Test
    @SuppressWarnings("rawtypes")
    void recordFailureRejectsMalformedScriptResult() {
        when(redisClient.executeScript(ArgumentMatchers.<RedisScript<List>>any(), anyList(), eq("86400"), eq("5"), eq("900"), eq("86400")))
            .thenReturn(List.of(0L));

        assertThrows(IllegalStateException.class, this::record);
    }

    @Test
    void lockRemainingSecondsIgnoresMissingKey() {
        when(redisClient.getExpireSeconds("panova:auth:login-lock:" + DIGEST)).thenReturn(-2L);

        assertEquals(0L, manager.getLockRemainingSeconds(SUBJECT));
    }

    @Test
    void lockRemainingSecondsReturnsTtl() {
        when(redisClient.getExpireSeconds("panova:auth:login-lock:" + DIGEST)).thenReturn(321L);

        assertEquals(321L, manager.getLockRemainingSeconds(SUBJECT));
    }

    @Test
    void clearFailuresDeletesOnlyFailureCounter() {
        manager.clearFailures(SUBJECT);

        verify(redisClient).delete("panova:auth:login-fail:" + DIGEST);
    }

    @Test
    void recordIpFailureCountsHashedIpWithinWindow() {
        manager.recordIpFailure(CLIENT_IP, Duration.ofMinutes(15));

        verify(redisClient).incrementInWindow("panova:auth:login-fail-ip:" + IP_DIGEST, 1L, Duration.ofMinutes(15));
    }

    @Test
    void missingIpSharesOneCountingKey() {
        manager.recordIpFailure(null, Duration.ofMinutes(15));

        verify(redisClient).incrementInWindow("panova:auth:login-fail-ip:" + HashUtils.sha256Hex(Chars.UNKNOWN), 1L,
            Duration.ofMinutes(15));
    }

    @Test
    void failureCountReadsHashedCounter() {
        when(redisClient.getLong("panova:auth:login-fail:" + DIGEST)).thenReturn(4L);

        assertEquals(4L, manager.getFailureCount(SUBJECT));
    }

    @Test
    void missingFailureCountIsZero() {
        assertEquals(0L, manager.getFailureCount(SUBJECT));
    }

    @Test
    void ipFailureCountReadsHashedCounter() {
        when(redisClient.getLong("panova:auth:login-fail-ip:" + IP_DIGEST)).thenReturn(9L);

        assertEquals(9L, manager.getIpFailureCount(CLIENT_IP));
    }

    @Test
    void missingIpFailureCountIsZero() {
        assertEquals(0L, manager.getIpFailureCount(CLIENT_IP));
    }

    @Test
    void unlockDeletesLockAndFailureCounter() {
        manager.unlock(SUBJECT);

        verify(redisClient).delete(List.of("panova:auth:login-lock:" + DIGEST, "panova:auth:login-fail:" + DIGEST));
    }

    private FailureStatus record() {
        return manager.recordFailure(SUBJECT, Duration.ofDays(1), 5, Duration.ofMinutes(15), Duration.ofDays(1));
    }
}
