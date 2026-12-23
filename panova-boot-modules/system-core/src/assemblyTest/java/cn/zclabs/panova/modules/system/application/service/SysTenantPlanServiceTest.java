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
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.modules.system.api.enums.MenuType;
import cn.zclabs.panova.modules.system.application.assembler.SysTenantPlanAssembler;
import cn.zclabs.panova.modules.system.application.dto.tenant.plan.SysTenantPlanCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.tenant.plan.SysTenantPlanUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.menu.SysMenuVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTenantPlan;
import cn.zclabs.panova.modules.system.domain.repository.SysMenuRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantPlanRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 套餐模板仅维护租户域目录与页面（拒绝按钮），开通或重置时自动展开页面下属租户域按钮
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-08
 */
@ExtendWith(MockitoExtension.class)
class SysTenantPlanServiceTest {
    @Mock
    private SysTenantPlanRepository sysTenantPlanRepository;
    @Mock
    private SysTenantPlanAssembler sysTenantPlanAssembler;
    @Mock
    private SysMenuRepository sysMenuRepository;
    @Mock
    private OperationLogRecorder operationLog;
    @InjectMocks
    private SysTenantPlanService sysTenantPlanService;

    @BeforeEach
    void setPlatform() {
        WorkspaceTestSupport.enter(null);
    }

    @AfterEach
    void clearContext() {
        UserContextHolder.clear();
    }

    @Test
    void createRejectsTenantButton() {
        SysTenantPlanCreateDTO dto = new SysTenantPlanCreateDTO();
        when(sysTenantPlanAssembler.toCreateEntity(dto)).thenReturn(plan(List.of(3L)));
        when(sysMenuRepository.findAllByDomain(2)).thenReturn(List.of(
            menu(1L, 0L, MenuType.DIRECTORY), menu(2L, 1L, MenuType.MENU), menu(3L, 2L, MenuType.BUTTON)));

        assertThatThrownBy(() -> sysTenantPlanService.create(dto))
            .isInstanceOfSatisfying(BizException.class,
                exception -> assertThat(exception.getMessageKey()).isEqualTo("system.tenant-plan.menu-invalid"));
    }

    @Test
    void updateRejectsTenantButton() {
        SysTenantPlanUpdateDTO dto = new SysTenantPlanUpdateDTO();
        when(sysTenantPlanAssembler.toUpdateEntity(dto)).thenReturn(plan(List.of(3L)));
        when(sysMenuRepository.findAllByDomain(2)).thenReturn(List.of(
            menu(1L, 0L, MenuType.DIRECTORY), menu(2L, 1L, MenuType.MENU), menu(3L, 2L, MenuType.BUTTON)));

        assertThatThrownBy(() -> sysTenantPlanService.update(dto))
            .isInstanceOfSatisfying(BizException.class,
                exception -> assertThat(exception.getMessageKey()).isEqualTo("system.tenant-plan.menu-invalid"));
    }

    @Test
    void createCompletesAssignableParentsForPagesAndRemovesDuplicates() {
        SysTenantPlan plan = plan(List.of(2L, 2L));
        SysTenantPlanCreateDTO dto = new SysTenantPlanCreateDTO();
        when(sysTenantPlanAssembler.toCreateEntity(dto)).thenReturn(plan);
        when(sysMenuRepository.findAllByDomain(2)).thenReturn(List.of(
            menu(1L, 0L, MenuType.DIRECTORY), menu(2L, 1L, MenuType.MENU), menu(3L, 2L, MenuType.BUTTON)));
        when(operationLog.create(1L, "demo")).thenReturn(mock(OperationLogRecorder.Builder.class));

        assertThat(sysTenantPlanService.create(dto)).isEqualTo(1L);

        assertThat(plan.getMenuIds()).containsExactly(2L, 1L);
        verify(sysTenantPlanRepository).save(plan);
    }

    @Test
    void updateCompletesAssignableParentsForPages() {
        SysTenantPlan plan = plan(List.of(2L));
        SysTenantPlanUpdateDTO dto = new SysTenantPlanUpdateDTO();
        when(sysTenantPlanAssembler.toUpdateEntity(dto)).thenReturn(plan);
        when(sysMenuRepository.findAllByDomain(2)).thenReturn(List.of(
            menu(1L, 0L, MenuType.DIRECTORY), menu(2L, 1L, MenuType.MENU), menu(3L, 2L, MenuType.BUTTON)));
        when(sysTenantPlanRepository.update(plan)).thenReturn(true);
        when(operationLog.update(1L, "demo")).thenReturn(mock(OperationLogRecorder.Builder.class));

        sysTenantPlanService.update(dto);

        assertThat(plan.getMenuIds()).containsExactly(2L, 1L);
        verify(sysTenantPlanRepository).update(plan);
    }

    @Test
    void activationExpandsTenantButtonsForActivatedPages() {
        stubActivation(List.of(2L), List.of(
            menu(1L, 0L, MenuType.DIRECTORY),
            menu(2L, 1L, MenuType.MENU),
            menu(3L, 2L, MenuType.BUTTON),
            menu(4L, 2L, MenuType.BUTTON),
            menu(5L, 1L, MenuType.MENU),
            menu(6L, 5L, MenuType.BUTTON),
            menu(7L, 99L, MenuType.BUTTON)));

        assertThat(sysTenantPlanService.listActivationMenus(1L)).containsExactly(2L, 1L, 3L, 4L);
    }

    @Test
    void activationSkipsDeletedMenusAndExpandsRemainingButtons() {
        stubActivation(List.of(2L, 888L), List.of(
            menu(1L, 0L, MenuType.DIRECTORY),
            menu(2L, 1L, MenuType.MENU),
            menu(3L, 2L, MenuType.BUTTON)));

        assertThat(sysTenantPlanService.listActivationMenus(1L)).containsExactly(2L, 1L, 3L);
    }

    @Test
    void createRejectsIdOutsideTenantDomain() {
        SysTenantPlanCreateDTO dto = new SysTenantPlanCreateDTO();
        when(sysTenantPlanAssembler.toCreateEntity(dto)).thenReturn(plan(List.of(99L)));
        when(sysMenuRepository.findAllByDomain(2)).thenReturn(List.of(menu(3L, 99L, MenuType.BUTTON)));

        assertThatThrownBy(() -> sysTenantPlanService.create(dto))
            .isInstanceOfSatisfying(BizException.class,
                exception -> assertThat(exception.getMessageKey()).isEqualTo("system.tenant-plan.menu-invalid"));
    }

    @Test
    void activationStillRejectsPageWithUnavailableParent() {
        stubActivation(List.of(2L), List.of(menu(2L, 99L, MenuType.MENU)));

        assertInvalidActivation();
    }

    @Test
    void activationStillRejectsCycles() {
        stubActivation(List.of(2L), List.of(menu(1L, 2L, MenuType.DIRECTORY), menu(2L, 1L, MenuType.DIRECTORY)));

        assertInvalidActivation();
    }

    private void assertInvalidActivation() {
        assertThatThrownBy(() -> sysTenantPlanService.listActivationMenus(1L))
            .isInstanceOfSatisfying(BizException.class,
                exception -> assertThat(exception.getMessageKey()).isEqualTo("system.tenant-plan.menu-invalid"));
    }

    private void stubActivation(List<Long> ids, List<SysMenuVO> menus) {
        when(sysTenantPlanRepository.findById(1L)).thenReturn(plan(ids));
        when(sysMenuRepository.findAllByDomain(2)).thenReturn(menus);
    }

    private SysTenantPlan plan(List<Long> ids) {
        SysTenantPlan plan = new SysTenantPlan();
        plan.setId(1L);
        plan.setCode("demo");
        plan.setStatus(1);
        plan.setMenuIds(ids);
        return plan;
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
