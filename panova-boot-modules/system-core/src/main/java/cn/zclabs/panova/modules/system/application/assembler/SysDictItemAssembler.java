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
import cn.zclabs.panova.modules.system.api.dict.dto.DictItemDTO;
import cn.zclabs.panova.modules.system.application.dto.dict.item.SysDictItemCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.dict.item.SysDictItemUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.dict.item.SysDictItemVO;
import cn.zclabs.panova.modules.system.domain.entity.SysDictItem;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysDictItemDO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

/**
 * 字典项对象转换器（MapStruct）
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysDictItemAssembler extends Assembler<SysDictItem, SysDictItemVO, SysDictItemDO>,
    Assembler.Command<SysDictItem, SysDictItemCreateDTO, SysDictItemUpdateDTO> {

    /**
     * Create请求对象 -> 领域实体
     *
     * @param dto 创建请求对象
     * @return {@link SysDictItem} 字典项领域实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @IgnoreIdField
    @IgnoreAuditAndVersionFields
    @Mapping(target = "dictCode", ignore = true)
    @Override
    SysDictItem toCreateEntity(SysDictItemCreateDTO dto);

    /**
     * Update请求对象 -> 领域实体
     *
     * @param dto 更新请求对象
     * @return {@link SysDictItem} 字典项领域实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @IgnoreAuditFields
    @Mapping(target = "dictId", ignore = true)
    @Mapping(target = "dictCode", ignore = true)
    @Mapping(target = "builtin", ignore = true)
    @Override
    SysDictItem toUpdateEntity(SysDictItemUpdateDTO dto);

    /**
     * 领域实体 -> 返回对象
     *
     * @param entity 领域实体
     * @return {@link SysDictItemVO} {@link SysDictItem} 响应对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Mapping(target = "tenantId", ignore = true)
    SysDictItemVO toVO(SysDictItem entity);

    /**
     * 领域实体 -> 数据对象
     *
     * @param entity 领域实体
     * @return {@link SysDictItemDO} {@link SysDictItem} 数据对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Override
    @IgnoreAuditFields
    @IgnoreDeletedField
    @IgnoreTenantField
    SysDictItemDO toDO(SysDictItem entity);

    /**
     * 领域实体 -> 提供给其他模块的字典项对象
     *
     * @param entity 领域实体
     * @return {@link DictItemDTO} 对外 请求对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    DictItemDTO toApiDto(SysDictItem entity);

    /**
     * 领域实体列表 -> 对外 请求对象 列表
     *
     * @param entities 领域实体列表
     * @return {@link List} 对外 请求对象 列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    List<DictItemDTO> toApiDtoList(List<SysDictItem> entities);

    /**
     * 返回对象 -> 提供给其他模块的字典项对象
     *
     * @param vo 响应对象
     * @return {@link DictItemDTO} 对外 请求对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    DictItemDTO toApiDto(SysDictItemVO vo);

}
