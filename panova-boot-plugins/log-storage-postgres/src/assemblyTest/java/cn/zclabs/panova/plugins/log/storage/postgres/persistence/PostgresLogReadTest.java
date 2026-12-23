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

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import cn.zclabs.panova.common.core.PageQuery;
import cn.zclabs.panova.common.enums.OperationType;
import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.infrastructure.persistence.mybatis.JsonbStringTypeHandler;
import cn.zclabs.panova.infrastructure.persistence.mybatis.UuidTypeHandler;
import cn.zclabs.panova.plugins.log.storage.api.dto.*;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.dataobject.LogApiDO;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.dataobject.LogExceptionDO;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.dataobject.LogLoginDO;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.dataobject.LogOperationDO;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.mapper.LogApiMapper;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.mapper.LogDataChangeMapper;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.mapper.LogExceptionMapper;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.mapper.LogLoginMapper;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.mapper.LogOperationMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.type.InstantTypeHandler;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 列表只用固定条件分页并按时间倒序，详情保留 UUIDv7 时间窗，租户条件按调用方给出的最终值拼接
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-17
 */
@ExtendWith(MockitoExtension.class)
class PostgresLogReadTest {

    @Mock
    private LogOperationMapper logOperationMapper;

    @Mock
    private LogDataChangeMapper logDataChangeMapper;

    @Mock
    private LogApiMapper logApiMapper;

    @Mock
    private LogExceptionMapper logExceptionMapper;

    @Mock
    private LogLoginMapper logLoginMapper;

    /**
     * 被测日志存储，只验证读取，不传写入用的事务管理器
     */
    private PostgresLogStorage storage;

    /**
     * 初始化日志表元数据，否则 Lambda 条件无法生成 SQL
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    @BeforeAll
    static void initializeTableMetadata() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.getTypeHandlerRegistry().register(UUID.class, new UuidTypeHandler());
        configuration.getTypeHandlerRegistry().register(Instant.class, new InstantTypeHandler());
        configuration.getTypeHandlerRegistry().register(JsonbStringTypeHandler.class);
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        TableInfoHelper.initTableInfo(assistant, LogOperationDO.class);
        TableInfoHelper.initTableInfo(assistant, LogExceptionDO.class);
        TableInfoHelper.initTableInfo(assistant, LogApiDO.class);
        TableInfoHelper.initTableInfo(assistant, LogLoginDO.class);
    }

    @BeforeEach
    void setUp() {
        storage = new PostgresLogStorage(logOperationMapper, logDataChangeMapper, logApiMapper, logExceptionMapper,
            logLoginMapper, null);
    }

    /**
     * 列表只拼基础筛选的固定条件，排序放在条件里，交给 MyBatis-Plus 分页
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    @Test
    void operationPageUsesFixedConditionsAndNewestFirst() {
        Instant start = Instant.parse("2026-10-01T00:00:00Z");
        Instant end = Instant.parse("2026-10-31T00:00:00Z");
        LogOperationStorageQueryDTO query = new LogOperationStorageQueryDTO(
            new LogQueryFilterDTO(List.of(start, end), "trace-1", new LogTenantFilterDTO(88L, true)),
            new PageQuery(), "SO-1", "审核", null);
        doReturn(new Page<LogOperationDO>()).when(logOperationMapper).selectPage(any(), any());

        storage.findPageOperation(query);

        ArgumentCaptor<LambdaQueryWrapper<LogOperationDO>> captor = ArgumentCaptor.captor();
        verify(logOperationMapper).selectPage(any(), captor.capture());
        String sql = captor.getValue().getSqlSegment();
        Map<String, Object> params = captor.getValue().getParamNameValuePairs();
        assertTrue(sql.contains("trace_id"), () -> "sql=" + sql);
        assertTrue(sql.contains("biz_no"), () -> "sql=" + sql);
        assertTrue(sql.contains("content LIKE"), () -> "sql=" + sql);
        assertTrue(sql.contains("tenant_id"), () -> "sql=" + sql);
        assertTrue(sql.endsWith("ORDER BY recorded_at DESC,id DESC"), () -> "sql=" + sql);
        assertTrue(containsBound(params, start), () -> "start missing in " + params + " sql=" + sql);
        assertTrue(containsBound(params, end), () -> "end missing in " + params + " sql=" + sql);
        assertTrue(containsBound(params, 88L), () -> "tenant missing in " + params + " sql=" + sql);
    }

    /**
     * 平台详情只带 id 和 recorded_at 前后一小时，不拼租户
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    @Test
    void findOperationUsesUuidV7Window() {
        UUID id = UuidUtils.generateV7();
        Instant center = Instant.ofEpochMilli(UuidUtils.getV7TimestampMillis(id));

        storage.findOperation(id, new LogTenantFilterDTO(null, false));

        ArgumentCaptor<LambdaQueryWrapper<LogOperationDO>> captor = ArgumentCaptor.captor();
        verify(logOperationMapper).selectOne(captor.capture());
        String sql = captor.getValue().getSqlSegment();
        Map<String, Object> params = captor.getValue().getParamNameValuePairs();
        Instant lower = center.minus(1, ChronoUnit.HOURS);
        Instant upper = center.plus(1, ChronoUnit.HOURS);
        assertTrue(sql.contains("recorded_at"), () -> "sql=" + sql);
        assertTrue(sql.contains("id"), () -> "sql=" + sql);
        assertFalse(sql.contains("tenant_id"), () -> "sql=" + sql);
        assertTrue(containsBound(params, id), () -> "id missing in " + params + " sql=" + sql);
        assertTrue(containsBound(params, lower), () -> "lower missing in " + params + " sql=" + sql);
        assertTrue(containsBound(params, upper), () -> "upper missing in " + params + " sql=" + sql);
    }

    /**
     * 租户过滤值必须进入 WHERE，不能在存储层再判断工作区
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    @Test
    void findOperationAppliesFinalTenantFilter() {
        UUID id = UuidUtils.generateV7();
        storage.findOperation(id, new LogTenantFilterDTO(88L, true));

        ArgumentCaptor<LambdaQueryWrapper<LogOperationDO>> captor = ArgumentCaptor.captor();
        verify(logOperationMapper).selectOne(captor.capture());
        String sql = captor.getValue().getSqlSegment();
        Map<String, Object> params = captor.getValue().getParamNameValuePairs();
        assertTrue(sql.contains("tenant_id"), () -> "sql=" + sql);
        assertTrue(containsBound(params, 88L), () -> "tenant missing in " + params + " sql=" + sql);
    }

    /**
     * 异常列表按记录时间和 ID 倒序
     * 聚合查询的条件只负责筛选，如果提前加上 ORDER BY，生成的 SQL 中它会排在 GROUP BY 前，导致语法错误
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    @Test
    void exceptionGroupLeavesOrderingToMapper() {
        LogExceptionStorageQueryDTO query = new LogExceptionStorageQueryDTO(
            new LogQueryFilterDTO(null, null, new LogTenantFilterDTO(88L, true)), new PageQuery(), "BUSINESS", null,
            null);
        doReturn(new Page<LogExceptionDO>()).when(logExceptionMapper).selectPage(any(), any());
        when(logExceptionMapper.selectGroupPage(any(), any())).thenReturn(new Page<>());

        storage.findPageException(query);
        storage.findPageExceptionGroup(query);

        ArgumentCaptor<LambdaQueryWrapper<LogExceptionDO>> listCaptor = ArgumentCaptor.captor();
        verify(logExceptionMapper).selectPage(any(), listCaptor.capture());
        String listSql = listCaptor.getValue().getSqlSegment();
        assertTrue(listSql.contains("tenant_id"), () -> "list sql=" + listSql);
        assertTrue(listSql.endsWith("ORDER BY recorded_at DESC,id DESC"), () -> "list sql=" + listSql);

        ArgumentCaptor<LambdaQueryWrapper<LogExceptionDO>> groupCaptor = ArgumentCaptor.captor();
        verify(logExceptionMapper).selectGroupPage(any(), groupCaptor.capture());
        String groupSql = groupCaptor.getValue().getSqlSegment();
        assertTrue(groupSql.contains("tenant_id"), () -> "group sql=" + groupSql);
        assertFalse(groupSql.toUpperCase().contains("ORDER BY"), () -> "group sql=" + groupSql);
    }

    /**
     * 接口日志 ID 在请求入口生成，详情的时间窗上界取当前时刻之后，结束较晚的请求也能查到
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    @Test
    void apiDetailIncludesCompletionLongAfterThePreallocatedId() {
        Instant entry = Instant.now().minus(Duration.ofHours(3));
        UUID id = new UUID((entry.toEpochMilli() << 16) | 0x7000L, 0x8000000000000000L);

        storage.findApi(id, new LogTenantFilterDTO(null, false));

        ArgumentCaptor<LambdaQueryWrapper<LogApiDO>> captor = ArgumentCaptor.captor();
        verify(logApiMapper).selectOne(captor.capture());
        captor.getValue().getSqlSegment();
        Instant upper = captor.getValue().getParamNameValuePairs().values().stream()
            .filter(Instant.class::isInstance).map(Instant.class::cast).max(Instant::compareTo).orElseThrow();
        assertTrue(upper.isAfter(Instant.now()));
    }

    /**
     * 按操作日志查关联接口日志时，只在调用方给出的时间范围内查
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    @Test
    void apiLookupForAnOperationStaysInsideTheGivenRange() {
        UUID id = UuidUtils.generateV7();
        Instant lower = Instant.parse("2025-10-11T07:00:00Z");
        Instant upper = Instant.parse("2025-10-11T09:00:00Z");

        storage.findApi(id, List.of(lower, upper), new LogTenantFilterDTO(88L, true));

        ArgumentCaptor<LambdaQueryWrapper<LogApiDO>> captor = ArgumentCaptor.captor();
        verify(logApiMapper).selectOne(captor.capture());
        String sql = captor.getValue().getSqlSegment();
        Map<String, Object> params = captor.getValue().getParamNameValuePairs();
        assertTrue(sql.contains("tenant_id"), () -> "sql=" + sql);
        assertEquals(Set.of(lower, upper), params.values().stream().filter(Instant.class::isInstance)
            .collect(Collectors.toSet()), () -> "params=" + params + " sql=" + sql);
        assertTrue(containsBound(params, id), () -> "id missing in " + params + " sql=" + sql);
        assertTrue(containsBound(params, 88L), () -> "tenant missing in " + params + " sql=" + sql);
    }

    /**
     * 单据时间线按所选操作类型换成直接修改的变更类型
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    @Test
    void bizTimelineMapsOperationTypesToDirectChangeKinds() {
        when(logOperationMapper.selectBizTimelinePage(any(), any(), any(), any(), any(), any(), any()))
            .thenReturn(new Page<>());
        Instant start = Instant.parse("2026-10-01T00:00:00Z");
        Instant end = Instant.parse("2026-10-31T00:00:00Z");
        LogTenantFilterDTO tenant = new LogTenantFilterDTO(88L, true);

        // 1. 同时筛选修改和附件上传时，只合并 UPDATE 类型的数据库直接修改
        storage.findPageBizTimeline(new LogOperationTimelineStorageQueryDTO("1001",
            List.of(OperationType.UPDATE, OperationType.FILE_UPLOAD), List.of(start, end), tenant, new PageQuery()));
        verify(logOperationMapper).selectBizTimelinePage(any(), eq("1001"),
            eq(List.of("UPDATE", "FILE_UPLOAD")), eq(List.of("UPDATE")), eq(start), eq(end), eq(88L));

        // 2. 不限类型时合并全部操作日志，以及数据库直接新增、修改和删除的记录
        storage.findPageBizTimeline(new LogOperationTimelineStorageQueryDTO("1002",
            List.of(), List.of(start, end), tenant, new PageQuery()));
        verify(logOperationMapper).selectBizTimelinePage(any(), eq("1002"), isNull(),
            eq(List.of("INSERT", "UPDATE", "DELETE")), eq(start), eq(end), eq(88L));

        // 3. 只看附件时不并入直接修改
        storage.findPageBizTimeline(new LogOperationTimelineStorageQueryDTO("1003",
            List.of(OperationType.FILE_REMOVE), List.of(start, end), tenant, new PageQuery()));
        verify(logOperationMapper).selectBizTimelinePage(any(), eq("1003"),
            eq(List.of("FILE_REMOVE")), eq(List.of()), eq(start), eq(end), eq(88L));

        // 4. 平台范围不限租户，直接修改照常并入
        storage.findPageBizTimeline(new LogOperationTimelineStorageQueryDTO("1004",
            null, List.of(start, end), new LogTenantFilterDTO(null, false), new PageQuery()));
        verify(logOperationMapper).selectBizTimelinePage(any(), eq("1004"), isNull(),
            eq(List.of("INSERT", "UPDATE", "DELETE")), eq(start), eq(end), isNull());
    }

    @Test
    void loginPageFiltersActionAndResultWithinTenant() {
        doReturn(new Page<LogLoginDO>()).when(logLoginMapper).selectPage(any(), any());
        LogQueryFilterDTO filter = LogQueryFilterDTO.builder()
            .tenantFilter(LogTenantFilterDTO.builder().tenantId(88L).tenantWorkspace(true).build())
            .build();
        storage.findPageLogin(LogLoginStorageQueryDTO.builder()
            .common(filter)
            .page(new PageQuery())
            .action("REFRESH")
            .result("REJECTED")
            .build());

        ArgumentCaptor<LambdaQueryWrapper<LogLoginDO>> captor = ArgumentCaptor.captor();
        verify(logLoginMapper).selectPage(any(), captor.capture());
        LambdaQueryWrapper<LogLoginDO> wrapper = captor.getValue();
        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("action =") && sql.contains("result =") && sql.contains("tenant_id ="), () -> sql);
        assertTrue(containsBound(wrapper.getParamNameValuePairs(), "REFRESH"));
        assertTrue(containsBound(wrapper.getParamNameValuePairs(), "REJECTED"));
        assertTrue(containsBound(wrapper.getParamNameValuePairs(), 88L));
    }

    /**
     * 保留旧版四参、五参构造方法的行为，分别校验账号前缀匹配与精确匹配
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @Test
    void loginPageUsesLikeRightByDefaultAndEqWhenExactAccountTrue() {
        doReturn(new Page<LogLoginDO>()).when(logLoginMapper).selectPage(any(), any());
        LogQueryFilterDTO filter = new LogQueryFilterDTO(null, null, new LogTenantFilterDTO(null, false));

        storage.findPageLogin(new LogLoginStorageQueryDTO(filter, new PageQuery(), "admin", null));
        storage.findPageLogin(new LogLoginStorageQueryDTO(filter, new PageQuery(), "admin", null, true));

        ArgumentCaptor<LambdaQueryWrapper<LogLoginDO>> captor = ArgumentCaptor.captor();
        verify(logLoginMapper, times(2)).selectPage(any(), captor.capture());
        String prefixSql = captor.getAllValues().getFirst().getSqlSegment();
        String exactSql = captor.getAllValues().get(1).getSqlSegment();
        assertFalse(prefixSql.contains("action ="), () -> prefixSql);
        assertTrue(prefixSql.contains("account LIKE"), () -> "prefixSql=" + prefixSql);
        assertFalse(prefixSql.contains("account ="), () -> "prefixSql=" + prefixSql);
        assertTrue(exactSql.contains("account ="), () -> "exactSql=" + exactSql);
        assertFalse(exactSql.contains("LIKE"), () -> "exactSql=" + exactSql);
    }

    /**
     * 参数表里的值可能是原对象，也可能被转成字符串
     *
     * @param params 条件参数
     * @param expected 期望值
     * @return {@code boolean} 命中时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    private boolean containsBound(Map<String, Object> params, Object expected) {
        for (Object value : params.values()) {
            if (expected.equals(value) || String.valueOf(expected).equals(String.valueOf(value))) {
                return true;
            }
        }
        return false;
    }
}
