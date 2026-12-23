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

package cn.zclabs.panova.modules.system.application.service;

import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.modules.system.application.guard.UserGuard;
import cn.zclabs.panova.modules.system.domain.entity.SysUserPosition;
import cn.zclabs.panova.modules.system.domain.repository.SysDeptPositionRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserPositionRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 用户岗位列表：本人可读，其他用户需要管理端列表权限
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@ExtendWith(MockitoExtension.class)
class SysUserPositionServiceTest {
    @Mock
    private SysUserPositionRepository sysUserPositionRepository;

    @Mock
    private SysDeptPositionRepository sysDeptPositionRepository;

    @Spy
    private UserGuard userGuard = new UserGuard();

    @InjectMocks
    private SysUserPositionService sysUserPositionService;

    @AfterEach
    void clearCaller() {
        UserContextHolder.clear();
    }

    @Test
    void updatePrimaryPositionReturnsChange() {
        when(sysUserPositionRepository.findByUserId(42L)).thenReturn(List.of(SysUserPosition.of(42L, 10L, 20L, 0)));
        when(sysUserPositionRepository.updatePrimaryPosition(42L, 10L, 20L)).thenReturn(true);

        assertTrue(sysUserPositionService.updatePrimaryPosition(42L, 10L, 20L));
    }

    @Test
    void updatePrimaryPositionReturnsFalseWhenNoRowChanged() {
        when(sysUserPositionRepository.findByUserId(42L)).thenReturn(List.of(SysUserPosition.of(42L, 10L, 20L, 0)));
        when(sysUserPositionRepository.updatePrimaryPosition(42L, 10L, 20L)).thenReturn(false);

        assertFalse(sysUserPositionService.updatePrimaryPosition(42L, 10L, 20L));
        verify(sysUserPositionRepository).updatePrimaryPosition(42L, 10L, 20L);
    }

    /**
     * 当前用户读取自己的岗位关系时不检查管理端列表权限
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Test
    void listVisibleByUserIdAllowsCurrentUser() {
        UserContextHolder.set(caller(7L));
        when(sysUserPositionRepository.findVOByUserId(7L)).thenReturn(List.of());

        assertEquals(List.of(), sysUserPositionService.listVisibleByUserId(7L));

        verify(sysUserPositionRepository).findVOByUserId(7L);
    }

    /**
     * 只有个人中心权限时不能读取其他用户的岗位关系
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Test
    void listVisibleByUserIdRejectsOtherUserWithoutAdminPermission() {
        UserContextHolder.set(caller(7L));
        try (MockedStatic<StpUtil> stp = org.mockito.Mockito.mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.hasPermission(SysUserPositionService.LIST_PERMISSION)).thenReturn(false);

            BizException ex = assertThrows(BizException.class, () -> sysUserPositionService.listVisibleByUserId(8L));

            assertEquals(ResultCode.FORBIDDEN, ex.getResultCode());
            verify(sysUserPositionRepository, never()).findVOByUserId(anyLong());
        }
    }

    /**
     * 持有管理端列表权限时可以读取其他用户的岗位关系
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Test
    void listVisibleByUserIdAllowsAdminPermissionForOtherUser() {
        UserContextHolder.set(caller(7L));
        when(sysUserPositionRepository.findVOByUserId(8L)).thenReturn(List.of());
        try (MockedStatic<StpUtil> stp = org.mockito.Mockito.mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.hasPermission(SysUserPositionService.LIST_PERMISSION)).thenReturn(true);

            assertEquals(List.of(), sysUserPositionService.listVisibleByUserId(8L));
        }

        verify(sysUserPositionRepository).findVOByUserId(8L);
    }

    /**
     * 内部查询不看调用方身份，用户编辑上下文可以读取其他用户的岗位关系
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Test
    void listByUserIdDoesNotCheckCaller() {
        UserContextHolder.set(caller(7L));
        when(sysUserPositionRepository.findVOByUserId(8L)).thenReturn(List.of());
        try (MockedStatic<StpUtil> stp = org.mockito.Mockito.mockStatic(StpUtil.class)) {
            assertEquals(List.of(), sysUserPositionService.listByUserId(8L));

            stp.verify(() -> StpUtil.hasPermission(SysUserPositionService.LIST_PERMISSION), never());
        }
        verify(sysUserPositionRepository).findVOByUserId(8L);
    }

    /**
     * 构造只带用户编号的当前登录用户
     *
     * @param userId 当前用户 ID
     * @return {@link UserContext} 测试用户上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private static UserContext caller(long userId) {
        return new UserContext(userId, "user", "user", null, null, List.of(), List.of(), List.of(), null, null,
            List.of(), null, null, List.of(), List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null);
    }
}
