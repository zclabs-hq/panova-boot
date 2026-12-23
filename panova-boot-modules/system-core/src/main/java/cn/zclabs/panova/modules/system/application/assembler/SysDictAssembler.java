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
import cn.zclabs.panova.modules.system.application.dto.dict.SysDictCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.dict.SysDictUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.dict.SysDictVO;
import cn.zclabs.panova.modules.system.domain.entity.SysDict;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysDictDO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * 字典对象转换器（MapStruct）
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysDictAssembler
    extends Assembler<SysDict, SysDictVO, SysDictDO>, Assembler.Command<SysDict, SysDictCreateDTO, SysDictUpdateDTO> {

    /**
     * Create请求对象 -> 领域实体
     *
     * @param dto 创建请求对象
     * @return {@link SysDict} 字典领域实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @IgnoreIdField
    @IgnoreAuditAndVersionFields
    @IgnoreTenantField
    @Override
    SysDict toCreateEntity(SysDictCreateDTO dto);

    /**
     * Update请求对象 -> 领域实体
     *
     * @param dto 更新请求对象
     * @return {@link SysDict} 字典领域实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @IgnoreAuditFields
    @IgnoreTenantField
    @Mapping(target = "code", ignore = true)
    @Mapping(target = "builtin", ignore = true)
    @Override
    SysDict toUpdateEntity(SysDictUpdateDTO dto);

    /**
     * 领域实体 -> 返回对象
     *
     * @param entity 领域实体
     * @return {@link SysDictVO} {@link SysDict} 响应对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    SysDictVO toVO(SysDict entity);

    /**
     * 领域实体 -> 数据对象
     *
     * @param entity 领域实体
     * @return {@link SysDictDO} {@link SysDict} 数据对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Override
    @IgnoreAuditFields
    @IgnoreDeletedField
    @IgnoreTenantField
    SysDictDO toDO(SysDict entity);
}
