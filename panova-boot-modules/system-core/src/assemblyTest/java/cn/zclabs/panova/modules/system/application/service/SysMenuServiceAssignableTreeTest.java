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
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.modules.system.api.enums.MenuType;
import cn.zclabs.panova.modules.system.application.assembler.SysMenuTreeAssembler;
import cn.zclabs.panova.modules.system.application.assembler.SysMenuTreeAssemblerImpl;
import cn.zclabs.panova.modules.system.application.guard.RoleAssignGuard;
import cn.zclabs.panova.modules.system.controller.vo.menu.SysMenuTreeVO;
import cn.zclabs.panova.modules.system.controller.vo.menu.SysMenuVO;
import cn.zclabs.panova.modules.system.domain.repository.SysMenuRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * 可分配树保留平台页面下的租户按钮，不带入平台父菜单
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@ExtendWith(MockitoExtension.class)
class SysMenuServiceAssignableTreeTest {
    @Mock
    private SysMenuRepository sysMenuRepository;
    @Mock
    private RoleAssignGuard roleAssignGuard;
    @Spy
    private SysMenuTreeAssembler sysMenuTreeAssembler = new SysMenuTreeAssemblerImpl();
    @InjectMocks
    private SysMenuService sysMenuService;

    @AfterEach
    void clearContext() {
        UserContextHolder.clear();
    }

    @Test
    void keepsTenantButtonsWithoutTheirPlatformParentAndPreservesNormalTree() {
        WorkspaceTestSupport.enter(null);
        when(sysMenuRepository.findAllByDomain(WorkspaceType.TENANT.getCode())).thenReturn(List.of(
            menu(1L, 0L, MenuType.DIRECTORY), menu(2L, 1L, MenuType.MENU),
            menu(3L, 2L, MenuType.BUTTON), menu(4L, 99L, MenuType.BUTTON),
            menu(5L, 100L, MenuType.MENU)));

        List<SysMenuTreeVO> tree = sysMenuService.getTenantAssignableTree();

        assertThat(tree).extracting(SysMenuTreeVO::getId).containsExactly(1L, 4L);
        assertThat(tree.getFirst().getChildren()).extracting(SysMenuTreeVO::getId).containsExactly(2L);
        assertThat(tree.getFirst().getChildren().getFirst().getChildren())
            .extracting(SysMenuTreeVO::getId).containsExactly(3L);
        assertThat(tree.getLast().getParentId()).isEqualTo(99L);
        assertThat(tree.getLast().getName()).isEqualTo("menu-4");
        assertThat(tree.getLast().getChildren()).isEmpty();
    }

    @Test
    void roleAssignableTreeKeepsOnlyGrantedMenusAndTheirParents() {
        WorkspaceTestSupport.enter(null);
        when(sysMenuRepository.findAll()).thenReturn(List.of(
            menu(1L, 0L, MenuType.DIRECTORY), menu(2L, 1L, MenuType.MENU),
            menu(3L, 2L, MenuType.BUTTON), menu(4L, 2L, MenuType.BUTTON),
            menu(5L, 0L, MenuType.MENU)));
        when(roleAssignGuard.findAssignableMenuScope()).thenReturn(Optional.of(Set.of(2L, 3L)));

        List<SysMenuTreeVO> tree = sysMenuService.getRoleAssignableTree();

        assertThat(tree).extracting(SysMenuTreeVO::getId).containsExactly(1L);
        assertThat(tree.getFirst().getChildren()).extracting(SysMenuTreeVO::getId).containsExactly(2L);
        assertThat(tree.getFirst().getChildren().getFirst().getChildren())
            .extracting(SysMenuTreeVO::getId).containsExactly(3L);
    }

    @Test
    void roleAssignableTreeIsCompleteForWorkspaceAdmin() {
        WorkspaceTestSupport.enter(null);
        when(sysMenuRepository.findAll()).thenReturn(List.of(
            menu(1L, 0L, MenuType.DIRECTORY), menu(5L, 0L, MenuType.MENU)));
        when(roleAssignGuard.findAssignableMenuScope()).thenReturn(Optional.empty());

        assertThat(sysMenuService.getRoleAssignableTree()).extracting(SysMenuTreeVO::getId).containsExactly(1L, 5L);
    }

    /**
     * 创建带真实父级的租户域菜单
     *
     * @param id 菜单 ID
     * @param parentId 父菜单 ID
     * @param type 菜单类型
     * @return {@link SysMenuVO} 菜单数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private SysMenuVO menu(Long id, Long parentId, MenuType type) {
        return SysMenuVO.builder().id(id).parentId(parentId).name("menu-" + id)
            .type(type.getCode()).domains(List.of(WorkspaceType.TENANT.getCode())).sort(0).build();
    }
}
