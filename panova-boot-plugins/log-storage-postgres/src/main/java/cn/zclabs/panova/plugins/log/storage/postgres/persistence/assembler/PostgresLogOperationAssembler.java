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

package cn.zclabs.panova.plugins.log.storage.postgres.persistence.assembler;

import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogOperationDTO;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogOperationTimelineDTO;
import cn.zclabs.panova.plugins.log.storage.api.dto.OperationLogEventDTO;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.dataobject.LogOperationDO;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.dataobject.LogOperationTimelineDO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.factory.Mappers;

/**
 * 操作日志的持久化字段映射
 * <p>
 * 显式覆盖共享配置的 SPRING 模型，保持插件普通实例；局部抑制 IDEA 的默认参数冗余提示
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-17
 */
@SuppressWarnings("DefaultAnnotationParam")
@Mapper(
    config = MapStructConfiguration.class,
    componentModel = MappingConstants.ComponentModel.DEFAULT,
    imports = JsonUtils.class
)
public interface PostgresLogOperationAssembler {

    /**
     * 插件内部使用的普通转换器实例
     */
    PostgresLogOperationAssembler INSTANCE = Mappers.getMapper(PostgresLogOperationAssembler.class);

    /**
     * 操作日志事件转持久化对象，公共信息保留采集时的值
     *
     * @param event 日志事件
     * @return {@link LogOperationDO} 持久化对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    @Mapping(target = ".", source = "header")
    @Mapping(target = "extra", expression = "java(JsonUtils.toJson(event.extra(), \"{}\"))")
    @Mapping(target = "context", expression = "java(JsonUtils.toJson(event.context(), \"{}\"))")
    LogOperationDO toOperationDO(OperationLogEventDTO event);

    /**
     * 操作日志；{@code dataObject} 为 null 时返回 null
     *
     * @param dataObject 数据对象，允许 null
     * @return {@link LogOperationDTO} 存储记录；入参 null 则为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    LogOperationDTO toOperationRecord(LogOperationDO dataObject);

    /**
     * 单据时间线结果行；{@code row} 为 null 时返回 null
     *
     * @param row 结果行，允许 null
     * @return {@link LogOperationTimelineDTO} 存储记录；入参 null 则为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    LogOperationTimelineDTO toTimelineRecord(LogOperationTimelineDO row);
}
