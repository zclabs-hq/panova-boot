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

import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogDataChangeDTO;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogDataChangeTableCountDTO;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.dataobject.LogDataChangeDO;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.dataobject.LogDataChangeTableCountDO;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.mapstruct.factory.Mappers;

/**
 * 数据变更日志的持久化字段映射
 * <p>
 * 显式覆盖共享配置的 SPRING 模型，保持插件普通实例；局部抑制 IDEA 的默认参数冗余提示
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-17
 */
@SuppressWarnings("DefaultAnnotationParam")
@Mapper(config = MapStructConfiguration.class, componentModel = MappingConstants.ComponentModel.DEFAULT)
public interface PostgresLogDataChangeAssembler {

    /**
     * 插件内部使用的普通转换器实例
     */
    PostgresLogDataChangeAssembler INSTANCE = Mappers.getMapper(PostgresLogDataChangeAssembler.class);

    /**
     * 数据变更；{@code dataObject} 为 null 时返回 null
     *
     * @param dataObject 数据对象，允许 null
     * @return {@link LogDataChangeDTO} 存储记录；入参 null 则为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    LogDataChangeDTO toDataChangeRecord(LogDataChangeDO dataObject);

    /**
     * 按追踪标识和表聚合的行数；{@code row} 为 null 时返回 null
     *
     * @param row 结果行，允许 null
     * @return {@link LogDataChangeTableCountDTO} 存储记录；入参 null 则为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    LogDataChangeTableCountDTO toTableCountRecord(LogDataChangeTableCountDO row);
}
