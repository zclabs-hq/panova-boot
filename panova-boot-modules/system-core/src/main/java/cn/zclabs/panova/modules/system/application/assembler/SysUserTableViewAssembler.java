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

import cn.zclabs.panova.common.filter.FilterViewType;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.IgnoreAuditFields;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.IgnoreDeletedField;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.modules.system.application.dto.user.view.SysUserTableViewConfigDTO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserTableViewVO;
import cn.zclabs.panova.modules.system.domain.entity.SysUserTableView;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysUserTableViewDO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

/**
 * 用户表格视图的领域对象与持久化对象转换器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-21
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysUserTableViewAssembler {

    /**
     * 把持久化对象转换为领域实体
     *
     * @param dataObject 持久化对象
     * @return {@link SysUserTableView} 用户表格视图实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-21
     */
    SysUserTableView toEntity(SysUserTableViewDO dataObject);

    /**
     * 把持久化对象列表转换为领域实体列表
     *
     * @param dataObjects 持久化对象列表
     * @return {@link List} 用户表格视图实体列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-21
     */
    List<SysUserTableView> toEntityList(List<SysUserTableViewDO> dataObjects);

    /**
     * 把领域实体转换为持久化对象
     *
     * @param entity 用户表格视图实体
     * @return {@link SysUserTableViewDO} 持久化对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-21
     */
    @IgnoreAuditFields
    @IgnoreDeletedField
    SysUserTableViewDO toDO(SysUserTableView entity);

    /**
     * 把领域实体转换为前端视图结果
     *
     * @param entity        用户表格视图实体
     * @param viewType      已解析视图类型
     * @param viewConfig    已解析配置，解析失败时为 {@code null}
     * @param compatible    是否与当前能力兼容
     * @param invalidReason 不兼容原因
     * @return {@link SysUserTableViewVO} 用户表格视图结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-21
     */
    @Mapping(target = "viewType", source = "viewType")
    @Mapping(target = "viewConfig", source = "viewConfig")
    @Mapping(target = "compatible", source = "compatible")
    @Mapping(target = "invalidReason", source = "invalidReason")
    SysUserTableViewVO toVO(SysUserTableView entity, FilterViewType viewType, SysUserTableViewConfigDTO viewConfig, boolean compatible, String invalidReason);
}
