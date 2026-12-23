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

import cn.zclabs.panova.common.context.DataScopeContext;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContextHolder;
import org.junit.jupiter.api.BeforeEach;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.modules.system.application.assembler.SysRoleMenuAssembler;
import cn.zclabs.panova.modules.system.application.guard.RoleAssignGuard;
import cn.zclabs.panova.modules.system.application.dto.role.menu.SysRoleMenuCreateDTO;
import cn.zclabs.panova.modules.system.controller.vo.menu.SysMenuVO;
import cn.zclabs.panova.modules.system.domain.entity.SysRole;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleMenu;
import cn.zclabs.panova.modules.system.domain.repository.SysMenuRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleMenuRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantMenuRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 菜单授权不变时，不重复写库、清缓存或发事件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@ExtendWith(MockitoExtension.class)
class SysRoleMenuServiceTest {
    @Mock(answer = Answers.RETURNS_MOCKS)
    private OperationLogRecorder operationLogRecorder;

    @Mock
    private SysRoleMenuRepository sysRoleMenuRepository;

    @Mock
    private SysMenuRepository sysMenuRepository;

    @Mock
    private SysRoleService sysRoleService;

    @Mock
    private RoleAssignGuard roleAssignGuard;

    @Mock
    private SysTenantMenuRepository sysTenantMenuRepository;

    @Mock
    private UserContextCache userContextCache;

    @Mock
    private SysRoleMenuAssembler sysRoleMenuAssembler;

    @InjectMocks
    private SysRoleMenuService sysRoleMenuService;

    @BeforeEach
    void setUp() {
        DataScopeContextHolder.set(DataScopeContext.unscoped());
    }

    @AfterEach
    void tearDown() {
        DataScopeContextHolder.clear();
        UserContextHolder.clear();
    }

    @Test
    void secondIdenticalAssignDoesNotRemoveSaveEvictOrPublish() {
        WorkspaceTestSupport.enter(null);
        Long roleId = 3L;
        Long menuId = 8L;
        SysMenuVO page = SysMenuVO.builder()
            .id(menuId)
            .type(1)
            .permission("demo:order:page")
            .domains(List.of(1))
            .build();
        when(sysMenuRepository.findAll()).thenReturn(List.of(page));
        SysRole role = new SysRole();
        role.setId(roleId);
        role.setVersion(5);
        when(sysRoleService.requireCurrentContextRole(roleId)).thenReturn(role);

        when(sysRoleMenuRepository.findByRoleId(roleId))
            .thenReturn(List.of(SysRoleMenu.of(roleId, menuId)));

        SysRoleMenuCreateDTO dto = new SysRoleMenuCreateDTO();
        dto.setRoleId(roleId);
        dto.setVersion(5);
        dto.setMenuIds(List.of(menuId));
        Integer nextVersion = sysRoleMenuService.assign(dto);

        assertEquals(5, nextVersion);
        verify(sysRoleService, never()).incrementVersion(anyLong(), any(), anyInt());
        verify(sysRoleMenuRepository, never()).removeByRoleIdAndMenuIds(anyLong(), anyCollection());
        verify(sysRoleMenuRepository, never()).saveAll(any());
        verify(userContextCache, never()).evict(anyCollection(), any());
        verify(sysRoleService, never()).listAllocatedUserIdsByRoleId(anyLong());
    }

    @Test
    void assignKeepsExistingMenusOutsideOperatorScope() {
        WorkspaceTestSupport.enter(null);
        Long roleId = 3L;
        SysMenuVO visible = SysMenuVO.builder().id(8L).type(1).permission("demo:order:page").domains(List.of(1)).build();
        SysMenuVO hidden = SysMenuVO.builder().id(20L).type(1).permission("demo:job:page").domains(List.of(1)).build();
        when(sysMenuRepository.findAll()).thenReturn(List.of(visible, hidden));
        SysRole role = new SysRole();
        role.setId(roleId);
        role.setVersion(2);
        when(sysRoleService.requireCurrentContextRole(roleId)).thenReturn(role);
        when(sysRoleService.incrementVersion(roleId, null, 2)).thenReturn(true);
        when(sysRoleMenuRepository.findByRoleId(roleId))
            .thenReturn(List.of(SysRoleMenu.of(roleId, 8L), SysRoleMenu.of(roleId, 20L)));
        doAnswer(invocation -> {
            assertEquals(Set.of(), invocation.getArgument(1));
            return Optional.of(Set.of(8L));
        }).when(roleAssignGuard).assertRoleAdjustable(eq(roleId), anyCollection());

        SysRoleMenuCreateDTO dto = new SysRoleMenuCreateDTO();
        dto.setRoleId(roleId);
        dto.setVersion(2);
        dto.setMenuIds(List.of());

        assertEquals(3, sysRoleMenuService.assign(dto));

        verify(sysRoleService).requireCurrentContextRole(roleId);
        verify(sysRoleService).incrementVersion(roleId, null, 2);
        verify(roleAssignGuard).assertRoleAdjustable(eq(roleId), anyCollection());

        // 操作者的可授权范围只有菜单 8，提交空列表时仍保留已有的菜单 20
        verify(sysRoleMenuRepository).removeByRoleIdAndMenuIds(roleId, Set.of(8L));
        verify(sysRoleMenuRepository, never()).saveAll(any());
    }

    @Test
    void assignRejectsUnknownMenu() {
        WorkspaceTestSupport.enter(null);
        Long roleId = 3L;
        Long menuId = 8L;
        SysMenuVO page = SysMenuVO.builder()
            .id(menuId)
            .type(1)
            .permission("demo:order:page")
            .domains(List.of(1))
            .build();
        when(sysMenuRepository.findAll()).thenReturn(List.of(page));
        SysRole role = new SysRole();
        role.setId(roleId);
        role.setVersion(0);
        when(sysRoleService.requireCurrentContextRole(roleId)).thenReturn(role);

        SysRoleMenuCreateDTO dto = new SysRoleMenuCreateDTO();
        dto.setRoleId(roleId);
        dto.setVersion(0);
        dto.setMenuIds(List.of(999L));

        assertThrows(BizException.class, () -> sysRoleMenuService.assign(dto));
        verify(sysRoleMenuRepository, never()).saveAll(any());
    }

    @Test
    void tenantMenuRevocationUsesOneDeleteAndKeepsAffectedUsers() {
        Long tenantId = 9L;
        Set<Long> revokedMenuIds = Set.of(11L, 12L);
        when(sysRoleMenuRepository.findRoleIdsByMenuIds(revokedMenuIds)).thenReturn(List.of(3L, 4L, 3L, 5L));
        when(sysRoleService.listIdsOwnedByTenant(List.of(3L, 4L, 3L, 5L), tenantId)).thenReturn(Set.of(3L, 4L));
        when(sysRoleService.listAllocatedUserIdsByRoleIds(Set.of(3L, 4L))).thenReturn(Set.of(21L, 22L));

        SysRoleMenuService.RoleBindingSyncResult result =
            sysRoleMenuService.revokeTenantBindingsForMenus(tenantId, revokedMenuIds);

        assertEquals(Set.of(3L, 4L), result.changedRoleIds());
        assertEquals(Set.of(21L, 22L), result.impactedUserIds());
        verify(sysRoleMenuRepository).removeByRoleIdsAndMenuIds(Set.of(3L, 4L), revokedMenuIds);
        verify(sysRoleMenuRepository, never()).removeByRoleIdAndMenuIds(anyLong(), anyCollection());
    }

}
