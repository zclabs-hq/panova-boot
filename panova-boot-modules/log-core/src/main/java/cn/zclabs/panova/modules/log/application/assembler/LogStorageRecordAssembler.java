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

package cn.zclabs.panova.modules.log.application.assembler;

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.modules.log.domain.entity.*;
import cn.zclabs.panova.plugins.log.storage.api.LogStorage;
import cn.zclabs.panova.plugins.log.storage.api.dto.*;
import org.mapstruct.Mapper;
import org.springframework.beans.factory.ObjectProvider;

/**
 * 存储记录转领域对象，并在未启用存储插件时明确失败
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
@Mapper(config = MapStructConfiguration.class)
public interface LogStorageRecordAssembler {

    /**
     * 取存储插件注册的日志存储，未启用存储插件时日志查询不可用
     *
     * @param storages 可选的日志存储
     * @return {@link LogStorage} 日志存储
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    default LogStorage require(ObjectProvider<LogStorage> storages) {
        LogStorage storage = storages.getIfAvailable();
        if (storage == null) {
            throw BizException.i18n("log.storage.unavailable");
        }
        return storage;
    }

    /**
     * 操作日志
     *
     * @param record 存储记录
     * @return {@link LogOperation} 领域对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    LogOperation toOperation(LogOperationDTO record);

    /**
     * 数据变更
     *
     * @param record 存储记录
     * @return {@link LogDataChange} 领域对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    LogDataChange toDataChange(LogDataChangeDTO record);

    /**
     * 接口日志
     *
     * @param record 存储记录
     * @return {@link LogApi} 领域对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    LogApi toApi(LogApiDTO record);

    /**
     * 单据时间线
     *
     * @param record 存储记录
     * @return {@link LogOperationTimelineEntry} 领域对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    LogOperationTimelineEntry toTimelineEntry(LogOperationTimelineDTO record);

    /**
     * 按追踪标识和表聚合的数据变更行数
     *
     * @param record 存储记录
     * @return {@link LogDataChangeTableCount} 领域对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    LogDataChangeTableCount toTableCount(LogDataChangeTableCountDTO record);
}
