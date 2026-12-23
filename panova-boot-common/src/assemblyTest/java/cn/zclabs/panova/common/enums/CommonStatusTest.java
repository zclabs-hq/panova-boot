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

package cn.zclabs.panova.common.enums;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 通用启停状态的数值与合法性契约
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
class EnableStatusTest {

    @Test
    void exposesStableValues() {
        assertEquals(0, CommonStatus.DISABLED.getCode());
        assertEquals(1, CommonStatus.ENABLED.getCode());
    }

    @Test
    void validatesStatusValues() {
        assertTrue(CommonStatus.isValid(0));
        assertTrue(CommonStatus.isValid(1));
        assertFalse(CommonStatus.isValid(null));
        assertFalse(CommonStatus.isValid(2));
        assertTrue(CommonStatus.isInvalid(null));
        assertTrue(CommonStatus.isInvalid(2));
    }
}
