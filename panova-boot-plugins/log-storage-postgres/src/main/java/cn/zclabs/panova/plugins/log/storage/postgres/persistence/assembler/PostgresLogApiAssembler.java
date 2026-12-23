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
import cn.zclabs.panova.plugins.log.storage.api.dto.ApiLogEventDTO;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogApiDTO;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.dataobject.LogApiDO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.factory.Mappers;

/**
 * 接口日志的持久化字段映射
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
public interface PostgresLogApiAssembler {

    /**
     * 插件内部使用的普通转换器实例
     */
    PostgresLogApiAssembler INSTANCE = Mappers.getMapper(PostgresLogApiAssembler.class);

    /**
     * 接口日志事件转持久化对象，公共信息保留采集时的值
     *
     * @param event 日志事件
     * @return {@link LogApiDO} 持久化对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    @Mapping(target = ".", source = "header")
    @Mapping(target = "requestHeaders", expression = "java(JsonUtils.toJson(event.requestHeaders(), \"{}\"))")
    @Mapping(target = "queryParams", expression = "java(JsonUtils.toJson(event.queryParams(), \"{}\"))")
    @Mapping(target = "responseHeaders", expression = "java(JsonUtils.toJson(event.responseHeaders(), \"{}\"))")
    @Mapping(target = "capture", expression = "java(JsonUtils.toJson(event.capture(), \"{}\"))")
    @Mapping(target = "permissionCodes", expression = "java(JsonUtils.toJson(event.permissionCodes(), \"[]\"))")
    @Mapping(target = "context", expression = "java(JsonUtils.toJson(event.context(), \"{}\"))")
    LogApiDO toApiDO(ApiLogEventDTO event);

    /**
     * 接口日志；{@code dataObject} 为 null 时返回 null
     *
     * @param dataObject 数据对象，允许 null
     * @return {@link LogApiDTO} 存储记录；入参 null 则为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    @Mapping(target = "permissionCodes", expression = "java(JsonUtils.fromJsonList(dataObject.getPermissionCodes(), String.class))")
    LogApiDTO toApiRecord(LogApiDO dataObject);
}
