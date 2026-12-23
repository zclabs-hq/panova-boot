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
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.modules.system.application.guard.UserGuard;
import cn.zclabs.panova.modules.system.domain.entity.SysUserOrg;
import cn.zclabs.panova.modules.system.domain.repository.SysOrgRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserOrgRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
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
 * 用户组织关系的查询权限与主组织变更
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@ExtendWith(MockitoExtension.class)
class SysUserOrgServiceTest {
    @Mock
    private SysUserOrgRepository sysUserOrgRepository;

    @Mock
    private SysOrgRepository sysOrgRepository;

    /**
     * 使用模拟仓储的用户组织关系服务
     */
    private SysUserOrgService sysUserOrgService;

    @BeforeEach
    void setUp() {
        sysUserOrgService = new SysUserOrgService(sysOrgRepository, sysUserOrgRepository, new UserGuard());
    }

    @AfterEach
    void clearCaller() {
        UserContextHolder.clear();
    }

    @Test
    void updatePrimaryOrgReturnsChange() {
        when(sysUserOrgRepository.findByUserId(42L)).thenReturn(List.of(SysUserOrg.of(42L, 100L, 0)));
        when(sysUserOrgRepository.updatePrimaryOrg(42L, 100L)).thenReturn(true);

        assertTrue(sysUserOrgService.updatePrimaryOrg(42L, 100L));
    }

    @Test
    void existingPrimaryOrgSkipsUpdate() {
        when(sysUserOrgRepository.findByUserId(42L)).thenReturn(List.of(SysUserOrg.of(42L, 100L, 1)));

        assertFalse(sysUserOrgService.updatePrimaryOrg(42L, 100L));
        verify(sysUserOrgRepository, never()).updatePrimaryOrg(42L, 100L);
    }

    /**
     * 当前用户读取自己的组织关系时不检查管理端列表权限
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Test
    void listVisibleByUserIdAllowsCurrentUser() {
        WorkspaceTestSupport.bindUser(caller(7L));
        when(sysUserOrgRepository.findVOByUserId(7L)).thenReturn(List.of());

        assertEquals(List.of(), sysUserOrgService.listVisibleByUserId(7L));

        verify(sysUserOrgRepository).findVOByUserId(7L);
    }

    /**
     * 只有个人中心权限时不能读取其他用户的组织关系
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Test
    void listVisibleByUserIdRejectsOtherUserWithoutAdminPermission() {
        WorkspaceTestSupport.bindUser(caller(7L));
        try (MockedStatic<StpUtil> stp = org.mockito.Mockito.mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.hasPermission(SysUserOrgService.LIST_PERMISSION)).thenReturn(false);

            BizException ex = assertThrows(BizException.class, () -> sysUserOrgService.listVisibleByUserId(8L));

            assertEquals(ResultCode.FORBIDDEN, ex.getResultCode());
            verify(sysUserOrgRepository, never()).findVOByUserId(anyLong());
        }
    }

    /**
     * 持有管理端列表权限时可以读取其他用户的组织关系
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Test
    void listVisibleByUserIdAllowsAdminPermissionForOtherUser() {
        WorkspaceTestSupport.bindUser(caller(7L));
        when(sysUserOrgRepository.findVOByUserId(8L)).thenReturn(List.of());
        try (MockedStatic<StpUtil> stp = org.mockito.Mockito.mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.hasPermission(SysUserOrgService.LIST_PERMISSION)).thenReturn(true);

            assertEquals(List.of(), sysUserOrgService.listVisibleByUserId(8L));
        }

        verify(sysUserOrgRepository).findVOByUserId(8L);
    }

    /**
     * 内部查询不看调用方身份，用户编辑上下文可以读取其他用户的组织关系
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Test
    void listByUserIdDoesNotCheckCaller() {
        WorkspaceTestSupport.bindUser(caller(7L));
        when(sysUserOrgRepository.findVOByUserId(8L)).thenReturn(List.of());
        try (MockedStatic<StpUtil> stp = org.mockito.Mockito.mockStatic(StpUtil.class)) {
            assertEquals(List.of(), sysUserOrgService.listByUserId(8L));

            stp.verify(() -> StpUtil.hasPermission(SysUserOrgService.LIST_PERMISSION), never());
        }
        verify(sysUserOrgRepository).findVOByUserId(8L);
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
