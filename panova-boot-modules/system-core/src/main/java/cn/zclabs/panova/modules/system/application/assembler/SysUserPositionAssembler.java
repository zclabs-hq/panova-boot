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
import cn.zclabs.panova.modules.system.controller.vo.user.position.SysUserPositionVO;
import cn.zclabs.panova.modules.system.domain.entity.SysUserPosition;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysUserPositionDO;
import org.mapstruct.Ignored;
import org.mapstruct.Mapper;

/**
 * 用户岗位关联对象转换器（MapStruct）；读路径返回带岗位和部门名称的 VO，
 * 由 {@code SysUserPositionMapper.selectVOListByUserId} 通过 LEFT JOIN 一次取齐
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysUserPositionAssembler extends Assembler<SysUserPosition, SysUserPositionVO, SysUserPositionDO> {

    /**
     * DO 转 VO：只为满足 {@link Assembler} 接口；岗位和部门名称由 JOIN 填入，此处没有来源，所以忽略这两个字段
     *
     * @param dataObject 数据对象
     * @return {@link SysUserPositionVO} 视图对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    @Ignored(targets = {"positionName", "deptName"})
    SysUserPositionVO toVO(SysUserPositionDO dataObject);

    /**
     * 领域实体 → 数据对象
     *
     * @param entity 领域实体
     * @return {@link SysUserPositionDO} 数据对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    @IgnoreAuditAndVersionFields
    @IgnoreDeletedField
    @IgnoreTenantField
    SysUserPositionDO toDO(SysUserPosition entity);
}
