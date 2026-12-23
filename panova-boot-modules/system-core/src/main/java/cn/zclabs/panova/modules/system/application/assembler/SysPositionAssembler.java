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
import cn.zclabs.panova.modules.system.application.dto.position.SysPositionCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.position.SysPositionUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.position.SysPositionVO;
import cn.zclabs.panova.modules.system.domain.entity.SysPosition;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysPositionDO;
import org.mapstruct.Mapper;

/**
 * 岗位对象转换器（MapStruct）
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysPositionAssembler extends Assembler<SysPosition, SysPositionVO, SysPositionDO>,
    Assembler.Command<SysPosition, SysPositionCreateDTO, SysPositionUpdateDTO> {

    /**
     * Create请求对象 → 领域实体
     *
     * @param dto 创建请求对象
     * @return {@link SysPosition} 岗位领域实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    @IgnoreIdField
    @IgnoreAuditAndVersionFields
    SysPosition toCreateEntity(SysPositionCreateDTO dto);

    /**
     * Update请求对象 → 领域实体
     *
     * @param dto 更新请求对象
     * @return {@link SysPosition} 岗位领域实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    @IgnoreAuditFields
    SysPosition toUpdateEntity(SysPositionUpdateDTO dto);

    /**
     * 领域实体 → 返回对象
     *
     * @param entity 领域实体
     * @return {@link SysPositionVO} {@link SysPosition} 响应对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    SysPositionVO toVO(SysPosition entity);

    /**
     * 领域实体 → 数据对象
     *
     * @param entity 领域实体
     * @return {@link SysPositionDO} {@link SysPosition} 数据对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @IgnoreAuditFields
    @IgnoreDeletedField
    @IgnoreTenantField
    SysPositionDO toDO(SysPosition entity);
}
