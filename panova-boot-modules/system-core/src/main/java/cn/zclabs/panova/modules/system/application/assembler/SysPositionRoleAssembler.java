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
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.IgnoreAuditAndVersionFields;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.IgnoreDeletedField;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.IgnoreTenantField;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.modules.system.controller.vo.position.role.SysPositionRoleVO;
import cn.zclabs.panova.modules.system.domain.entity.SysPositionRole;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysPositionRoleDO;
import org.mapstruct.Mapper;

/**
 * 岗位角色关联对象转换器（MapStruct）
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysPositionRoleAssembler extends Assembler<SysPositionRole, SysPositionRoleVO, SysPositionRoleDO> {

    /**
     * 领域实体 → 数据对象
     *
     * @param entity 领域实体
     * @return {@link SysPositionRoleDO} 数据对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    @IgnoreAuditAndVersionFields
    @IgnoreDeletedField
    @IgnoreTenantField
    SysPositionRoleDO toDO(SysPositionRole entity);
}
