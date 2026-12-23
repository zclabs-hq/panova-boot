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

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.modules.system.api.enums.MenuType;
import cn.zclabs.panova.modules.system.api.enums.TenantStatus;
import cn.zclabs.panova.modules.system.application.assembler.SysTenantMenuAssembler;
import cn.zclabs.panova.modules.system.application.dto.tenant.menu.SysTenantMenuActivateDTO;
import cn.zclabs.panova.modules.system.application.dto.tenant.menu.SysTenantMenuOverrideDTO;
import cn.zclabs.panova.modules.system.controller.vo.menu.SysMenuVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.domain.entity.SysTenantMenu;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantMenuRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantPlanRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户菜单开通同步时按已选页面自动展开和收回下属租户域按钮
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@ExtendWith(MockitoExtension.class)
class SysTenantMenuServiceTest {
    @Mock
    private SysTenantMenuRepository sysTenantMenuRepository;
    @Mock
    private SysTenantPlanRepository sysTenantPlanRepository;
    @Mock
    private SysTenantRepository sysTenantRepository;
    @Mock
    private SysMenuService sysMenuService;
    @Mock
    private SysRoleMenuService sysRoleMenuService;
    @Mock
    private SysRoleService sysRoleService;
    @Mock
    private SysTenantPlanService sysTenantPlanService;
    @Mock
    private SysTenantService sysTenantService;
    @Mock(answer = Answers.RETURNS_MOCKS)
    private OperationLogRecorder operationLog;
    @Mock
    private SysTenantMenuAssembler sysTenantMenuAssembler;
    @Mock
    private UserContextCache userContextCache;
    @InjectMocks
    private SysTenantMenuService sysTenantMenuService;

    /**
     * 捕获批量写入的租户菜单开通关系
     */
    @Captor
    private ArgumentCaptor<List<SysTenantMenu>> relationsCaptor;

    /**
     * 捕获授予租户管理员的菜单 ID
     */
    @Captor
    private ArgumentCaptor<Collection<Long>> grantedMenuIdsCaptor;

    @BeforeEach
    void setPlatform() {
        WorkspaceTestSupport.enter(null);
    }

    @AfterEach
    void clearContext() {
        UserContextHolder.clear();
    }

    @Test
    void overrideDisplayEvictsOnlyTheCurrentTenant() {
        WorkspaceTestSupport.enter(10L);
        SysTenantMenu relation = SysTenantMenu.builder().tenantId(10L).menuId(1L).build();
        relation.setId(11L);
        relation.setVersion(0);
        when(sysTenantMenuRepository.findByTenantIdAndMenuId(10L, 1L)).thenReturn(relation);
        when(sysTenantMenuRepository.update(relation)).thenReturn(true);
        when(sysRoleMenuService.listTenantRoleUserIdsByMenus(10L, List.of(1L))).thenReturn(Set.of(7L));
        SysTenantMenuOverrideDTO dto = new SysTenantMenuOverrideDTO();
        dto.setId(11L);
        dto.setVersion(0);
        dto.setMenuId(1L);
        dto.setDisplayName("我的工单");
        dto.setVisible(1);
        sysTenantMenuService.overrideDisplay(dto);

        verify(userContextCache).bumpStructureVersion(10L);
        verify(userContextCache).evict(Set.of(7L), 10L);
        verify(userContextCache, never()).bumpStructureVersion();
        verify(userContextCache, never()).evict(Set.of(7L));
    }

    @Test
    void syncActivationExpandsTenantButtonsForSubmittedPages() {
        SysTenant tenant = activeTenant(10L);
        when(sysTenantRepository.findById(10L)).thenReturn(tenant);
        when(sysMenuService.listTenantAssignableMenus()).thenReturn(List.of(
            menu(1L, 0L, MenuType.DIRECTORY),
            menu(2L, 1L, MenuType.MENU),
            menu(3L, 2L, MenuType.BUTTON),
            menu(4L, 1L, MenuType.MENU),
            menu(5L, 4L, MenuType.BUTTON)));
        when(sysTenantMenuRepository.findMenuIdsByTenantId(10L)).thenReturn(Set.of());
        when(sysMenuService.mapAssignableVisible()).thenReturn(Map.of());
        stubEmptyRoleSync(10L);
        when(sysTenantRepository.incrementVersion(10L, 0)).thenReturn(true);

        SysTenantMenuActivateDTO dto = new SysTenantMenuActivateDTO();
        dto.setTenantId(10L);
        dto.setVersion(0);
        dto.setMenuIds(List.of(1L, 2L));
        sysTenantMenuService.syncActivation(dto);

        verify(sysTenantMenuRepository).saveAll(relationsCaptor.capture());
        assertThat(relationsCaptor.getValue())
            .extracting(SysTenantMenu::getMenuId)
            .containsExactlyInAnyOrder(1L, 2L, 3L);

        verify(sysRoleMenuService).grantTenantAdminOnActivation(eq(10L), grantedMenuIdsCaptor.capture());
        assertThat(grantedMenuIdsCaptor.getValue()).containsExactlyInAnyOrder(1L, 2L, 3L);
    }

    @Test
    void syncActivationRevokesButtonsWhenPageRemoved() {
        SysTenant tenant = activeTenant(10L);
        when(sysTenantRepository.findById(10L)).thenReturn(tenant);
        when(sysMenuService.listTenantAssignableMenus()).thenReturn(List.of(
            menu(1L, 0L, MenuType.DIRECTORY),
            menu(2L, 1L, MenuType.MENU),
            menu(3L, 2L, MenuType.BUTTON)));
        when(sysTenantMenuRepository.findMenuIdsByTenantId(10L)).thenReturn(Set.of(1L, 2L, 3L));
        stubEmptyRoleSync(10L);
        when(sysTenantRepository.incrementVersion(10L, 0)).thenReturn(true);

        SysTenantMenuActivateDTO dto = new SysTenantMenuActivateDTO();
        dto.setTenantId(10L);
        dto.setVersion(0);
        dto.setMenuIds(List.of());
        sysTenantMenuService.syncActivation(dto);

        verify(sysTenantMenuRepository, never()).saveAll(any());
        verify(sysTenantMenuRepository).removeByTenantIdAndMenuIds(10L, Set.of(1L, 2L, 3L));
        verify(sysRoleMenuService).revokeTenantBindingsForMenus(10L, Set.of(1L, 2L, 3L));
        verify(userContextCache).bumpStructureVersion(10L);
        verify(userContextCache, never()).bumpStructureVersion();
    }

    @Test
    void syncActivationRejectsNonTenantMenu() {
        when(sysTenantRepository.findById(10L)).thenReturn(activeTenant(10L));
        when(sysMenuService.listTenantAssignableMenus()).thenReturn(List.of(menu(1L, 0L, MenuType.DIRECTORY)));

        SysTenantMenuActivateDTO dto = new SysTenantMenuActivateDTO();
        dto.setTenantId(10L);
        dto.setVersion(0);
        dto.setMenuIds(List.of(999L));

        assertThatThrownBy(() -> sysTenantMenuService.syncActivation(dto))
            .isInstanceOfSatisfying(BizException.class, exception -> {
                assertThat(exception.getResultCode()).isEqualTo(ResultCode.BAD_REQUEST);
                assertThat(exception.getMessageKey()).isEqualTo("system.menu.not-tenant-assignable");
            });

        verify(sysTenantMenuRepository, never()).saveAll(any());
    }

    private void stubEmptyRoleSync(Long tenantId) {
        SysRoleMenuService.RoleBindingSyncResult empty = SysRoleMenuService.RoleBindingSyncResult.empty();
        when(sysRoleMenuService.revokeTenantBindingsForMenus(eq(tenantId), any())).thenReturn(empty);
        when(sysRoleMenuService.grantTenantAdminOnActivation(eq(tenantId), any())).thenReturn(empty);
        when(sysRoleMenuService.grantTenantBaseOnActivation(eq(tenantId), any(), any())).thenReturn(empty);
    }

    private SysTenant activeTenant(Long id) {
        SysTenant tenant = new SysTenant();
        tenant.setId(id);
        tenant.setCode("demo");
        tenant.setStatus(TenantStatus.ACTIVE.getCode());
        tenant.setVersion(0);
        return tenant;
    }

    private SysMenuVO menu(Long id, Long parentId, MenuType type) {
        return SysMenuVO.builder()
            .id(id)
            .parentId(parentId)
            .type(type.getCode())
            .domains(List.of(2))
            .build();
    }
}
