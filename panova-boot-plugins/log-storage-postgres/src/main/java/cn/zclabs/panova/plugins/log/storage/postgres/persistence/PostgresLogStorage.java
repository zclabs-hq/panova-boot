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

package cn.zclabs.panova.plugins.log.storage.postgres.persistence;

import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.enums.OperationType;
import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.infrastructure.persistence.mybatis.PageSupport;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.plugins.log.storage.api.LogStorage;
import cn.zclabs.panova.plugins.log.storage.api.dto.*;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogChangeKind;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogExceptionType;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.assembler.*;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.dataobject.*;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.mapper.*;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/**
 * PostgreSQL 日志存储，提供五类日志查询与四类日志写入
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-16
 */
public final class PostgresLogStorage implements LogStorage {

    /**
     * 查询日志详情时，允许 recorded_at 与 UUIDv7 中的时间前后相差一小时
     */
    static final Duration DETAIL_QUERY_TIME_TOLERANCE = Duration.ofHours(1);

    /**
     * 直接修改的变更类型对应的操作类型，与时间线查询中的 CASE 保持一致
     */
    private static final Map<OperationType, LogChangeKind> CHANGE_KIND_BY_TYPE = Map.of(
        OperationType.CREATE, LogChangeKind.INSERT, OperationType.UPDATE, LogChangeKind.UPDATE,
        OperationType.DELETE, LogChangeKind.DELETE);

    /**
     * 操作日志表
     */
    private final LogOperationMapper logOperationMapper;

    /**
     * 数据变更表
     */
    private final LogDataChangeMapper logDataChangeMapper;

    /**
     * 接口日志表
     */
    private final LogApiMapper logApiMapper;

    /**
     * 异常日志表
     */
    private final LogExceptionMapper logExceptionMapper;

    /**
     * 登录日志表
     */
    private final LogLoginMapper logLoginMapper;

    /**
     * 整批提交或回滚，避免 MyBatis 分批提交后重试已写入的记录
     */
    private final TransactionTemplate transaction;

    /**
     * 组装日志存储
     *
     * @param logOperationMapper  操作日志表
     * @param logDataChangeMapper 数据变更表
     * @param logApiMapper        接口日志表
     * @param logExceptionMapper  异常日志表
     * @param logLoginMapper      登录日志表
     * @param transactionManager  与 MyBatis 共用数据源的事务管理器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    public PostgresLogStorage(LogOperationMapper logOperationMapper, LogDataChangeMapper logDataChangeMapper,
                              LogApiMapper logApiMapper, LogExceptionMapper logExceptionMapper,
                              LogLoginMapper logLoginMapper, PlatformTransactionManager transactionManager) {
        this.logOperationMapper = logOperationMapper;
        this.logDataChangeMapper = logDataChangeMapper;
        this.logApiMapper = logApiMapper;
        this.logExceptionMapper = logExceptionMapper;
        this.logLoginMapper = logLoginMapper;
        this.transaction = new TransactionTemplate(transactionManager);
        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * 空列表不执行写入；数据库异常在事务回滚后原样抛出
     *
     * @param events 日志事件，可以混有多种日志
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    @Override
    public void writeAll(List<LogEventDTO> events) {
        if (events.isEmpty()) {
            return;
        }

        // 1. 先在事务外按事件类型转换，转换失败不占用数据库连接
        List<LogOperationDO> operations = new ArrayList<>();
        List<LogApiDO> apis = new ArrayList<>();
        List<LogExceptionDO> exceptions = new ArrayList<>();
        List<LogLoginDO> logins = new ArrayList<>();
        for (LogEventDTO event : events) {
            switch (event) {
                case OperationLogEventDTO operation ->
                    operations.add(PostgresLogOperationAssembler.INSTANCE.toOperationDO(operation));
                case ApiLogEventDTO api -> apis.add(PostgresLogApiAssembler.INSTANCE.toApiDO(api));
                case ExceptionLogEventDTO exception ->
                    exceptions.add(PostgresLogExceptionAssembler.INSTANCE.toExceptionDO(exception));
                case LoginLogEventDTO login -> logins.add(PostgresLogLoginAssembler.INSTANCE.toLoginDO(login));
            }
        }

        // 2. 各表在同一个独立事务内批量插入，任一张表失败时整批回滚
        transaction.executeWithoutResult(_ -> {
            insertAll(logOperationMapper, operations);
            insertAll(logApiMapper, apis);
            insertAll(logExceptionMapper, exceptions);
            insertAll(logLoginMapper, logins);
        });
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    @Override
    public RPage<LogOperationDTO> findPageOperation(LogOperationStorageQueryDTO query) {
        QueryConditions<LogOperationDO> conditions = QueryConditions.lambda(LogOperationDO.class);
        applyCommonFilters(conditions, LogOperationDO::getRecordedAt, LogOperationDO::getTraceId,
            LogOperationDO::getTenantId, query.common());
        conditions.eq(LogOperationDO::getBizNo, query.bizNo())
            .like(LogOperationDO::getContent, query.content())
            .eq(LogOperationDO::getApiLogId, query.apiLogId())
            .orderByDesc(LogOperationDO::getRecordedAt, LogOperationDO::getId);

        return PageSupport.toResult(logOperationMapper.selectPage(PageSupport.toPage(query.page()), conditions.build()),
            PostgresLogOperationAssembler.INSTANCE::toOperationRecord);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    @Override
    public Optional<LogOperationDTO> findOperation(UUID id, LogTenantFilterDTO tenantFilter) {
        QueryConditions<LogOperationDO> conditions = QueryConditions.lambda(LogOperationDO.class);
        applyDetailFilters(conditions, LogOperationDO::getId, LogOperationDO::getRecordedAt,
            LogOperationDO::getTenantId, id, tenantFilter);

        return Optional.ofNullable(
            PostgresLogOperationAssembler.INSTANCE.toOperationRecord(logOperationMapper.selectOne(conditions.build())));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    @Override
    public RPage<LogOperationTimelineDTO> findPageBizTimeline(LogOperationTimelineStorageQueryDTO query) {
        // 1. 操作类型为空时不限；直接修改按所选类型换成对应的变更类型
        List<OperationType> types = ObjectUtils.isEmpty(query.operationTypes())
            ? Arrays.asList(OperationType.values()) : query.operationTypes();
        List<String> operationTypes = ObjectUtils.isEmpty(query.operationTypes())
            ? null : types.stream().map(Enum::name).toList();
        List<String> changeKinds = types.stream().map(CHANGE_KIND_BY_TYPE::get).filter(Objects::nonNull)
            .map(LogChangeKind::name).distinct().toList();

        // 2. 时间范围和租户由调用方确定，这里只拼进两段查询
        return PageSupport.toResult(
            logOperationMapper.selectBizTimelinePage(PageSupport.toPage(query.page()), query.bizId(),
                operationTypes, changeKinds, bound(query.recordedAt(), 0), bound(query.recordedAt(), 1),
                query.tenantFilter().tenantId()),
            PostgresLogOperationAssembler.INSTANCE::toTimelineRecord);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    @Override
    public RPage<LogDataChangeDTO> findPageDataChange(LogDataChangeStorageQueryDTO query) {
        QueryConditions<LogDataChangeDO> conditions = QueryConditions.lambda(LogDataChangeDO.class);
        applyCommonFilters(conditions, LogDataChangeDO::getRecordedAt, LogDataChangeDO::getTraceId,
            LogDataChangeDO::getTenantId, query.common());
        conditions.eq(LogDataChangeDO::getTableName, query.tableName())
            .eq(LogDataChangeDO::getRowId, query.rowId())
            .orderByDesc(LogDataChangeDO::getRecordedAt, LogDataChangeDO::getId);

        return PageSupport.toResult(
            logDataChangeMapper.selectPage(PageSupport.toPage(query.page()), conditions.build()),
            PostgresLogDataChangeAssembler.INSTANCE::toDataChangeRecord);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    @Override
    public Optional<LogDataChangeDTO> findDataChange(UUID id, LogTenantFilterDTO tenantFilter) {
        QueryConditions<LogDataChangeDO> conditions = QueryConditions.lambda(LogDataChangeDO.class);
        applyDetailFilters(conditions, LogDataChangeDO::getId, LogDataChangeDO::getRecordedAt,
            LogDataChangeDO::getTenantId, id, tenantFilter);

        return Optional.ofNullable(
            PostgresLogDataChangeAssembler.INSTANCE.toDataChangeRecord(logDataChangeMapper.selectOne(conditions.build())));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    @Override
    public List<LogDataChangeDTO> findDataChangeByRow(LogDataChangeRowStorageQueryDTO query) {
        // 1. 查询行变更记录时先限定业务表、行主键和时间范围，再叠加调用方确定的租户范围
        QueryConditions<LogDataChangeDO> conditions = QueryConditions.lambda(LogDataChangeDO.class);
        conditions.eq(LogDataChangeDO::getTableName, query.tableName())
            .eq(LogDataChangeDO::getRowId, query.rowId())
            .ge(LogDataChangeDO::getRecordedAt, bound(query.recordedAt(), 0))
            .lt(LogDataChangeDO::getRecordedAt, bound(query.recordedAt(), 1))
            .eq(LogDataChangeDO::getTenantId, query.tenantFilter().tenantId())
            .orderByDesc(LogDataChangeDO::getRecordedAt);

        // 2. 只取指定条数的最近变更，不额外查询总数；LIMIT 仅拼接整型字段
        LambdaQueryWrapper<LogDataChangeDO> wrapper = conditions.build();
        wrapper.last("LIMIT %d".formatted(query.limit()));

        return logDataChangeMapper.selectList(wrapper).stream()
            .map(PostgresLogDataChangeAssembler.INSTANCE::toDataChangeRecord).toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    @Override
    public List<LogDataChangeDTO> findDataChangeByTraces(LogDataChangeTraceStorageQueryDTO query) {
        // 行主键始终带上，只读取单据本身的变更取值
        QueryConditions<LogDataChangeDO> conditions = QueryConditions.lambda(LogDataChangeDO.class);
        conditions.in(LogDataChangeDO::getTraceId, query.traceIds())
            .eqAlways(LogDataChangeDO::getRowId, query.rowId())
            .ge(LogDataChangeDO::getRecordedAt, bound(query.recordedAt(), 0))
            .lt(LogDataChangeDO::getRecordedAt, bound(query.recordedAt(), 1))
            .eq(LogDataChangeDO::getTenantId, query.tenantFilter().tenantId())
            .orderByAsc(LogDataChangeDO::getRecordedAt, LogDataChangeDO::getId);

        return logDataChangeMapper.selectList(conditions.build()).stream()
            .map(PostgresLogDataChangeAssembler.INSTANCE::toDataChangeRecord).toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    @Override
    public List<LogDataChangeTableCountDTO> countOtherRowsByTraces(LogDataChangeTraceStorageQueryDTO query) {
        return logDataChangeMapper.selectOtherRowCountsByTraces(query.traceIds(), query.rowId(),
                bound(query.recordedAt(), 0), bound(query.recordedAt(), 1), query.tenantFilter().tenantId())
            .stream().map(PostgresLogDataChangeAssembler.INSTANCE::toTableCountRecord).toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    @Override
    public Optional<List<LogDashboardDayDTO>> countPlatformActivityByDay(LocalDate firstDay, LocalDate lastDay, ZoneId zone) {
        return Optional.of(logApiMapper.selectPlatformActivityByDay(firstDay.atStartOfDay(zone).toInstant(),
            lastDay.atStartOfDay(zone).toInstant(), lastDay.plusDays(1).atStartOfDay(zone).toInstant(), zone.getId(),
            LogExceptionType.SYSTEM_TYPES));
    }

    @Override
    public RPage<LogApiDTO> findPageApi(LogApiStorageQueryDTO query) {
        QueryConditions<LogApiDO> conditions = QueryConditions.lambda(LogApiDO.class);
        applyCommonFilters(conditions, LogApiDO::getRecordedAt, LogApiDO::getTraceId, LogApiDO::getTenantId,
            query.common());
        conditions.eq(LogApiDO::getResult, query.result())
            .like(LogApiDO::getActionName, query.actionName())
            .orderByDesc(LogApiDO::getRecordedAt, LogApiDO::getId);

        return PageSupport.toResult(logApiMapper.selectPage(PageSupport.toPage(query.page()), conditions.build()),
            PostgresLogApiAssembler.INSTANCE::toApiRecord);
    }

    /**
     * 接口日志 ID 在请求开始时生成，结束时间可能晚于开始时间数小时，时间窗上界取当前时刻后一小时
     *
     * @param id           主键
     * @param tenantFilter 服务端确认的租户筛选与工作区身份
     * @return {@link Optional} 存储记录；无行为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    @Override
    public Optional<LogApiDTO> findApi(UUID id, LogTenantFilterDTO tenantFilter) {
        Instant startedAt = Instant.ofEpochMilli(UuidUtils.getV7TimestampMillis(id));
        QueryConditions<LogApiDO> conditions = QueryConditions.lambda(LogApiDO.class);
        conditions.eq(LogApiDO::getId, id)
            .ge(LogApiDO::getRecordedAt, startedAt.minus(DETAIL_QUERY_TIME_TOLERANCE))
            .lt(LogApiDO::getRecordedAt, Instant.now().plus(DETAIL_QUERY_TIME_TOLERANCE))
            .eq(LogApiDO::getTenantId, tenantFilter.tenantId());

        return Optional.ofNullable(PostgresLogApiAssembler.INSTANCE.toApiRecord(logApiMapper.selectOne(conditions.build())));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    @Override
    public Optional<LogApiDTO> findApi(UUID id, List<Instant> recordedAt, LogTenantFilterDTO tenantFilter) {
        QueryConditions<LogApiDO> conditions = QueryConditions.lambda(LogApiDO.class);
        conditions.eq(LogApiDO::getId, id)
            .ge(LogApiDO::getRecordedAt, bound(recordedAt, 0))
            .lt(LogApiDO::getRecordedAt, bound(recordedAt, 1))
            .eq(LogApiDO::getTenantId, tenantFilter.tenantId());

        return Optional.ofNullable(PostgresLogApiAssembler.INSTANCE.toApiRecord(logApiMapper.selectOne(conditions.build())));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    @Override
    public RPage<LogExceptionDTO> findPageException(LogExceptionStorageQueryDTO query) {
        QueryConditions<LogExceptionDO> conditions = exceptionConditions(query)
            .orderByDesc(LogExceptionDO::getRecordedAt, LogExceptionDO::getId);

        return PageSupport.toResult(logExceptionMapper.selectPage(PageSupport.toPage(query.page()), conditions.build()),
            PostgresLogExceptionAssembler.INSTANCE::toExceptionRecord);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    @Override
    public Optional<LogExceptionDTO> findException(UUID id, LogTenantFilterDTO tenantFilter) {
        QueryConditions<LogExceptionDO> conditions = QueryConditions.lambda(LogExceptionDO.class);
        applyDetailFilters(conditions, LogExceptionDO::getId, LogExceptionDO::getRecordedAt,
            LogExceptionDO::getTenantId, id, tenantFilter);

        return Optional.ofNullable(
            PostgresLogExceptionAssembler.INSTANCE.toExceptionRecord(logExceptionMapper.selectOne(conditions.build())));
    }

    /**
     * 聚合排序写在 XML 中，条件里不带 ORDER BY，否则会插到 GROUP BY 前面
     *
     * @param query 存储查询，不能为 null
     * @return {@link RPage} 当前页与总量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    @Override
    public RPage<LogExceptionGroupDTO> findPageExceptionGroup(LogExceptionStorageQueryDTO query) {
        return PageSupport.toResult(
            logExceptionMapper.selectGroupPage(PageSupport.toPage(query.page()), exceptionConditions(query).build()),
            PostgresLogExceptionAssembler.INSTANCE::toExceptionGroupRecord);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    @Override
    public RPage<LogLoginDTO> findPageLogin(LogLoginStorageQueryDTO query) {
        QueryConditions<LogLoginDO> conditions = QueryConditions.lambda(LogLoginDO.class);
        applyCommonFilters(conditions, LogLoginDO::getRecordedAt, LogLoginDO::getTraceId, LogLoginDO::getTenantId,
            query.common());
        if (query.exactAccount()) {
            conditions.eq(LogLoginDO::getAccount, query.account());
        } else {
            conditions.likeRight(LogLoginDO::getAccount, query.account());
        }
        conditions.eq(LogLoginDO::getResult, query.result())
            .eq(LogLoginDO::getAction, query.action())
            .orderByDesc(LogLoginDO::getRecordedAt, LogLoginDO::getId);

        return PageSupport.toResult(logLoginMapper.selectPage(PageSupport.toPage(query.page()), conditions.build()),
            PostgresLogLoginAssembler.INSTANCE::toLoginRecord);
    }

    /**
     * 异常列表和聚合共用的过滤条件，不带排序
     *
     * @param query 存储查询
     * @return {@link QueryConditions} 条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    private static QueryConditions<LogExceptionDO> exceptionConditions(LogExceptionStorageQueryDTO query) {
        QueryConditions<LogExceptionDO> conditions = QueryConditions.lambda(LogExceptionDO.class);
        applyCommonFilters(conditions, LogExceptionDO::getRecordedAt, LogExceptionDO::getTraceId,
            LogExceptionDO::getTenantId, query.common());
        return conditions.eq(LogExceptionDO::getExceptionType, query.exceptionType())
            .likeRight(LogExceptionDO::getExceptionClass, query.exceptionClass())
            .eq(LogExceptionDO::getFingerprint, query.fingerprint());
    }

    /**
     * 公共条件：recorded_at 半开区间、trace 和租户
     *
     * @param conditions 条件构造器
     * @param recordedAt 分区键
     * @param traceId    追踪标识
     * @param tenantId   租户列
     * @param common     公共过滤，对象不能为 null
     * @param <T>        数据对象类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    private static <T> void applyCommonFilters(QueryConditions<T> conditions, SFunction<T, Instant> recordedAt,
                                               SFunction<T, String> traceId, SFunction<T, Long> tenantId,
                                               LogQueryFilterDTO common) {
        // recorded_at 采用左闭右开的时间范围，边界时刻只落入一个区间；租户范围由业务层确定，这里只追加租户 ID 条件
        conditions.ge(recordedAt, bound(common.recordedAt(), 0))
            .lt(recordedAt, bound(common.recordedAt(), 1))
            .eq(traceId, common.traceId())
            .eq(tenantId, common.tenantFilter().tenantId());
    }

    /**
     * 详情按 id 加 recorded_at 前后一小时，再叠加租户条件
     *
     * @param conditions   条件构造器
     * @param idColumn     主键
     * @param recordedAt   分区键
     * @param tenantId     租户列
     * @param id           主键值
     * @param tenantFilter 服务端确认的租户筛选
     * @param <T>          数据对象类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    private static <T> void applyDetailFilters(QueryConditions<T> conditions, SFunction<T, UUID> idColumn,
                                               SFunction<T, Instant> recordedAt, SFunction<T, Long> tenantId,
                                               UUID id, LogTenantFilterDTO tenantFilter) {
        // UUIDv7 携带时间戳，补充分区键范围以缩小详情查询扫描的日期分区
        Instant center = Instant.ofEpochMilli(UuidUtils.getV7TimestampMillis(id));
        conditions.eq(idColumn, id)
            .ge(recordedAt, center.minus(DETAIL_QUERY_TIME_TOLERANCE))
            .lt(recordedAt, center.plus(DETAIL_QUERY_TIME_TOLERANCE))
            .eq(tenantId, tenantFilter.tenantId());
    }

    /**
     * 读取半开区间的一端，缺该项时不加对应条件
     *
     * @param recordedAt 时间范围
     * @param index      0 为下界（含），1 为上界（不含）
     * @return {@link Instant} 边界；缺项返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    private static Instant bound(List<Instant> recordedAt, int index) {
        if (recordedAt == null || index < 0 || recordedAt.size() <= index) {
            return null;
        }
        return recordedAt.get(index);
    }

    /**
     * 批量插入一张日志表，没有该类日志时不访问这张表
     *
     * @param mapper      日志表
     * @param dataObjects 持久化对象
     * @param <D>         持久化对象类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    private static <D> void insertAll(BaseMapper<D> mapper, List<D> dataObjects) {
        if (dataObjects.isEmpty()) {
            return;
        }

        mapper.insert(dataObjects);
    }
}
