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

import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.modules.log.application.dto.LogQueryDTO;
import cn.zclabs.panova.modules.log.application.dto.api.LogApiQueryDTO;
import cn.zclabs.panova.modules.log.application.dto.datachange.LogDataChangeQueryDTO;
import cn.zclabs.panova.modules.log.application.dto.exception.LogExceptionQueryDTO;
import cn.zclabs.panova.modules.log.application.dto.history.LogOperationHistoryQueryDTO;
import cn.zclabs.panova.modules.log.application.dto.login.LogLoginQueryDTO;
import cn.zclabs.panova.modules.log.application.dto.operation.LogOperationQueryDTO;
import cn.zclabs.panova.modules.log.domain.model.LogQueryScope;
import cn.zclabs.panova.modules.log.domain.policy.LogQueryRangePolicy;
import cn.zclabs.panova.plugins.log.storage.api.dto.*;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.time.Instant;
import java.util.List;

/**
 * 将业务查询条件和可见范围转换为存储查询参数，平台与租户的范围差异只在这里处理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
@Mapper(config = MapStructConfiguration.class, imports = LogQueryRangePolicy.class)
public interface LogStorageQueryAssembler {

    /**
     * 平台查看全部租户，租户请求固定使用当前租户 ID
     *
     * @param scope 工作区可见范围
     * @return {@link LogTenantFilterDTO} 最终列值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    static LogTenantFilterDTO tenantFilterOf(LogQueryScope scope) {
        if (scope.platformWorkspace()) {
            return LogTenantFilterDTO.builder().tenantWorkspace(false).build();
        }
        return LogTenantFilterDTO.builder().tenantId(scope.tenantId()).tenantWorkspace(true).build();
    }

    /**
     * 操作日志存储查询
     *
     * @param query 业务查询
     * @param scope 可见范围
     * @return {@link LogOperationStorageQueryDTO} 存储入参
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Mapping(target = "common", expression = "java(common(query, scope))")
    @Mapping(target = "page", source = "query")
    LogOperationStorageQueryDTO operation(LogOperationQueryDTO query, LogQueryScope scope);

    /**
     * 数据变更存储查询
     *
     * @param query 业务查询
     * @param scope 可见范围
     * @return {@link LogDataChangeStorageQueryDTO} 存储入参
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Mapping(target = "common", expression = "java(common(query, scope))")
    @Mapping(target = "page", source = "query")
    LogDataChangeStorageQueryDTO dataChange(LogDataChangeQueryDTO query, LogQueryScope scope);

    /**
     * 单行履历存储查询
     *
     * @param tableName  物理表名
     * @param rowId      主键
     * @param recordedAt 半开时间范围
     * @param scope      可见范围
     * @return {@link LogDataChangeRowStorageQueryDTO} 存储入参
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Mapping(target = "tenantFilter", expression = "java(LogStorageQueryAssembler.tenantFilterOf(scope))")
    @Mapping(target = "limit", expression = "java(LogQueryRangePolicy.MAX_ROW_HISTORY_RECORDS)")
    LogDataChangeRowStorageQueryDTO dataChangeRow(String tableName, Long rowId, List<Instant> recordedAt,
                                                  LogQueryScope scope);

    /**
     * 单据时间线存储查询
     *
     * @param query      单据操作记录查询
     * @param recordedAt 已补齐的半开时间范围
     * @param scope      可见范围
     * @return {@link LogOperationTimelineStorageQueryDTO} 存储入参
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Mapping(target = "recordedAt", source = "recordedAt")
    @Mapping(target = "tenantFilter", expression = "java(LogStorageQueryAssembler.tenantFilterOf(scope))")
    @Mapping(target = "page", source = "query")
    LogOperationTimelineStorageQueryDTO timeline(LogOperationHistoryQueryDTO query, List<Instant> recordedAt,
                                                 LogQueryScope scope);

    /**
     * 按追踪标识读取一行数据变更的存储查询
     *
     * @param traceIds   追踪标识
     * @param rowId      主键文本
     * @param recordedAt 半开时间范围
     * @param scope      可见范围
     * @return {@link LogDataChangeTraceStorageQueryDTO} 存储入参
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Mapping(target = "tenantFilter", expression = "java(LogStorageQueryAssembler.tenantFilterOf(scope))")
    LogDataChangeTraceStorageQueryDTO dataChangeTraces(List<String> traceIds, String rowId, List<Instant> recordedAt,
                                                       LogQueryScope scope);

    /**
     * 接口日志存储查询
     *
     * @param query 业务查询
     * @param scope 可见范围
     * @return {@link LogApiStorageQueryDTO} 存储入参
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Mapping(target = "common", expression = "java(common(query, scope))")
    @Mapping(target = "page", source = "query")
    LogApiStorageQueryDTO api(LogApiQueryDTO query, LogQueryScope scope);

    /**
     * 异常日志存储查询，列表与聚合共用同一套条件
     *
     * @param query 业务查询
     * @param scope 可见范围
     * @return {@link LogExceptionStorageQueryDTO} 存储入参
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Mapping(target = "common", expression = "java(common(query, scope))")
    @Mapping(target = "page", source = "query")
    LogExceptionStorageQueryDTO exception(LogExceptionQueryDTO query, LogQueryScope scope);

    /**
     * 登录日志存储查询
     *
     * @param query 业务查询
     * @param scope 可见范围
     * @return {@link LogLoginStorageQueryDTO} 存储入参
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Mapping(target = "common", expression = "java(common(query, scope))")
    @Mapping(target = "page", source = "query")
    @Mapping(target = "exactAccount", constant = "false")
    LogLoginStorageQueryDTO login(LogLoginQueryDTO query, LogQueryScope scope);

    /**
     * 公共时间窗与最终可见范围
     *
     * @param query 业务查询
     * @param scope 可见范围
     * @return {@link LogQueryFilterDTO} 公共条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Mapping(target = "tenantFilter", expression = "java(LogStorageQueryAssembler.tenantFilterOf(scope))")
    LogQueryFilterDTO common(LogQueryDTO query, LogQueryScope scope);
}
