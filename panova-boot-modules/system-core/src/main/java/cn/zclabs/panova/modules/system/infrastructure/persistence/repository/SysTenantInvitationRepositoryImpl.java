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

package cn.zclabs.panova.modules.system.infrastructure.persistence.repository;

import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.infrastructure.persistence.mybatis.PageSupport;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.infrastructure.persistence.repository.AbstractRepositoryImpl;
import cn.zclabs.panova.modules.system.api.enums.TenantInvitationStatus;
import cn.zclabs.panova.modules.system.application.assembler.SysTenantInvitationAssembler;
import cn.zclabs.panova.modules.system.application.dto.tenant.SysTenantInvitationQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantInvitationVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTenantInvitation;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantInvitationRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysTenantInvitationDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysTenantInvitationMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.Instant;

/**
 * 租户邀请仓储实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-08
 */
@Repository
@RequiredArgsConstructor
public class SysTenantInvitationRepositoryImpl
    extends AbstractRepositoryImpl<SysTenantInvitation, SysTenantInvitationVO, SysTenantInvitationQueryDTO, SysTenantInvitationDO, SysTenantInvitationMapper>
    implements SysTenantInvitationRepository {

    private final SysTenantInvitationMapper sysTenantInvitationMapper;

    private final SysTenantInvitationAssembler sysTenantInvitationAssembler;

    @Override
    protected SysTenantInvitationMapper mapper() {
        return sysTenantInvitationMapper;
    }

    @Override
    protected SysTenantInvitationAssembler assembler() {
        return sysTenantInvitationAssembler;
    }

    @Override
    public RPage<SysTenantInvitationVO> findPage(SysTenantInvitationQueryDTO queryDTO) {
        LambdaQueryWrapper<SysTenantInvitationDO> wrapper = QueryConditions.lambda(SysTenantInvitationDO.class)
            .eq(SysTenantInvitationDO::getTenantId, queryDTO.getTenantId())
            .eq(SysTenantInvitationDO::getStatus, queryDTO.getStatus())
            .orderByDesc(SysTenantInvitationDO::getCreatedAt)
            .build();
        return findPage(queryDTO, wrapper);
    }

    @Override
    public RPage<SysTenantInvitationVO> findTenantInvitationPage(SysTenantInvitationQueryDTO queryDTO, Long tenantId) {
        IPage<SysTenantInvitationVO> page = PageSupport.toPage(queryDTO);
        IPage<SysTenantInvitationVO> invitationPage = sysTenantInvitationMapper.selectTenantInvitationPage(page,
            queryDTO, tenantId, TenantInvitationStatus.PENDING.getCode(), TenantInvitationStatus.EXPIRED.getCode(),
            Instant.now());
        return PageSupport.toResult(invitationPage);
    }

    @Override
    public RPage<SysTenantInvitationVO> findMyInvitationPage(SysTenantInvitationQueryDTO queryDTO, Long inviteeUserId) {
        IPage<SysTenantInvitationVO> page = PageSupport.toPage(queryDTO);
        IPage<SysTenantInvitationVO> invitationPage = sysTenantInvitationMapper.selectMyInvitationPage(page,
            queryDTO, inviteeUserId, TenantInvitationStatus.PENDING.getCode(), TenantInvitationStatus.EXPIRED.getCode(),
            Instant.now());
        return PageSupport.toResult(invitationPage);
    }

    @Override
    public long countPendingByInviteeUserId(Long inviteeUserId) {
        return sysTenantInvitationMapper.selectPendingCountByInviteeUserId(inviteeUserId,
            TenantInvitationStatus.PENDING.getCode(), Instant.now());
    }

    @Override
    public SysTenantInvitation findPendingByTenantIdAndInviteeId(Long tenantId, Long inviteeUserId) {
        if (tenantId == null || inviteeUserId == null) {
            return null;
        }
        LambdaQueryWrapper<SysTenantInvitationDO> wrapper = QueryConditions.lambda(SysTenantInvitationDO.class)
            .eqAlways(SysTenantInvitationDO::getTenantId, tenantId)
            .eqAlways(SysTenantInvitationDO::getInviteeUserId, inviteeUserId)
            .eqAlways(SysTenantInvitationDO::getStatus, TenantInvitationStatus.PENDING.getCode())
            .build();
        return sysTenantInvitationAssembler.toEntity(sysTenantInvitationMapper.selectOne(wrapper));
    }
}
