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

package cn.zclabs.panova.modules.system.application.assembler;

import cn.zclabs.panova.infrastructure.scaffold.Assembler;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.*;
import cn.zclabs.panova.modules.system.controller.vo.role.SysRoleFieldRuleVO;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleFieldRule;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysRoleFieldRuleDO;
import org.mapstruct.Mapper;

/**
 * 角色字段权限规则转换器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysRoleFieldRuleAssembler extends Assembler<SysRoleFieldRule, SysRoleFieldRuleVO, SysRoleFieldRuleDO> {

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @IgnoreIdField
    @IgnoreTenantField
    @IgnoreDeletedField
    @IgnoreAuditAndVersionFields
    @Override
    SysRoleFieldRuleDO toDO(SysRoleFieldRule entity);
}
