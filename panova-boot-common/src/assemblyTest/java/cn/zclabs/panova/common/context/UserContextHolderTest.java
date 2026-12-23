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

package cn.zclabs.panova.common.context;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.time.TimeZones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证未绑定用户时使用平台会话、已绑定用户缺少会话时拒绝读取工作区，以及嵌套执行或抛出异常后恢复原会话
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
class UserContextHolderTest {

    @AfterEach
    void clear() {
        UserContextHolder.clear();
    }

    @Test
    void unboundExecutionUsesSystemUserInPlatformSession() {
        assertNull(UserContextHolder.peekSession());
        assertTrue(UserContextHolder.session().isPlatform());
        assertNull(UserContextHolder.tenantId());
        assertEquals(WorkspaceType.PLATFORM, UserContextHolder.workspaceType());
    }

    @Test
    void boundUserWithoutSessionHasNoWorkspace() {
        UserContextHolder.set(user(5L));

        assertNull(UserContextHolder.peekSession());
        IllegalStateException ex = assertThrows(IllegalStateException.class, UserContextHolder::tenantId);
        assertTrue(ex.getMessage().contains("没有登录会话"));
    }

    @Test
    void tenantIdAndWorkspaceTypeComeFromBoundSession() {
        UserContextHolder.set(user(5L).withSession(UserContext.Session.tenant(7L, 70L, 1L, 2L, 3L)));

        assertEquals(7L, UserContextHolder.tenantId());
        assertEquals(WorkspaceType.TENANT, UserContextHolder.workspaceType());
    }

    @Test
    void absentEntryRemainsAbsentAfterCall() {
        Long tenantId = UserContextHolder.callInWorkspace(7L, UserContextHolder::tenantId);

        assertEquals(7L, tenantId);
        assertNull(UserContextHolder.peek());
        assertTrue(UserContextHolder.session().isPlatform());
    }

    @Test
    void callInPlatformKeepsUserAndDropsOrgAndDept() {
        UserContext outer = user(5L).withSession(UserContext.Session.tenant(7L, 70L, 1L, 2L, 3L));
        UserContextHolder.set(outer);

        UserContextHolder.runInPlatform(() -> {
            assertEquals(5L, UserContextHolder.userId());
            assertTrue(UserContextHolder.session().isPlatform());
            assertNull(UserContextHolder.session().currentOrgId());
            assertNull(UserContextHolder.session().currentDeptId());
        });

        assertSame(outer, UserContextHolder.peek());
    }

    @Test
    void nestedCallRestoresOuterSession() {
        WorkspaceTestSupport.enter(8L);
        UserContext.Session outer = UserContextHolder.peekSession();

        UserContextHolder.runInWorkspace(9L, () -> assertEquals(9L, UserContextHolder.tenantId()));

        assertSame(outer, UserContextHolder.peekSession());
    }

    @Test
    void exceptionRestoresOuterSession() {
        WorkspaceTestSupport.enter(10L);
        UserContext.Session outer = UserContextHolder.peekSession();

        assertThrows(IllegalStateException.class, () ->
            UserContextHolder.runInPlatform(() -> {
                throw new IllegalStateException("test");
            }));

        assertSame(outer, UserContextHolder.peekSession());
    }

    @Test
    void sessionRejectsAllAndScopesUseTheGivenSeparator() {
        assertThrows(IllegalArgumentException.class, () -> UserContext.Session.builder().contextType(WorkspaceType.ALL).build());
        assertTrue(new UserContext.Session(null, null, null, null, null, null, null).isPlatform());
        assertTrue(UserContext.Session.workspace(null).isPlatform());
        assertEquals("platform", UserContext.Session.scope(null, Chars.COLON));
        assertEquals("tenant:7", UserContext.Session.scope(7L, Chars.COLON));
        assertEquals("tenant/7", UserContext.Session.scope(7L, Chars.SLASH));
    }

    private static UserContext user(Long userId) {
        return UserContext.builder()
            .userId(userId)
            .account("u")
            .realName("n")
            .timeZone(TimeZones.DEFAULT_ID)
            .build();
    }
}
