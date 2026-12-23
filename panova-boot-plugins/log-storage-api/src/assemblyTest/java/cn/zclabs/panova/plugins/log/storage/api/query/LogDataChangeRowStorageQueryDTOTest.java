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

package cn.zclabs.panova.plugins.log.storage.api.query;

import cn.zclabs.panova.plugins.log.storage.api.dto.LogDataChangeRowStorageQueryDTO;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 单行履历存储查询的条数上限
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-05
 */
class LogDataChangeRowStorageQueryDTOTest {

    @Test
    void limitMustBePositive() {
        IllegalArgumentException zero = assertThrows(IllegalArgumentException.class,
            () -> new LogDataChangeRowStorageQueryDTO(null, null, null, null, 0));
        assertEquals("单行履历条数上限必须大于 0", zero.getMessage());
        assertThrows(IllegalArgumentException.class,
            () -> new LogDataChangeRowStorageQueryDTO(null, null, null, null, -1));
        assertDoesNotThrow(() -> new LogDataChangeRowStorageQueryDTO(null, null, null, null, 1));
    }
}
