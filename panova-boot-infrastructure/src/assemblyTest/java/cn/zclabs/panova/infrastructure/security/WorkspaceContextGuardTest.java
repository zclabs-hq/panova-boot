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

package cn.zclabs.panova.infrastructure.security;

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterableTableDefinition;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 当前工作区断言和表格页面声明不能接收 ALL
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
class WorkspaceContextGuardTest {

    @AfterEach
    void clearContext() {
        UserContextHolder.clear();
    }

    @Test
    void acceptsConcreteWorkspacesAndRejectsAll() {
        WorkspaceTestSupport.enter(null);
        assertDoesNotThrow(() -> WorkspaceContextGuard.assertMatches(WorkspaceType.PLATFORM));
        assertThrows(IllegalArgumentException.class, () -> WorkspaceContextGuard.assertMatches(WorkspaceType.ALL));
        WorkspaceTestSupport.enter(7L);
        assertDoesNotThrow(() -> WorkspaceContextGuard.assertMatches(WorkspaceType.TENANT));
        assertThrows(IllegalArgumentException.class, () -> WorkspaceContextGuard.assertMatches(WorkspaceType.ALL));
        assertThrows(IllegalArgumentException.class, () -> WorkspaceContextGuard.assertMatches(null));
    }

    @Test
    void rejectsAllInFilterableTableMetadata() {
        assertThrows(IllegalArgumentException.class, () ->
            FilterableTableDefinition.builder().workspaceType(WorkspaceType.ALL).build());
    }
}
