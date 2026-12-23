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

package cn.zclabs.panova.infrastructure.security.token;

import cn.zclabs.panova.common.util.HashUtils;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证码通行令牌的签发、读取后删除和账号绑定测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-15
 */
@ExtendWith(MockitoExtension.class)
class CaptchaPassTokenManagerTest {

    /**
     * 测试账号
     */
    private static final String ACCOUNT = "admin";

    /**
     * 测试令牌
     */
    private static final String TOKEN = "0123456789abcdef0123456789abcdef";

    /**
     * 令牌对应的 Redis 键
     */
    private static final String KEY = "panova:auth:captcha-pass:" + TOKEN;

    @Mock
    private RedisClient redisClient;

    /**
     * 被测对象
     */
    private CaptchaPassTokenManager manager;

    @BeforeEach
    void setUp() {
        manager = new CaptchaPassTokenManager(redisClient);
    }

    @Test
    void issuedTokenStoresAccountDigestWithTtl() {
        String token = manager.issue(ACCOUNT, Duration.ofMinutes(2));

        ArgumentCaptor<String> value = ArgumentCaptor.forClass(String.class);
        verify(redisClient).set(eq("panova:auth:captcha-pass:" + token), value.capture(), eq(Duration.ofMinutes(2)));
        assertEquals(32, token.length());
        assertEquals(HashUtils.sha256Hex(ACCOUNT), value.getValue());
    }

    @Test
    void tokenBoundToSameAccountIsConsumedOnce() {
        when(redisClient.getAndDelete(KEY)).thenReturn(HashUtils.sha256Hex(ACCOUNT), (String) null);

        assertTrue(manager.consume(TOKEN, ACCOUNT));
        assertFalse(manager.consume(TOKEN, ACCOUNT));
    }

    @Test
    void tokenUsedForAnotherAccountIsRejectedAndConsumed() {
        when(redisClient.getAndDelete(KEY)).thenReturn(HashUtils.sha256Hex(ACCOUNT));

        assertFalse(manager.consume(TOKEN, "someone-else"));
        verify(redisClient).getAndDelete(KEY);
    }

    @Test
    void expiredOrUnknownTokenIsRejected() {
        when(redisClient.getAndDelete(KEY)).thenReturn(null);

        assertFalse(manager.consume(TOKEN, ACCOUNT));
    }

    @Test
    void blankTokenIsRejectedWithoutTouchingRedis() {
        assertFalse(manager.consume(null, ACCOUNT));
        assertFalse(manager.consume(" ", ACCOUNT));

        verify(redisClient, never()).getAndDelete(anyString());
    }
}
