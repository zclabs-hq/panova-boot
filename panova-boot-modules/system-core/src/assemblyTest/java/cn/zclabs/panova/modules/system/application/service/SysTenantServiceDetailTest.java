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

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.api.enums.TenantQuotaType;
import cn.zclabs.panova.modules.system.application.assembler.SysTenantAssembler;
import cn.zclabs.panova.modules.system.controller.SysTenantController;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantUsageVO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * 租户详情附带配额用量，租户身份只能读取自身，平台聚合详情复用成员统计
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@ExtendWith(MockitoExtension.class)
class SysTenantServiceDetailTest {
    @Mock
    private SysTenantRepository sysTenantRepository;

    @Mock
    private SysTenantAssembler sysTenantAssembler;

    @Mock
    private SysTenantQuotaService sysTenantQuotaService;

    @Mock
    private SysUserService sysUserService;

    @InjectMocks
    private SysTenantService sysTenantService;

    @BeforeEach
    void setPlatform() {
        WorkspaceTestSupport.enter(null);
    }

    @AfterEach
    void clearContext() {
        UserContextHolder.clear();
    }

    @Test
    void platformDetailReturnsUsageWithPlanFields() {
        List<SysTenantUsageVO> usage = stubDetail();

        SysTenantVO detail = sysTenantService.getById(1L);

        assertThat(detail.getId()).isEqualTo(1L);
        assertThat(detail.getUsage()).isSameAs(usage);
        verify(sysTenantRepository).findById(1L);
        verify(sysTenantRepository).findVOById(1L);
        verifyNoMoreInteractions(sysTenantRepository);
    }

    @Test
    void tenantCanReadOwnDetailWithUsage() {
        WorkspaceTestSupport.enter(1L);
        List<SysTenantUsageVO> usage = stubDetail();

        assertThat(sysTenantService.getById(1L).getUsage()).isSameAs(usage);
    }

    @Test
    void tenantCannotReadAnotherTenantEvenWithDetailPermission() {
        WorkspaceTestSupport.enter(1L);

        assertThatThrownBy(() -> sysTenantService.getById(2L))
            .isInstanceOfSatisfying(BizException.class,
                exception -> assertThat(exception.getMessageKey()).isEqualTo("common.row.not-accessible"));

        verifyNoInteractions(sysTenantRepository, sysTenantQuotaService, sysTenantAssembler);
    }

    @Test
    void aggregateReusesUsageMemberCount() {
        List<SysTenantUsageVO> usage = stubDetail();

        var aggregate = sysTenantService.getAggregateById(1L);

        assertThat(aggregate.getTenant().getUsage()).isSameAs(usage);
        assertThat(aggregate.getMemberCount()).isEqualTo(5);
        verify(sysTenantRepository).findById(1L);
        verify(sysTenantRepository).findVOById(1L);
        verifyNoMoreInteractions(sysTenantRepository);
    }

    @Test
    void tenantCannotReadPlatformAggregate() {
        WorkspaceTestSupport.enter(1L);

        assertThatThrownBy(() -> sysTenantService.getAggregateById(1L)).isInstanceOf(BizException.class);

        verifyNoInteractions(sysTenantRepository, sysTenantQuotaService, sysTenantAssembler);
    }

    @Test
    void detailAcceptsPlatformOrSubscriptionPermission() throws NoSuchMethodException {
        SaCheckPermission permission = SysTenantController.class.getMethod("getById", Long.class)
            .getAnnotation(SaCheckPermission.class);

        assertThat(permission.value()).containsExactlyInAnyOrder("sys:tenant:detail", "sys:tenant-usage:mine");
        assertThat(permission.mode()).isEqualTo(SaMode.OR);
    }

    /**
     * 提供同一租户实体、详情和配额统计，便于检查查询复用
     *
     * @return {@link List} 配额统计
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    private List<SysTenantUsageVO> stubDetail() {
        SysTenant tenant = new SysTenant();
        tenant.setId(1L);
        when(sysTenantRepository.findById(1L)).thenReturn(tenant);
        when(sysTenantRepository.findVOById(1L)).thenReturn(SysTenantVO.builder().id(1L).build());
        List<SysTenantUsageVO> usage = List.of(new SysTenantUsageVO(
            TenantQuotaType.MEMBER_COUNT.getCode(), "", 20, 20, false, 5));
        when(sysTenantQuotaService.listUsage(tenant)).thenReturn(usage);
        return usage;
    }
}
