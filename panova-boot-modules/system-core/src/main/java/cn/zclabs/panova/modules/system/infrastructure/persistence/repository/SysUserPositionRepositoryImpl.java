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
import cn.zclabs.panova.modules.system.application.assembler.SysUserPositionAssembler;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserContextVO;
import cn.zclabs.panova.modules.system.controller.vo.user.position.SysUserPositionVO;
import cn.zclabs.panova.modules.system.domain.entity.SysUserPosition;
import cn.zclabs.panova.modules.system.domain.model.SysUserPositionSnapshot;
import cn.zclabs.panova.modules.system.domain.repository.SysUserPositionRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysUserPositionDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysUserPositionMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 用户岗位关联仓储实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Repository
@RequiredArgsConstructor
public class SysUserPositionRepositoryImpl implements SysUserPositionRepository {

    private final SysUserPositionMapper sysUserPositionMapper;

    private final SysUserPositionAssembler sysUserPositionAssembler;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public List<SysUserPosition> findByUserId(Long userId) {
        LambdaQueryWrapper<SysUserPositionDO> wrapper = byUserIdWrapper(userId);
        List<SysUserPositionDO> dataObjects = sysUserPositionMapper.selectList(wrapper);
        return sysUserPositionAssembler.toEntityList(dataObjects);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public List<SysUserPositionVO> findVOByUserId(Long userId) {
        return sysUserPositionMapper.selectVOListByUserId(UserContextHolder.tenantId(), userId);
    }

    @Override
    public List<SysUserContextVO.PositionSummary> findContextSummariesByUserId(Long userId) {
        return sysUserPositionMapper.selectContextSummariesByUserId(UserContextHolder.tenantId(), userId);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public SysUserPositionSnapshot findPositionSnapshot(Long userId) {
        List<SysUserPositionVO> links = sysUserPositionMapper.selectSnapshotRowsByUserId(UserContextHolder.tenantId(), userId);
        if (links.isEmpty()) {
            return new SysUserPositionSnapshot(List.of(), Map.of(), Map.of());
        }
        List<Long> positionIds = links.stream().map(SysUserPositionVO::getPositionId).distinct().toList();
        List<SysUserPositionVO> primaries = links.stream()
            .filter(link -> FlagUtils.isTrue(link.getPrimaryFlag())).toList();
        Map<Long, Long> primaryPositionIdByDept = primaries.stream()
            .collect(Collectors.toMap(SysUserPositionVO::getDeptId, SysUserPositionVO::getPositionId, (a, _) -> a));
        Map<Long, String> primaryPositionNameByDept = primaries.stream()
            .filter(link -> link.getPositionName() != null)
            .collect(Collectors.toMap(SysUserPositionVO::getDeptId, SysUserPositionVO::getPositionName, (a, _) -> a));
        return new SysUserPositionSnapshot(positionIds, primaryPositionIdByDept, primaryPositionNameByDept);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public void saveAll(List<SysUserPosition> userPositions) {
        List<SysUserPositionDO> dos = userPositions.stream().map(sysUserPositionAssembler::toDO).toList();
        sysUserPositionMapper.insert(dos);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public void removeByUserId(Long userId) {
        sysUserPositionMapper.delete(byUserIdWrapper(userId));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public List<Long> findUserIdsByPositionIds(Collection<Long> positionIds) {
        if (ObjectUtils.isEmpty(positionIds)) {
            return List.of();
        }
        LambdaQueryWrapper<SysUserPositionDO> wrapper = QueryConditions.lambda(SysUserPositionDO.class)
            .inAlways(SysUserPositionDO::getPositionId, positionIds).orderByAsc(SysUserPositionDO::getUserId).build();
        return sysUserPositionMapper.selectList(wrapper).stream().map(SysUserPositionDO::getUserId).distinct().toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public List<SysUserPosition> findPrimaryByUserIds(Long tenantId, Collection<Long> userIds) {
        if (ObjectUtils.isEmpty(userIds)) {
            return List.of();
        }
        LambdaQueryWrapper<SysUserPositionDO> wrapper = QueryConditions.lambda(SysUserPositionDO.class)
            .inAlways(SysUserPositionDO::getUserId, userIds)
            .workspace(SysUserPositionDO::getTenantId, tenantId)
            .eqAlways(SysUserPositionDO::getPrimaryFlag, FlagUtils.toValue(true))
            .orderByAsc(SysUserPositionDO::getUserId)
            .orderByAsc(SysUserPositionDO::getDeptId)
            .build();
        return sysUserPositionAssembler.toEntityList(sysUserPositionMapper.selectList(wrapper));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public boolean updatePrimaryPosition(Long userId, Long positionId, Long deptId) {
        // 同一部门下主岗位唯一，仅清除其他原主岗位标记并设置目标主岗位标记
        Long tenantId = UserContextHolder.tenantId();
        int cleared = sysUserPositionMapper.updateClearPrimaryFlagInDept(tenantId, userId, deptId, positionId);
        int set = sysUserPositionMapper.updateSetPrimaryFlag(tenantId, userId, positionId, deptId);
        return cleared > 0 || set > 0;
    }

    /**
     * 构造用户岗位关系的用户条件
     *
     * @param userId 用户 ID
     * @return {@link LambdaQueryWrapper} 用户条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private LambdaQueryWrapper<SysUserPositionDO> byUserIdWrapper(Long userId) {
        return QueryConditions.lambda(SysUserPositionDO.class)
            .eqAlways(SysUserPositionDO::getUserId, userId)
            .workspace(SysUserPositionDO::getTenantId, UserContextHolder.tenantId())
            .build();
    }

}
