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

import cn.zclabs.panova.infrastructure.cache.RedisClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 刷新令牌记录只接受签发时写入的 {@code userId:tenantId:deviceType} 三段格式
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-22
 */
@ExtendWith(MockitoExtension.class)
class RefreshTokenManagerTest {

    /**
     * 测试令牌
     */
    private static final String TOKEN = "0123456789abcdef0123456789abcdef";

    /**
     * 令牌对应的 Redis 键
     */
    private static final String KEY = "panova:auth:refresh-token:" + TOKEN;

    @Mock
    private RedisClient redisClient;

    /**
     * 被测对象
     */
    private RefreshTokenManager manager;

    @BeforeEach
    void setUp() {
        manager = new RefreshTokenManager(redisClient);
    }

    @Test
    void tenantRecordParsesAllThreeParts() {
        when(redisClient.get(KEY)).thenReturn("7:8:WEB");

        RefreshTokenManager.RefreshRecord record = manager.validate(TOKEN).orElseThrow();

        assertEquals(new RefreshTokenManager.RefreshRecord(7L, 8L, "WEB"), record);
        verify(redisClient, never()).delete(KEY);
    }

    @Test
    void platformRecordKeepsEmptyTenant() {
        when(redisClient.get(KEY)).thenReturn("7::MOBILE_APP");

        RefreshTokenManager.RefreshRecord record = manager.validate(TOKEN).orElseThrow();

        assertTrue(record.isPlatform());
        assertEquals("MOBILE_APP", record.deviceType());
    }

    @ParameterizedTest
    @ValueSource(strings = {"7", "7:8", "7:8:", "7:8:WEB:extra", "x:8:WEB"})
    void malformedRecordIsDeletedAndRejected(String value) {
        when(redisClient.get(KEY)).thenReturn(value);

        assertEquals(Optional.empty(), manager.validate(TOKEN));
        verify(redisClient).delete(KEY);
    }
}
