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

import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.infrastructure.persistence.mybatis.UpdateConditions;
import cn.zclabs.panova.modules.system.application.assembler.SysCodeRuleAssembler;
import cn.zclabs.panova.modules.system.domain.entity.SysCodeRule;
import cn.zclabs.panova.modules.system.domain.repository.SysCodeRuleRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysCodeRuleDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysCodeRuleMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 编码规则仓储实现
 * <p>
 * 规则表排除统一租户条件，租户要读平台规则，所以每个方法显式限定工作区，租户 ID 由应用服务确定
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */
@Repository
@RequiredArgsConstructor
public class SysCodeRuleRepositoryImpl implements SysCodeRuleRepository {

    private final SysCodeRuleMapper sysCodeRuleMapper;

    private final SysCodeRuleAssembler sysCodeRuleAssembler;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-22
     */
    @Override
    public SysCodeRule findById(Long tenantId, Long id) {
        LambdaQueryWrapper<SysCodeRuleDO> wrapper = workspaceConditions(tenantId)
            .eqAlways(SysCodeRuleDO::getId, id)
            .build();
        return sysCodeRuleAssembler.toEntity(sysCodeRuleMapper.selectOne(wrapper));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Override
    public SysCodeRule findByRuleCode(Long tenantId, String ruleCode) {
        LambdaQueryWrapper<SysCodeRuleDO> wrapper = workspaceConditions(tenantId)
            .eqAlways(SysCodeRuleDO::getRuleCode, ruleCode)
            .build();
        return sysCodeRuleAssembler.toEntity(sysCodeRuleMapper.selectOne(wrapper));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Override
    public List<SysCodeRule> findAllByTenant(Long tenantId) {
        LambdaQueryWrapper<SysCodeRuleDO> wrapper = workspaceConditions(tenantId)
            .build()
            .orderByAsc(SysCodeRuleDO::getRuleCode);
        return sysCodeRuleMapper.selectList(wrapper).stream().map(sysCodeRuleAssembler::toEntity).toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Override
    public void save(SysCodeRule rule) {
        SysCodeRuleDO dataObject = sysCodeRuleAssembler.toDO(rule);
        sysCodeRuleMapper.insert(dataObject);
        rule.setId(dataObject.getId());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Override
    public boolean update(SysCodeRule rule) {
        return sysCodeRuleMapper.updateById(sysCodeRuleAssembler.toDO(rule)) > 0;
    }

    @Override
    public boolean removeByIdAndVersion(Long tenantId, Long id, Integer expectedVersion) {
        LambdaUpdateWrapper<SysCodeRuleDO> wrapper = UpdateConditions.lambda(SysCodeRuleDO.class)
            .eq(SysCodeRuleDO::getId, id)
            .eq(SysCodeRuleDO::getVersion, expectedVersion)
            .eq(SysCodeRuleDO::getDeleted, FlagUtils.toValue(false))
            .workspace(SysCodeRuleDO::getTenantId, tenantId)
            .set(SysCodeRuleDO::getDeleted, FlagUtils.toValue(true))
            .setSql("version = version + 1")
            .setUpdateAudit()
            .build();
        return sysCodeRuleMapper.update(null, wrapper) == 1;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Override
    public int removeAllTenantRules(String ruleCode) {
        LambdaQueryWrapper<SysCodeRuleDO> wrapper = QueryConditions.lambda(SysCodeRuleDO.class)
            .eqAlways(SysCodeRuleDO::getRuleCode, ruleCode)
            .build()
            .isNotNull(SysCodeRuleDO::getTenantId);
        return sysCodeRuleMapper.delete(wrapper);
    }

    /**
     * 限定工作区，平台匹配 tenant_id 为空，租户匹配指定租户 ID
     *
     * @param tenantId 租户 ID，平台为 {@code null}
     * @return {@link QueryConditions} 已带工作区条件的查询构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private QueryConditions<SysCodeRuleDO> workspaceConditions(Long tenantId) {
        QueryConditions<SysCodeRuleDO> conditions = QueryConditions.lambda(SysCodeRuleDO.class);
        if (tenantId == null) {
            return conditions.isNull(SysCodeRuleDO::getTenantId);
        }
        return conditions.eqAlways(SysCodeRuleDO::getTenantId, tenantId);
    }
}
