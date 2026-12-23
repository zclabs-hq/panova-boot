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

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.modules.system.application.assembler.SysUserOrgAssembler;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserContextVO;
import cn.zclabs.panova.modules.system.controller.vo.user.org.SysUserOrgVO;
import cn.zclabs.panova.modules.system.domain.entity.SysUserOrg;
import cn.zclabs.panova.modules.system.domain.repository.SysUserOrgRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysUserOrgDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysUserOrgMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * 用户组织关联仓储实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Repository
@RequiredArgsConstructor
public class SysUserOrgRepositoryImpl implements SysUserOrgRepository {

    private final SysUserOrgMapper sysUserOrgMapper;

    private final SysUserOrgAssembler sysUserOrgAssembler;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public List<SysUserOrg> findByUserId(Long userId) {
        LambdaQueryWrapper<SysUserOrgDO> wrapper = byUserIdWrapper(userId);
        List<SysUserOrgDO> dataObjects = sysUserOrgMapper.selectList(wrapper);
        return sysUserOrgAssembler.toEntityList(dataObjects);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public List<SysUserOrgVO> findVOByUserId(Long userId) {
        return sysUserOrgMapper.selectVOListByUserId(UserContextHolder.tenantId(), userId);
    }

    @Override
    public List<SysUserOrgVO> findSnapshotRowsByUserId(Long userId) {
        return sysUserOrgMapper.selectSnapshotRowsByUserId(UserContextHolder.tenantId(), userId);
    }

    @Override
    public List<SysUserContextVO.OrgSummary> findContextSummariesByUserId(Long userId) {
        return sysUserOrgMapper.selectContextSummariesByUserId(UserContextHolder.tenantId(), userId);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public void saveAll(List<SysUserOrg> userOrganizations) {
        List<SysUserOrgDO> dos = userOrganizations.stream().map(sysUserOrgAssembler::toDO).toList();
        sysUserOrgMapper.insert(dos);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public void removeByUserId(Long userId) {
        sysUserOrgMapper.delete(byUserIdWrapper(userId));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public boolean updatePrimaryOrg(Long userId, Long orgId) {
        // 用户主组织唯一，仅清除原主组织标记并设置目标主组织标记
        Long tenantId = UserContextHolder.tenantId();
        int cleared = sysUserOrgMapper.updateClearPrimaryFlag(tenantId, userId, orgId);
        int set = sysUserOrgMapper.updateSetPrimaryFlag(tenantId, userId, orgId);
        return cleared > 0 || set > 0;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public List<Long> findUserIdsByOrgIds(Collection<Long> orgIds) {
        if (ObjectUtils.isEmpty(orgIds)) {
            return List.of();
        }
        LambdaQueryWrapper<SysUserOrgDO> wrapper = QueryConditions.lambda(SysUserOrgDO.class)
            .inAlways(SysUserOrgDO::getOrgId, orgIds)
            .orderByAsc(SysUserOrgDO::getUserId)
            .build();
        return sysUserOrgMapper.selectList(wrapper).stream().map(SysUserOrgDO::getUserId).distinct().toList();
    }

    /**
     * 构造用户组织关系的用户条件
     *
     * @param userId 用户 ID
     * @return {@link LambdaQueryWrapper} 用户条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private LambdaQueryWrapper<SysUserOrgDO> byUserIdWrapper(Long userId) {
        return QueryConditions.lambda(SysUserOrgDO.class)
            .eqAlways(SysUserOrgDO::getUserId, userId)
            .workspace(SysUserOrgDO::getTenantId, UserContextHolder.tenantId())
            .build();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public List<Long> findPrimaryOrgIdsByUserIds(Long tenantId, Collection<Long> userIds) {
        if (ObjectUtils.isEmpty(userIds)) {
            return List.of();
        }
        QueryConditions<SysUserOrgDO> conditions = QueryConditions.lambda(SysUserOrgDO.class)
            .select(SysUserOrgDO::getOrgId)
            .inAlways(SysUserOrgDO::getUserId, userIds)
            .eqAlways(SysUserOrgDO::getPrimaryFlag, FlagUtils.toValue(true));
        if (tenantId == null) {
            conditions.isNull(SysUserOrgDO::getTenantId);
        } else {
            conditions.eqAlways(SysUserOrgDO::getTenantId, tenantId);
        }
        return sysUserOrgMapper.selectList(conditions.build()).stream().map(SysUserOrgDO::getOrgId).distinct().toList();
    }
}
