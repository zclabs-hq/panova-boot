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
import cn.zclabs.panova.modules.system.application.dto.role.SysRoleCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.role.SysRoleUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.role.SysRoleVO;
import cn.zclabs.panova.modules.system.domain.entity.SysRole;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysRoleDO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * 角色对象转换器（MapStruct）
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysRoleAssembler
    extends Assembler<SysRole, SysRoleVO, SysRoleDO>, Assembler.Command<SysRole, SysRoleCreateDTO, SysRoleUpdateDTO> {

    /**
     * Create请求对象 → 领域实体
     *
     * @param dto 创建请求对象
     * @return {@link SysRole} 角色领域实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @IgnoreIdField
    @IgnoreAuditAndVersionFields
    @Mapping(target = "builtin", ignore = true)
    @Override
    SysRole toCreateEntity(SysRoleCreateDTO dto);

    /**
     * Update请求对象 → 领域实体
     *
     * @param dto 更新请求对象
     * @return {@link SysRole} 角色领域实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @IgnoreAuditFields
    @Mapping(target = "builtin", ignore = true)
    @Override
    SysRole toUpdateEntity(SysRoleUpdateDTO dto);

    /**
     * 领域实体 → 返回对象
     *
     * @param entity 领域实体
     * @return {@link SysRoleVO} {@link SysRole} 响应对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    SysRoleVO toVO(SysRole entity);

    /**
     * 领域实体 → 数据对象
     *
     * @param entity 领域实体
     * @return {@link SysRoleDO} {@link SysRole} 数据对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    @IgnoreAuditFields
    @IgnoreDeletedField
    @IgnoreTenantField
    SysRoleDO toDO(SysRole entity);
}
