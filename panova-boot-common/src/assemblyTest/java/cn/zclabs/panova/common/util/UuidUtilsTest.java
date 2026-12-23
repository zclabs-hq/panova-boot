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

package cn.zclabs.panova.common.util;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * UuidUtils：UUIDv7 版本位、单 JVM 单调性与毫秒时间戳反解
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
class UuidUtilsTest {

    @Test
    void v7HasVersion7AndRfcVariant() {
        UUID uuid = UuidUtils.generateV7();
        assertEquals(7, uuid.version());
        assertEquals(2, uuid.variant());
    }

    @Test
    void v7MostSignificantBitsAreStrictlyIncreasing() {
        UUID previous = UuidUtils.generateV7();
        for (int i = 0; i < 9999; i++) {
            UUID current = UuidUtils.generateV7();
            assertTrue(Long.compareUnsigned(
                    current.getMostSignificantBits(), previous.getMostSignificantBits()) > 0);
            previous = current;
        }
    }

    @Test
    void v7TimestampFallsWithinGenerationWindow() throws InterruptedException {
        // 前一用例连续生成可能让 lastMillis 领先墙钟，先等待墙钟追上
        Thread.sleep(20);
        long before = System.currentTimeMillis();
        UUID uuid = UuidUtils.generateV7();
        long after = System.currentTimeMillis();
        long timestamp = UuidUtils.getV7TimestampMillis(uuid);
        assertTrue(timestamp >= before && timestamp <= after + 1);
    }

    @Test
    void v7TimestampRejectsNonV7() {
        assertThrows(IllegalArgumentException.class, () -> UuidUtils.getV7TimestampMillis(UUID.randomUUID()));
    }
}
