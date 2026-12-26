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
import cn.zclabs.panova.modules.system.controller.vo.user.dept.SysUserDeptVO;
import cn.zclabs.panova.modules.system.domain.entity.SysUserDept;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysUserDeptDO;
import org.mapstruct.Ignored;
import org.mapstruct.Mapper;

/**
 * 用户部门关联对象转换器（MapStruct）；读路径返回带部门名称的 VO，
 * 由 {@code SysUserDeptMapper.selectSnapshotRowsByUserId} 通过 JOIN 一次取齐
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysUserDeptAssembler extends Assembler<SysUserDept, SysUserDeptVO, SysUserDeptDO> {

    /**
     * DO 转 VO：只为满足 {@link Assembler} 接口；部门名称由 JOIN 填入，此处没有来源，所以忽略 {@code deptName}
     *
     * @param dataObject 数据对象
     * @return {@link SysUserDeptVO} 视图对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    @Ignored(targets = "deptName")
    SysUserDeptVO toVO(SysUserDeptDO dataObject);

    /**
     * 领域实体 → 数据对象
     *
     * @param entity 领域实体
     * @return {@link SysUserDeptDO} 数据对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    @IgnoreAuditAndVersionFields
    @IgnoreDeletedField
    @IgnoreTenantField
    SysUserDeptDO toDO(SysUserDept entity);
}
