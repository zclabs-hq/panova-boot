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
import cn.zclabs.panova.modules.system.application.dto.dept.SysDeptCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.dept.SysDeptUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.dept.SysDeptTreeVO;
import cn.zclabs.panova.modules.system.controller.vo.dept.SysDeptVO;
import cn.zclabs.panova.modules.system.domain.entity.SysDept;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysDeptDO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * 部门对象转换器（MapStruct）
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysDeptAssembler
    extends Assembler<SysDept, SysDeptVO, SysDeptDO>, Assembler.Command<SysDept, SysDeptCreateDTO, SysDeptUpdateDTO> {

    /**
     * Create请求对象 → 领域实体
     *
     * @param dto 创建请求对象
     * @return {@link SysDept} 部门领域实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @IgnoreIdField
    @IgnoreAuditAndVersionFields
    @Override
    SysDept toCreateEntity(SysDeptCreateDTO dto);

    /**
     * Update请求对象 → 领域实体
     *
     * @param dto 更新请求对象
     * @return {@link SysDept} 部门领域实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @IgnoreAuditFields
    @Override
    SysDept toUpdateEntity(SysDeptUpdateDTO dto);

    /**
     * 领域实体 → 返回对象
     *
     * @param entity 领域实体
     * @return {@link SysDeptVO} {@link SysDept} 响应对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    SysDeptVO toVO(SysDept entity);

    /**
     * 数据对象 → 树节点 返回对象
     *
     * @param dataObject 数据对象
     * @return {@link SysDeptTreeVO} 部门树节点
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Mapping(target = "children", ignore = true)
    SysDeptTreeVO toTreeVO(SysDeptDO dataObject);

    /**
     * 领域实体 → 数据对象
     *
     * @param entity 领域实体
     * @return {@link SysDeptDO} {@link SysDept} 数据对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    @IgnoreAuditFields
    @IgnoreDeletedField
    @IgnoreTenantField
    SysDeptDO toDO(SysDept entity);
}
