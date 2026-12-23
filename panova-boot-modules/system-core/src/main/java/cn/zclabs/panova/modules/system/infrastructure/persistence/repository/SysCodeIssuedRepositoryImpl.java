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
import cn.zclabs.panova.modules.system.application.assembler.SysCodeIssuedAssembler;
import cn.zclabs.panova.modules.system.application.dto.coderule.SysCodeIssuedQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.coderule.SysCodeIssuedVO;
import cn.zclabs.panova.modules.system.domain.repository.SysCodeIssuedRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysCodeIssuedDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysCodeIssuedMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

/**
 * 已发编号仓储实现
 * <p>
 * 已发编号表排除统一租户条件，租户列由语句参数写入
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */
@Repository
@RequiredArgsConstructor
public class SysCodeIssuedRepositoryImpl implements SysCodeIssuedRepository {

    private final SysCodeIssuedMapper sysCodeIssuedMapper;

    private final SysCodeIssuedAssembler sysCodeIssuedAssembler;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Override
    public boolean saveIgnoreDuplicate(Long tenantId, String ruleCode, String codeValue) {
        return sysCodeIssuedMapper.insertIgnoreDuplicate(IdWorker.getId(), tenantId, ruleCode, codeValue) != null;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Override
    public RPage<SysCodeIssuedVO> findPage(Long tenantId, String ruleCode, SysCodeIssuedQueryDTO queryDTO) {
        LambdaQueryWrapper<SysCodeIssuedDO> wrapper = QueryConditions.lambda(SysCodeIssuedDO.class)
            .workspace(SysCodeIssuedDO::getTenantId, tenantId)
            .eqAlways(SysCodeIssuedDO::getRuleCode, ruleCode)
            .like(SysCodeIssuedDO::getCodeValue, queryDTO.getCodeValue())
            .orderByDesc(SysCodeIssuedDO::getIssuedAt, SysCodeIssuedDO::getId)
            .build();
        IPage<SysCodeIssuedDO> page = sysCodeIssuedMapper.selectPage(PageSupport.toPage(queryDTO), wrapper);
        return PageSupport.toResult(page).map(sysCodeIssuedAssembler::toVO);
    }
}
