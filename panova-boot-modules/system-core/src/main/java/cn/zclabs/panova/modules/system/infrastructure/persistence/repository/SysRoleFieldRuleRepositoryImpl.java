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
import cn.zclabs.panova.modules.system.application.assembler.SysRoleFieldRuleAssembler;
import cn.zclabs.panova.modules.system.controller.vo.role.SysRoleFieldRuleVO;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleFieldRule;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleFieldRuleRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysRoleFieldRuleDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysRoleFieldRuleMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 角色字段权限规则仓储实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Repository
@RequiredArgsConstructor
public class SysRoleFieldRuleRepositoryImpl implements SysRoleFieldRuleRepository {

    private final SysRoleFieldRuleMapper sysRoleFieldRuleMapper;

    private final SysRoleFieldRuleAssembler sysRoleFieldRuleAssembler;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Override
    public List<SysRoleFieldRule> findByRoleId(Long roleId) {
        if (roleId == null) {
            return List.of();
        }
        LambdaQueryWrapper<SysRoleFieldRuleDO> wrapper = QueryConditions.lambda(SysRoleFieldRuleDO.class)
            .eqAlways(SysRoleFieldRuleDO::getRoleId, roleId)
            .build();
        return sysRoleFieldRuleAssembler.toEntityList(sysRoleFieldRuleMapper.selectList(wrapper));
    }

    @Override
    public List<SysRoleFieldRule> findByResourceFields(Map<String, Set<String>> keysByResource) {
        if (ObjectUtils.isEmpty(keysByResource)) {
            return List.of();
        }
        LambdaQueryWrapper<SysRoleFieldRuleDO> wrapper = QueryConditions.lambda(SysRoleFieldRuleDO.class)
            .select(SysRoleFieldRuleDO::getResourceCode, SysRoleFieldRuleDO::getFieldKey, SysRoleFieldRuleDO::getRoleId)
            .and(group -> keysByResource.forEach((resource, keys) -> group.or(pair -> pair
                .eqAlways(SysRoleFieldRuleDO::getResourceCode, resource)
                .inAlways(SysRoleFieldRuleDO::getFieldKey, keys))))
            .build();
        return sysRoleFieldRuleAssembler.toEntityList(sysRoleFieldRuleMapper.selectList(wrapper));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Override
    public List<SysRoleFieldRuleVO> findVOByRoleId(Long roleId) {
        if (roleId == null) {
            return List.of();
        }
        LambdaQueryWrapper<SysRoleFieldRuleDO> wrapper = QueryConditions.lambda(SysRoleFieldRuleDO.class)
            .eqAlways(SysRoleFieldRuleDO::getRoleId, roleId)
            .orderByAsc(SysRoleFieldRuleDO::getResourceCode)
            .orderByAsc(SysRoleFieldRuleDO::getFieldKey)
            .build();
        return sysRoleFieldRuleAssembler.toVOList(sysRoleFieldRuleMapper.selectList(wrapper));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Override
    public List<SysRoleFieldRule> findByRoleIds(Collection<Long> roleIds) {
        if (ObjectUtils.isEmpty(roleIds)) {
            return List.of();
        }
        LambdaQueryWrapper<SysRoleFieldRuleDO> wrapper = QueryConditions.lambda(SysRoleFieldRuleDO.class)
            .inAlways(SysRoleFieldRuleDO::getRoleId, roleIds)
            .build();
        return sysRoleFieldRuleAssembler.toEntityList(sysRoleFieldRuleMapper.selectList(wrapper));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Override
    public List<SysRoleFieldRule> findByRoleIdsAndResource(Collection<Long> roleIds, String resourceCode) {
        if (ObjectUtils.isEmpty(roleIds) || StringUtils.isBlank(resourceCode)) {
            return List.of();
        }
        LambdaQueryWrapper<SysRoleFieldRuleDO> wrapper = QueryConditions.lambda(SysRoleFieldRuleDO.class)
            .inAlways(SysRoleFieldRuleDO::getRoleId, roleIds)
            .eqAlways(SysRoleFieldRuleDO::getResourceCode, resourceCode)
            .build();
        return sysRoleFieldRuleAssembler.toEntityList(sysRoleFieldRuleMapper.selectList(wrapper));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Override
    public void saveAll(List<SysRoleFieldRule> rules) {
        if (ObjectUtils.isEmpty(rules)) {
            return;
        }
        List<SysRoleFieldRuleDO> rows = rules.stream().map(sysRoleFieldRuleAssembler::toDO).toList();
        sysRoleFieldRuleMapper.insert(rows);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Override
    public void removeByRoleId(Long roleId) {
        if (roleId == null) {
            return;
        }
        LambdaQueryWrapper<SysRoleFieldRuleDO> wrapper = QueryConditions.lambda(SysRoleFieldRuleDO.class)
            .eqAlways(SysRoleFieldRuleDO::getRoleId, roleId)
            .build();
        sysRoleFieldRuleMapper.delete(wrapper);
    }

    @Override
    public int removeByIds(Collection<Long> ids) {
        if (ObjectUtils.isEmpty(ids)) {
            return 0;
        }
        LambdaQueryWrapper<SysRoleFieldRuleDO> wrapper = QueryConditions.lambda(SysRoleFieldRuleDO.class)
            .inAlways(SysRoleFieldRuleDO::getId, ids)
            .build();
        return sysRoleFieldRuleMapper.delete(wrapper);
    }

    @Override
    public void removeByRoleIds(Collection<Long> roleIds) {
        if (ObjectUtils.isEmpty(roleIds)) {
            return;
        }
        LambdaQueryWrapper<SysRoleFieldRuleDO> wrapper = QueryConditions.lambda(SysRoleFieldRuleDO.class)
            .inAlways(SysRoleFieldRuleDO::getRoleId, roleIds)
            .build();
        sysRoleFieldRuleMapper.delete(wrapper);
    }
}
