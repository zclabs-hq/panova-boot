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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * FlagUtils 的 0/1 转换与合法性判断
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
class FlagUtilsTest {

    @Test
    void convertsBooleanToDatabaseFlag() {
        assertEquals(1, FlagUtils.toValue(true));
        assertEquals(0, FlagUtils.toValue(false));
    }

    @Test
    void normalizesNullAndInvalidValues() {
        assertEquals(1, FlagUtils.normalize(null, true));
        assertEquals(0, FlagUtils.normalize(null, false));
        assertEquals(1, FlagUtils.normalize(1, false));
        assertEquals(0, FlagUtils.normalize(0, true));
        assertEquals(0, FlagUtils.normalize(2, true));
        assertEquals(0, FlagUtils.normalize(-1, true));
    }

    @Test
    void recognizesTrueAndValidFlags() {
        assertTrue(FlagUtils.isTrue(1));
        assertFalse(FlagUtils.isTrue(0));
        assertFalse(FlagUtils.isTrue(null));
        assertFalse(FlagUtils.isTrue(2));
        assertFalse(FlagUtils.isTrue(-1));
        assertTrue(FlagUtils.isValid(0));
        assertTrue(FlagUtils.isValid(1));
        assertTrue(FlagUtils.isInvalid(null));
        assertTrue(FlagUtils.isInvalid(2));
    }
}
