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
import cn.zclabs.panova.modules.system.application.assembler.SysPositionRoleAssembler;
import cn.zclabs.panova.modules.system.controller.vo.position.role.SysPositionRoleVO;
import cn.zclabs.panova.modules.system.domain.entity.SysPositionRole;
import cn.zclabs.panova.modules.system.domain.repository.SysPositionRoleRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysPositionRoleDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysPositionRoleMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * 岗位角色关联仓储实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@Repository
@RequiredArgsConstructor
public class SysPositionRoleRepositoryImpl implements SysPositionRoleRepository {

    private final SysPositionRoleMapper sysPositionRoleMapper;

    private final SysPositionRoleAssembler sysPositionRoleAssembler;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public List<SysPositionRole> findByPositionId(Long positionId) {
        LambdaQueryWrapper<SysPositionRoleDO> wrapper = byPositionIdWrapper(positionId);
        List<SysPositionRoleDO> dataObjects = sysPositionRoleMapper.selectList(wrapper);
        return sysPositionRoleAssembler.toEntityList(dataObjects);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public List<SysPositionRoleVO> findVOByPositionId(Long positionId) {
        LambdaQueryWrapper<SysPositionRoleDO> wrapper = byPositionIdWrapper(positionId);
        return sysPositionRoleMapper.selectList(wrapper).stream().map(sysPositionRoleAssembler::toVO).toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public void saveAll(List<SysPositionRole> positionRoles) {
        List<SysPositionRoleDO> dos = positionRoles.stream().map(sysPositionRoleAssembler::toDO).toList();
        sysPositionRoleMapper.insert(dos);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public void removeByPositionIds(Collection<Long> positionIds) {
        if (ObjectUtils.isEmpty(positionIds)) {
            return;
        }
        LambdaQueryWrapper<SysPositionRoleDO> wrapper = QueryConditions.lambda(SysPositionRoleDO.class)
            .inAlways(SysPositionRoleDO::getPositionId, positionIds).build();
        sysPositionRoleMapper.delete(wrapper);
    }

    @Override
    public List<Long> findPositionIdsByRoleIds(Collection<Long> roleIds) {
        if (ObjectUtils.isEmpty(roleIds)) {
            return List.of();
        }
        LambdaQueryWrapper<SysPositionRoleDO> wrapper = QueryConditions.lambda(SysPositionRoleDO.class)
            .select(SysPositionRoleDO::getPositionId)
            .inAlways(SysPositionRoleDO::getRoleId, roleIds)
            .build();
        return sysPositionRoleMapper.selectList(wrapper).stream()
            .map(SysPositionRoleDO::getPositionId)
            .distinct()
            .sorted()
            .toList();
    }

    @Override
    public void removeByRoleIds(Collection<Long> roleIds) {
        if (ObjectUtils.isEmpty(roleIds)) {
            return;
        }
        LambdaQueryWrapper<SysPositionRoleDO> wrapper = QueryConditions.lambda(SysPositionRoleDO.class)
            .inAlways(SysPositionRoleDO::getRoleId, roleIds)
            .build();
        sysPositionRoleMapper.delete(wrapper);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public void removeByPositionIdAndRoleIds(Long positionId, Collection<Long> roleIds) {
        if (ObjectUtils.isEmpty(roleIds)) {
            return;
        }
        sysPositionRoleMapper.delete(byPositionIdAndRoleIdsWrapper(positionId, roleIds));
    }

    /**
     * 构造岗位角色关系的岗位条件
     *
     * @param positionId 岗位 ID
     * @return {@link LambdaQueryWrapper} 岗位条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private LambdaQueryWrapper<SysPositionRoleDO> byPositionIdWrapper(Long positionId) {
        return QueryConditions.lambda(SysPositionRoleDO.class)
            .eqAlways(SysPositionRoleDO::getPositionId, positionId)
            .build();
    }

    /**
     * 构造指定岗位和角色集合的关系条件
     *
     * @param positionId 岗位 ID
     * @param roleIds    角色 ID 集合
     * @return {@link LambdaQueryWrapper} 关系条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private LambdaQueryWrapper<SysPositionRoleDO> byPositionIdAndRoleIdsWrapper(Long positionId,
                                                                                Collection<Long> roleIds) {
        return QueryConditions.lambda(SysPositionRoleDO.class).eqAlways(SysPositionRoleDO::getPositionId, positionId)
            .inAlways(SysPositionRoleDO::getRoleId, roleIds).build();
    }

}
