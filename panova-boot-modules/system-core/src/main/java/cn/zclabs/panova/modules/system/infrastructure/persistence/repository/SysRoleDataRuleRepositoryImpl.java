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
import cn.zclabs.panova.modules.system.application.assembler.SysRoleDataRuleAssembler;
import cn.zclabs.panova.modules.system.controller.vo.role.SysRoleDataRuleVO;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleDataRule;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleDataRuleRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysRoleDataRuleDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysRoleDataRuleMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * 角色数据规则仓储实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@Repository
@RequiredArgsConstructor
public class SysRoleDataRuleRepositoryImpl implements SysRoleDataRuleRepository {

    private final SysRoleDataRuleMapper sysRoleDataRuleMapper;

    private final SysRoleDataRuleAssembler sysRoleDataRuleAssembler;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public List<SysRoleDataRule> findByRoleId(Long roleId) {
        if (roleId == null) {
            return List.of();
        }
        LambdaQueryWrapper<SysRoleDataRuleDO> wrapper = QueryConditions.lambda(SysRoleDataRuleDO.class)
            .eqAlways(SysRoleDataRuleDO::getRoleId, roleId)
            .build();
        return sysRoleDataRuleAssembler.toEntityList(sysRoleDataRuleMapper.selectList(wrapper));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public List<SysRoleDataRule> findByRoleIds(Collection<Long> roleIds) {
        if (ObjectUtils.isEmpty(roleIds)) {
            return List.of();
        }
        LambdaQueryWrapper<SysRoleDataRuleDO> wrapper = QueryConditions.lambda(SysRoleDataRuleDO.class)
            .inAlways(SysRoleDataRuleDO::getRoleId, roleIds)
            .build();
        return sysRoleDataRuleAssembler.toEntityList(sysRoleDataRuleMapper.selectList(wrapper));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public List<SysRoleDataRuleVO> findVOByRoleId(Long roleId) {
        if (roleId == null) {
            return List.of();
        }
        LambdaQueryWrapper<SysRoleDataRuleDO> wrapper = QueryConditions.lambda(SysRoleDataRuleDO.class)
            .eqAlways(SysRoleDataRuleDO::getRoleId, roleId)
            .build();
        return sysRoleDataRuleAssembler.toVOList(sysRoleDataRuleMapper.selectList(wrapper));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public List<SysRoleDataRule> findByRoleIdsAndResource(Collection<Long> roleIds, String resourceCode, String action) {
        if (ObjectUtils.isEmpty(roleIds) || StringUtils.isBlank(resourceCode) || StringUtils.isBlank(action)) {
            return List.of();
        }
        LambdaQueryWrapper<SysRoleDataRuleDO> wrapper = QueryConditions.lambda(SysRoleDataRuleDO.class)
            .inAlways(SysRoleDataRuleDO::getRoleId, roleIds)
            .eqAlways(SysRoleDataRuleDO::getResourceCode, resourceCode)
            .eqAlways(SysRoleDataRuleDO::getAction, action)
            .build();
        return sysRoleDataRuleAssembler.toEntityList(sysRoleDataRuleMapper.selectList(wrapper));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public void saveAll(List<SysRoleDataRule> rules) {
        if (ObjectUtils.isEmpty(rules)) {
            return;
        }
        List<SysRoleDataRuleDO> rows = rules.stream().map(sysRoleDataRuleAssembler::toDO).toList();
        sysRoleDataRuleMapper.insert(rows);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public void removeByRoleId(Long roleId) {
        if (roleId == null) {
            return;
        }
        LambdaQueryWrapper<SysRoleDataRuleDO> wrapper = QueryConditions.lambda(SysRoleDataRuleDO.class)
            .eqAlways(SysRoleDataRuleDO::getRoleId, roleId)
            .build();
        sysRoleDataRuleMapper.delete(wrapper);
    }

    @Override
    public void removeByRoleIds(Collection<Long> roleIds) {
        if (ObjectUtils.isEmpty(roleIds)) {
            return;
        }
        LambdaQueryWrapper<SysRoleDataRuleDO> wrapper = QueryConditions.lambda(SysRoleDataRuleDO.class)
            .inAlways(SysRoleDataRuleDO::getRoleId, roleIds)
            .build();
        sysRoleDataRuleMapper.delete(wrapper);
    }
}
