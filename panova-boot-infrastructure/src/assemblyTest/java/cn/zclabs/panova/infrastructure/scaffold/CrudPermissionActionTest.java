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

package cn.zclabs.panova.infrastructure.scaffold;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 通用 CRUD 权限动作与 Controller 方法的契约测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
class CrudPermissionActionTest {

    @Test
    void everyActionMatchesAnAbstractControllerMethod() {
        Set<CrudPermissionAction> matchedActions = Arrays.stream(AbstractController.class.getDeclaredMethods())
            .map(Method::getName)
            .map(CrudPermissionAction::fromControllerMethod)
            .flatMap(java.util.Optional::stream)
            .collect(Collectors.toCollection(() -> EnumSet.noneOf(CrudPermissionAction.class)));

        assertEquals(EnumSet.allOf(CrudPermissionAction.class), matchedActions);
    }
}
