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

package cn.zclabs.panova.modules.system.application.guard;

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.dev33.satoken.stp.StpUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;

/**
 * 受保护账号操作校验
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
class UserGuardTest {

    @AfterEach
    void clearContext() {
        UserContextHolder.clear();
    }

    @Test
    void otherUsersCannotOperateProtectedAdmin() {
        UserGuard guard = spy(new UserGuard());
        doReturn(false).when(guard).isCurrentAdminAccount();

        BizException exception = assertThrows(BizException.class, () -> guard.assertProtectedAdminOperable(user("ADMIN")));
        assertEquals("system.user.builtin.admin-change-forbidden", exception.getMessageKey());
    }

    @Test
    void adminCanOperateProtectedAdmin() {
        UserGuard guard = spy(new UserGuard());
        doReturn(true).when(guard).isCurrentAdminAccount();

        assertDoesNotThrow(() -> guard.assertProtectedAdminOperable(user("admin")));
    }

    @Test
    void ordinaryOrMissingUserIsNotProtected() {
        UserGuard guard = new UserGuard();

        assertDoesNotThrow(() -> guard.assertProtectedAdminOperable(user("alice")));
        assertDoesNotThrow(() -> guard.assertProtectedAdminOperable(null));
    }

    @Test
    void selfAccessAllowsWithoutPermissionCheck() {
        UserGuard guard = new UserGuard();
        bindCaller(7L);
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            assertDoesNotThrow(() -> guard.assertSelfOrPermission(7L, "sys:user:org:list", "组织关系"));
            stp.verify(() -> StpUtil.hasPermission("sys:user:org:list"), never());
        }
    }

    @Test
    void permittedCallerCanReadOtherUser() {
        UserGuard guard = new UserGuard();
        bindCaller(7L);
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.hasPermission("sys:user:org:list")).thenReturn(true);

            assertDoesNotThrow(() -> guard.assertSelfOrPermission(8L, "sys:user:org:list", "组织关系"));
        }
    }

    @Test
    void unauthorizedCallerCannotReadOtherUser() {
        UserGuard guard = new UserGuard();
        bindCaller(7L);
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.hasPermission("sys:user:org:list")).thenReturn(false);

            BizException exception = assertThrows(BizException.class,
                () -> guard.assertSelfOrPermission(8L, "sys:user:org:list", "组织关系"));
            assertEquals(ResultCode.FORBIDDEN, exception.getResultCode());
        }
    }

    private static void bindCaller(Long userId) {
        UserContextHolder.set(new UserContext(userId, "user", "用户", null, null, List.of(), List.of(), List.of(),
            null, null, List.of(), null, null, List.of(), List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null,
            null));
    }

    private static SysUser user(String account) {
        SysUser user = new SysUser();
        user.setAccount(account);
        return user;
    }
}
