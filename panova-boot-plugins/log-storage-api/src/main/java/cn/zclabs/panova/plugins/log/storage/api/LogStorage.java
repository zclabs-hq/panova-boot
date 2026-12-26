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

package cn.zclabs.panova.plugins.log.storage.api;

import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.plugins.log.storage.api.dto.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 日志存储插件接口，提供五类日志查询与四类日志写入，每个插件提供一个实现
 * 实现只依赖存储组件，避免与业务服务形成循环依赖
 * 数据变更由数据库触发器写入；查询按调用方提供的范围过滤
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
public interface LogStorage {

    /**
     * 批量写入，一批可以混有多种日志；空列表不写入，失败抛运行时异常
     *
     * @param events 日志事件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    void writeAll(List<LogEventDTO> events);

    /**
     * 操作日志分页
     *
     * @param query 存储查询，不能为 null
     * @return {@link RPage} 当前页与总量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    RPage<LogOperationDTO> findPageOperation(LogOperationStorageQueryDTO query);

    /**
     * 操作日志详情；被可见范围或分区窗排除的行同样返回空
     *
     * @param id           主键
     * @param tenantFilter 服务端确认的租户筛选与工作区身份
     * @return {@link Optional} 存储记录；无行为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    Optional<LogOperationDTO> findOperation(UUID id, LogTenantFilterDTO tenantFilter);

    /**
     * 单据时间线分页，合并操作日志和主表行来源为 {@code DATABASE} 的数据变更，按 recorded_at 倒序
     * <p>
     * 需要操作日志和数据变更在同一存储中
     *
     * @param query 存储查询，不能为 null
     * @return {@link RPage} 当前页与总量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    RPage<LogOperationTimelineDTO> findPageBizTimeline(LogOperationTimelineStorageQueryDTO query);

    /**
     * 数据变更分页
     *
     * @param query 存储查询，不能为 null
     * @return {@link RPage} 当前页与总量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    RPage<LogDataChangeDTO> findPageDataChange(LogDataChangeStorageQueryDTO query);

    /**
     * 数据变更详情
     *
     * @param id           主键
     * @param tenantFilter 服务端确认的租户筛选与工作区身份
     * @return {@link Optional} 存储记录；无行为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    Optional<LogDataChangeDTO> findDataChange(UUID id, LogTenantFilterDTO tenantFilter);

    /**
     * 单行履历；无行返回空列表
     *
     * @param query 存储查询，不能为 null
     * @return {@link List} 存储记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    List<LogDataChangeDTO> findDataChangeByRow(LogDataChangeRowStorageQueryDTO query);

    /**
     * 读取这些追踪标识下指定行的数据变更，按 recorded_at 正序；无行返回空列表
     *
     * @param query 存储查询，不能为 null
     * @return {@link List} 存储记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    List<LogDataChangeDTO> findDataChangeByTraces(LogDataChangeTraceStorageQueryDTO query);

    /**
     * 按追踪标识和表统计指定行以外的变更行数，不读取变更取值；无行返回空列表
     *
     * @param query 存储查询，不能为 null
     * @return {@link List} 每个追踪标识下各表的行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    List<LogDataChangeTableCountDTO> countOtherRowsByTraces(LogDataChangeTraceStorageQueryDTO query);

    /**
     * 批量统计平台工作台的日志数量，统计整个工作区范围，使用日志记录时间归日
     * 异常数仅统计 {@code LogExceptionType.SYSTEM_TYPES} 中的系统异常
     * 未实现批量统计的插件返回空 Optional，由调用方沿用分页计数
     *
     * @param firstDay 起始日期（含）
     * @param lastDay  结束日期（含），登录总数和失败数只统计当天的 LOGIN 动作
     * @param zone     平台统计时区
     * @return {@link Optional} 已统计的每日数量，无记录的日期可以省略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    default Optional<List<LogDashboardDayDTO>> countPlatformActivityByDay(LocalDate firstDay, LocalDate lastDay,
                                                                          ZoneId zone) {
        return Optional.empty();
    }

    /**
     * 接口日志分页
     *
     * @param query 存储查询，不能为 null
     * @return {@link RPage} 当前页与总量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    RPage<LogApiDTO> findPageApi(LogApiStorageQueryDTO query);

    /**
     * 接口日志详情
     *
     * @param id           主键
     * @param tenantFilter 服务端确认的租户筛选与工作区身份
     * @return {@link Optional} 存储记录；无行为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    Optional<LogApiDTO> findApi(UUID id, LogTenantFilterDTO tenantFilter);

    /**
     * 在调用方给出的记录时间范围内读取接口日志；空表示范围内无匹配行，可能已过保留期
     *
     * @param id           主键
     * @param recordedAt   记录时间半开区间 [开始, 结束)，两端都不能为空，用于限定扫描的分区
     * @param tenantFilter 服务端确认的租户筛选与工作区身份
     * @return {@link Optional} 存储记录；无行为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    Optional<LogApiDTO> findApi(UUID id, List<Instant> recordedAt, LogTenantFilterDTO tenantFilter);

    /**
     * 异常日志分页
     *
     * @param query 存储查询，不能为 null
     * @return {@link RPage} 当前页与总量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    RPage<LogExceptionDTO> findPageException(LogExceptionStorageQueryDTO query);

    /**
     * 异常日志详情
     *
     * @param id           主键
     * @param tenantFilter 服务端确认的租户筛选与工作区身份
     * @return {@link Optional} 存储记录；无行为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    Optional<LogExceptionDTO> findException(UUID id, LogTenantFilterDTO tenantFilter);

    /**
     * 异常聚合分页，按 fingerprint、exception_type、exception_class、module 分组
     *
     * @param query 存储查询，不能为 null
     * @return {@link RPage} 当前页与总量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    RPage<LogExceptionGroupDTO> findPageExceptionGroup(LogExceptionStorageQueryDTO query);

    /**
     * 登录日志分页
     *
     * @param query 存储查询，不能为 null
     * @return {@link RPage} 当前页与总量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    RPage<LogLoginDTO> findPageLogin(LogLoginStorageQueryDTO query);
}
