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
import cn.zclabs.panova.plugins.log.storage.api.dto.ExceptionLogEventDTO;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogExceptionDTO;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogExceptionGroupDTO;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.dataobject.LogExceptionDO;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.dataobject.LogExceptionGroupDO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.factory.Mappers;

/**
 * 异常日志的持久化字段映射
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
public interface PostgresLogExceptionAssembler {

    /**
     * 插件内部使用的普通转换器实例
     */
    PostgresLogExceptionAssembler INSTANCE = Mappers.getMapper(PostgresLogExceptionAssembler.class);

    /**
     * 异常日志事件转持久化对象，公共信息保留采集时的值
     *
     * @param event 日志事件
     * @return {@link LogExceptionDO} 持久化对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    @Mapping(target = ".", source = "header")
    @Mapping(target = "context", expression = "java(JsonUtils.toJson(event.context(), \"{}\"))")
    LogExceptionDO toExceptionDO(ExceptionLogEventDTO event);

    /**
     * 异常日志；{@code dataObject} 为 null 时返回 null
     *
     * @param dataObject 数据对象，允许 null
     * @return {@link LogExceptionDTO} 存储记录；入参 null 则为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    LogExceptionDTO toExceptionRecord(LogExceptionDO dataObject);

    /**
     * 异常聚合；{@code dataObject} 为 null 时返回 null
     *
     * @param dataObject 聚合读模型，允许 null
     * @return {@link LogExceptionGroupDTO} 存储记录；入参 null 则为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    LogExceptionGroupDTO toExceptionGroupRecord(LogExceptionGroupDO dataObject);
}
