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

import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.scaffold.Assembler;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.IgnoreAuditFields;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.modules.system.api.enums.RecycleBinStatus;
import cn.zclabs.panova.modules.system.controller.vo.recyclebin.SysRecycleBinVO;
import cn.zclabs.panova.modules.system.domain.entity.SysRecycleBin;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysRecycleBinDO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.util.Map;

/**
 * 通用回收站转换器，负责 DO、Entity、VO 及摘要 JSONB 互转
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysRecycleBinAssembler extends Assembler<SysRecycleBin, SysRecycleBinVO, SysRecycleBinDO> {

    /**
     * 数据对象转领域实体
     *
     * @param dataObject 数据对象
     * @return {@link SysRecycleBin} 领域实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Override
    @Mapping(target = "workspaceType", source = "workspaceType", qualifiedByName = "toWorkspaceType")
    @Mapping(target = "status", source = "status", qualifiedByName = "toStatus")
    @Mapping(target = "snapshotSummary", source = "snapshotSummary", qualifiedByName = "toSummaryMap")
    SysRecycleBin toEntity(SysRecycleBinDO dataObject);

    /**
     * 领域实体转数据对象
     *
     * @param entity 领域实体
     * @return {@link SysRecycleBinDO} 数据对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Override
    @IgnoreAuditFields
    @Mapping(target = "workspaceType", source = "workspaceType", qualifiedByName = "fromWorkspaceType")
    @Mapping(target = "status", source = "status", qualifiedByName = "fromStatus")
    @Mapping(target = "snapshotSummary", source = "snapshotSummary", qualifiedByName = "toJson")
    SysRecycleBinDO toDO(SysRecycleBin entity);

    /**
     * 数据对象转展示视图；业务类型名称与处理器可用性由应用服务补充
     *
     * @param dataObject 数据对象
     * @return {@link SysRecycleBinVO} 展示视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Override
    @Mapping(target = "snapshotSummary", source = "snapshotSummary", qualifiedByName = "toSummaryMap")
    @Mapping(target = "bizTypeLabel", ignore = true)
    @Mapping(target = "handlerAvailable", ignore = true)
    SysRecycleBinVO toVO(SysRecycleBinDO dataObject);

    /**
     * 工作区码转枚举
     *
     * @param code 工作区协议值
     * @return {@link WorkspaceType} 工作区枚举
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Named("toWorkspaceType")
    default WorkspaceType toWorkspaceType(Integer code) {
        return WorkspaceType.of(code);
    }

    /**
     * 工作区枚举转协议值
     *
     * @param workspaceType 工作区枚举
     * @return {@link Integer} 协议值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Named("fromWorkspaceType")
    default Integer fromWorkspaceType(WorkspaceType workspaceType) {
        return workspaceType == null ? null : workspaceType.getCode();
    }

    /**
     * 状态码转枚举
     *
     * @param code 状态码
     * @return {@link RecycleBinStatus} 状态枚举
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Named("toStatus")
    default RecycleBinStatus toStatus(Integer code) {
        return RecycleBinStatus.of(code);
    }

    /**
     * 状态枚举转状态码
     *
     * @param status 状态枚举
     * @return {@link Integer} 状态码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Named("fromStatus")
    default Integer fromStatus(RecycleBinStatus status) {
        return status == null ? null : status.getCode();
    }

    /**
     * 摘要映射序列化为 JSON 文本
     *
     * @param summary 摘要映射
     * @return {@link String} JSON 文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Named("toJson")
    default String toJson(Map<String, Object> summary) {
        return JsonUtils.toJson(summary);
    }

    /**
     * JSON 文本反序列化为摘要映射
     *
     * @param json JSON 文本
     * @return {@link Map} 摘要映射，为空时返回空映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Named("toSummaryMap")
    default Map<String, Object> toSummaryMap(String json) {
        return JsonUtils.toObjectMap(json);
    }
}
