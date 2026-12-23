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

import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.modules.system.application.assembler.SysDeptPositionAssembler;
import cn.zclabs.panova.modules.system.controller.vo.dept.position.SysDeptPositionVO;
import cn.zclabs.panova.modules.system.domain.entity.SysDeptPosition;
import cn.zclabs.panova.modules.system.domain.repository.SysDeptPositionRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysDeptPositionDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysDeptPositionMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.google.common.collect.ImmutableSetMultimap;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * 部门岗位关联仓储实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Repository
@RequiredArgsConstructor
public class SysDeptPositionRepositoryImpl implements SysDeptPositionRepository {

    private final SysDeptPositionMapper sysDeptPositionMapper;

    private final SysDeptPositionAssembler sysDeptPositionAssembler;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public List<SysDeptPositionVO> findVOByDeptIds(Collection<Long> deptIds) {
        if (ObjectUtils.isEmpty(deptIds)) {
            return List.of();
        }
        LambdaQueryWrapper<SysDeptPositionDO> wrapper = QueryConditions.lambda(SysDeptPositionDO.class)
            .inAlways(SysDeptPositionDO::getDeptId, deptIds).orderByAsc(SysDeptPositionDO::getDeptId).build();
        return sysDeptPositionMapper.selectList(wrapper).stream().map(sysDeptPositionAssembler::toVO).toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public ImmutableSetMultimap<Long, Long> findPositionIdsByDeptIds(Collection<Long> deptIds) {
        return findVOByDeptIds(deptIds).stream()
            .collect(ImmutableSetMultimap.toImmutableSetMultimap(
                SysDeptPositionVO::getDeptId, SysDeptPositionVO::getPositionId));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public List<SysDeptPosition> findByDeptId(Long deptId) {
        LambdaQueryWrapper<SysDeptPositionDO> wrapper = byDeptIdWrapper(deptId);
        List<SysDeptPositionDO> dataObjects = sysDeptPositionMapper.selectList(wrapper);
        return sysDeptPositionAssembler.toEntityList(dataObjects);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public List<SysDeptPositionVO> findVOByDeptId(Long deptId) {
        LambdaQueryWrapper<SysDeptPositionDO> wrapper = byDeptIdWrapper(deptId);
        return sysDeptPositionMapper.selectList(wrapper).stream().map(sysDeptPositionAssembler::toVO).toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public void saveAll(List<SysDeptPosition> deptPositions) {
        List<SysDeptPositionDO> dataObjects = deptPositions.stream().map(sysDeptPositionAssembler::toDO).toList();
        sysDeptPositionMapper.insert(dataObjects);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public void removeByDeptIds(Collection<Long> deptIds) {
        if (ObjectUtils.isEmpty(deptIds)) {
            return;
        }
        LambdaQueryWrapper<SysDeptPositionDO> wrapper = QueryConditions.lambda(SysDeptPositionDO.class)
            .inAlways(SysDeptPositionDO::getDeptId, deptIds).build();
        sysDeptPositionMapper.delete(wrapper);
    }

    @Override
    public List<Long> findDeptIdsByPositionIds(Collection<Long> positionIds) {
        if (ObjectUtils.isEmpty(positionIds)) {
            return List.of();
        }
        LambdaQueryWrapper<SysDeptPositionDO> wrapper = QueryConditions.lambda(SysDeptPositionDO.class)
            .select(SysDeptPositionDO::getDeptId)
            .inAlways(SysDeptPositionDO::getPositionId, positionIds)
            .build();
        return sysDeptPositionMapper.selectList(wrapper).stream()
            .map(SysDeptPositionDO::getDeptId)
            .distinct()
            .sorted()
            .toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public void removeByPositionIds(Collection<Long> positionIds) {
        if (ObjectUtils.isEmpty(positionIds)) {
            return;
        }
        LambdaQueryWrapper<SysDeptPositionDO> wrapper = QueryConditions.lambda(SysDeptPositionDO.class)
            .inAlways(SysDeptPositionDO::getPositionId, positionIds).build();
        sysDeptPositionMapper.delete(wrapper);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public void removeByDeptIdAndPositionIds(Long deptId, Collection<Long> positionIds) {
        if (ObjectUtils.isEmpty(positionIds)) {
            return;
        }
        sysDeptPositionMapper.delete(byDeptIdAndPositionIdsWrapper(deptId, positionIds));
    }

    /**
     * 构造部门岗位关系的部门条件
     *
     * @param deptId 部门 ID
     * @return {@link LambdaQueryWrapper} 部门条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private LambdaQueryWrapper<SysDeptPositionDO> byDeptIdWrapper(Long deptId) {
        return QueryConditions.lambda(SysDeptPositionDO.class).eqAlways(SysDeptPositionDO::getDeptId, deptId).build();
    }

    /**
     * 构造指定部门和岗位集合的关系条件
     *
     * @param deptId      部门 ID
     * @param positionIds 岗位 ID 集合
     * @return {@link LambdaQueryWrapper} 关系条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private LambdaQueryWrapper<SysDeptPositionDO> byDeptIdAndPositionIdsWrapper(Long deptId,
                                                                                Collection<Long> positionIds) {
        return QueryConditions.lambda(SysDeptPositionDO.class).eqAlways(SysDeptPositionDO::getDeptId, deptId)
            .inAlways(SysDeptPositionDO::getPositionId, positionIds).build();
    }
}
