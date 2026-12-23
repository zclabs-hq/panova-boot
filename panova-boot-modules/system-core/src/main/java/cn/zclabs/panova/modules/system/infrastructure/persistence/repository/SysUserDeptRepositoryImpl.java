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
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.modules.system.application.assembler.SysUserDeptAssembler;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserContextVO;
import cn.zclabs.panova.modules.system.controller.vo.user.dept.SysUserDeptVO;
import cn.zclabs.panova.modules.system.domain.entity.SysUserDept;
import cn.zclabs.panova.modules.system.domain.repository.SysUserDeptRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysUserDeptDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysUserDeptMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 用户部门关联仓储实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Repository
@RequiredArgsConstructor
public class SysUserDeptRepositoryImpl implements SysUserDeptRepository {

    private final SysUserDeptMapper sysUserDeptMapper;

    private final SysUserDeptAssembler sysUserDeptAssembler;

    @Override
    public List<SysUserDeptVO> findSnapshotRowsByUserId(Long userId) {
        return sysUserDeptMapper.selectSnapshotRowsByUserId(UserContextHolder.tenantId(), userId);
    }

    @Override
    public List<SysUserContextVO.DeptSummary> findContextSummariesByUserId(Long userId) {
        return sysUserDeptMapper.selectContextSummariesByUserId(UserContextHolder.tenantId(), userId);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public void saveAll(List<SysUserDept> userDepartments) {
        List<SysUserDeptDO> dos = userDepartments.stream().map(sysUserDeptAssembler::toDO).toList();
        sysUserDeptMapper.insert(dos);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public void removeByUserId(Long userId) {
        sysUserDeptMapper.delete(byUserIdWrapper(userId));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public List<Long> findUserIdsByDeptIds(Collection<Long> deptIds) {
        if (ObjectUtils.isEmpty(deptIds)) {
            return List.of();
        }
        LambdaQueryWrapper<SysUserDeptDO> wrapper = QueryConditions.lambda(SysUserDeptDO.class)
            .inAlways(SysUserDeptDO::getDeptId, deptIds)
            .orderByAsc(SysUserDeptDO::getUserId)
            .build();
        return sysUserDeptMapper.selectList(wrapper).stream().map(SysUserDeptDO::getUserId).distinct().toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public List<SysUserDeptVO> findPrimaryRowsByUserIds(Long tenantId, Collection<Long> userIds) {
        if (ObjectUtils.isEmpty(userIds)) {
            return List.of();
        }
        return sysUserDeptMapper.selectPrimaryRowsByUserIds(tenantId, userIds);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public List<SysUserDeptVO> findLeaderRowsByUserIds(Long tenantId, Collection<Long> userIds) {
        if (ObjectUtils.isEmpty(userIds)) {
            return List.of();
        }
        return sysUserDeptMapper.selectLeaderRowsByUserIds(tenantId, userIds);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public List<SysUserDeptVO> findLeaderLinksByDeptId(Long tenantId, Long deptId) {
        return sysUserDeptMapper.selectLeaderLinksByDeptId(tenantId, deptId);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public Map<Long, List<Long>> findPrincipalUserIdsByDeptIds(Long tenantId, Collection<Long> deptIds) {
        if (ObjectUtils.isEmpty(deptIds)) {
            return Map.of();
        }
        return sysUserDeptMapper.selectPrincipalRowsByDeptIds(tenantId, deptIds).stream()
            .collect(Collectors.groupingBy(SysUserDeptVO::getDeptId,
                Collectors.mapping(SysUserDeptVO::getUserId, Collectors.toList())));
    }

    /**
     * 构造用户部门关系的用户条件
     *
     * @param userId 用户 ID
     * @return {@link LambdaQueryWrapper} 用户条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private LambdaQueryWrapper<SysUserDeptDO> byUserIdWrapper(Long userId) {
        return QueryConditions.lambda(SysUserDeptDO.class)
            .eqAlways(SysUserDeptDO::getUserId, userId)
            .workspace(SysUserDeptDO::getTenantId, UserContextHolder.tenantId())
            .build();
    }

}
