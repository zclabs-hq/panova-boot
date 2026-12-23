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

package cn.zclabs.panova.infrastructure.sensitive;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SensitiveTypeTest {

    @Test
    void shouldMaskTokenForLogs() {
        assertEquals("***", SensitiveType.maskToken(null));
        assertEquals("***", SensitiveType.maskToken("short"));
        assertEquals("abcd****wxyz", SensitiveType.maskToken("abcdefghijklmnopwxyz"));
    }

    @Test
    void shouldKeepFieldMaskingBehavior() {
        assertEquals("138****8000", SensitiveType.PHONE.mask("13800138000"));
        assertEquals("a***@example.com", SensitiveType.EMAIL.mask("admin@example.com"));
    }
}
