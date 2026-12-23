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

package cn.zclabs.panova.common.security;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 权限 token 解析保留顺序与重复项
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
class PermissionTokensTest {

    @Test
    void trimsAndDropsEmptySegmentsWithoutDeduplicating() {
        assertEquals(List.of("sys:user:add", "sys:user:add", "sys:user:edit"),
            PermissionTokens.parse(" sys:user:add, ,sys:user:add,sys:user:edit "));
        assertEquals(List.of(), PermissionTokens.parse("  "));
    }
}
