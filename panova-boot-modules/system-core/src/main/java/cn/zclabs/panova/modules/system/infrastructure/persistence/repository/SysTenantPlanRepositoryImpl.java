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
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.infrastructure.persistence.repository.AbstractRepositoryImpl;
import cn.zclabs.panova.modules.system.application.assembler.SysTenantPlanAssembler;
import cn.zclabs.panova.modules.system.application.dto.tenant.plan.SysTenantPlanQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.plan.SysTenantPlanVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTenantPlan;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantPlanRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysTenantPlanDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysTenantPlanMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 套餐持久化和引用校验
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-08
 */
@Repository
@RequiredArgsConstructor
public class SysTenantPlanRepositoryImpl
    extends AbstractRepositoryImpl<SysTenantPlan, SysTenantPlanVO, SysTenantPlanQueryDTO, SysTenantPlanDO, SysTenantPlanMapper>
    implements SysTenantPlanRepository {

    private final SysTenantPlanMapper sysTenantPlanMapper;

    private final SysTenantPlanAssembler sysTenantPlanAssembler;

    @Override
    protected SysTenantPlanMapper mapper() {
        return sysTenantPlanMapper;
    }

    @Override
    protected SysTenantPlanAssembler assembler() {
        return sysTenantPlanAssembler;
    }

    @Override
    public RPage<SysTenantPlanVO> findPage(SysTenantPlanQueryDTO queryDTO) {
        return findPage(queryDTO, QueryConditions.lambda(SysTenantPlanDO.class)
            .like(SysTenantPlanDO::getName, queryDTO.getName())
            .eq(SysTenantPlanDO::getCode, queryDTO.getCode())
            .eq(SysTenantPlanDO::getStatus, queryDTO.getStatus())
            .orderByAsc(SysTenantPlanDO::getSort, SysTenantPlanDO::getId).build());
    }

    @Override
    public List<SysTenantPlanVO> findEnabled() {
        return findVOList(QueryConditions.lambda(SysTenantPlanDO.class)
            .eqAlways(SysTenantPlanDO::getStatus, CommonStatus.ENABLED.getCode())
            .orderByAsc(SysTenantPlanDO::getSort, SysTenantPlanDO::getId).build());
    }

    @Override
    public boolean existsByCode(String code, Long excludeId) {
        return sysTenantPlanMapper.exists(QueryConditions.lambda(SysTenantPlanDO.class)
            .eqAlways(SysTenantPlanDO::getCode, code)
            .neIf(SysTenantPlanDO::getId, excludeId, excludeId != null).build());
    }

    @Override
    public boolean existsTenantReference(Long id) {
        return sysTenantPlanMapper.selectTenantReferenceCount(id) > 0;
    }
}
