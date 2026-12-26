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
import cn.zclabs.panova.modules.system.controller.vo.dept.position.SysDeptPositionVO;
import cn.zclabs.panova.modules.system.controller.vo.position.SysPositionVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserContextVO;
import cn.zclabs.panova.modules.system.domain.entity.SysDeptPosition;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysDeptPositionDO;
import org.mapstruct.Mapper;

/**
 * 部门岗位关联对象转换器（MapStruct）
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysDeptPositionAssembler extends Assembler<SysDeptPosition, SysDeptPositionVO, SysDeptPositionDO> {

    /**
     * 领域实体 → 数据对象
     *
     * @param entity 领域实体
     * @return {@link SysDeptPositionDO} 数据对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    @IgnoreAuditAndVersionFields
    @IgnoreDeletedField
    @IgnoreTenantField
    SysDeptPositionDO toDO(SysDeptPosition entity);

    /**
     * 岗位转部门下的岗位选项，带部门和所属组织
     *
     * @param position 岗位
     * @param orgId    部门所属组织 ID
     * @param deptId   部门 ID
     * @return {@link SysUserContextVO.PositionOption} 岗位选项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    SysUserContextVO.PositionOption toPositionOption(SysPositionVO position, Long orgId, Long deptId);
}
