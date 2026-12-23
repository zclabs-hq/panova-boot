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

package cn.zclabs.panova.modules.log.application.service;

import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import cn.zclabs.panova.common.enums.OperationType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.security.BizAccessProvider;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceRegistry;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionRegistry;
import cn.zclabs.panova.modules.log.application.assembler.LogOperationHistoryAssemblerImpl;
import cn.zclabs.panova.modules.log.application.dto.history.LogOperationHistoryQueryDTO;
import cn.zclabs.panova.modules.log.application.dto.history.LogOperationRequestQueryDTO;
import cn.zclabs.panova.modules.log.application.guard.LogFieldChangeSanitizer;
import cn.zclabs.panova.modules.log.application.guard.LogQueryGuard;
import cn.zclabs.panova.modules.log.controller.vo.history.LogOperationFieldChangeVO;
import cn.zclabs.panova.modules.log.controller.vo.history.LogOperationHistoryVO;
import cn.zclabs.panova.modules.log.controller.vo.history.LogOperationRelatedChangeVO;
import cn.zclabs.panova.modules.log.controller.vo.history.LogOperationRequestVO;
import cn.zclabs.panova.modules.log.domain.entity.LogApi;
import cn.zclabs.panova.modules.log.domain.entity.LogDataChange;
import cn.zclabs.panova.modules.log.domain.entity.LogDataChangeTableCount;
import cn.zclabs.panova.modules.log.domain.entity.LogOperation;
import cn.zclabs.panova.modules.log.domain.entity.LogOperationTimelineEntry;
import cn.zclabs.panova.modules.log.domain.model.LogQueryScope;
import cn.zclabs.panova.modules.log.domain.repository.LogApiRepository;
import cn.zclabs.panova.modules.log.domain.repository.LogDataChangeRepository;
import cn.zclabs.panova.modules.log.domain.repository.LogOperationRepository;
import cn.zclabs.panova.modules.sales.controller.vo.order.SalesOrderVO;
import cn.zclabs.panova.modules.sales.domain.constants.SalesDataResources;
import cn.zclabs.panova.modules.sales.infrastructure.persistence.dataobject.SalesOrderDO;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 验证单据操作记录的授权、分页、变更合并及关联请求查询
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
class LogOperationHistoryServiceTest {

    /**
     * 本次查询的时间范围
     */
    private static final List<Instant> RANGE = List.of(Instant.parse("2026-10-01T00:00:00Z"),
        Instant.parse("2026-10-31T00:00:00Z"));

    /**
     * 提供时间线的仓储替身
     */
    private final LogOperationRepository operations = mock(LogOperationRepository.class);

    /**
     * 提供修改项和关联变更的仓储替身
     */
    private final LogDataChangeRepository dataChanges = mock(LogDataChangeRepository.class);

    /**
     * 提供接口日志的仓储替身
     */
    private final LogApiRepository apiLogs = mock(LogApiRepository.class);

    /**
     * 当前工作区的可见范围
     */
    private final LogQueryGuard guard = mock(LogQueryGuard.class);

    /**
     * 销售订单的读取判断替身，只能读取单据 1001
     */
    private final BizAccessProvider orders = readableProvider(1001L);

    /**
     * 其他单据的读取判断替身，只能读取单据 2002
     */
    private final BizAccessProvider others = readableProvider(2002L);

    /**
     * 被测单据操作记录服务
     */
    private final LogOperationHistoryService api = new LogOperationHistoryService(List.of(others, orders), apiLogs,
        dataChanges, operations, guard, LogFieldChangeSanitizer.passThrough(), new LogOperationHistoryAssemblerImpl());

    @Test
    void queryRangeAndTenantScopeReachTheTimelineAndChangeLookups() {
        LogQueryScope scope = LogQueryScope.tenant(88L);
        when(guard.currentScope()).thenReturn(scope);
        LogOperationHistoryQueryDTO query = query(List.of(OperationType.UPDATE));
        query.setPageNo(2);
        query.setPageSize(15);
        LogOperationTimelineEntry update = operation(OperationType.UPDATE, "T1", "2026-10-11T08:00:00Z");
        when(operations.findPageBizTimeline(same(query), eq(RANGE), same(scope)))
            .thenReturn(RPage.of(2, 15, 16, List.of(update)));

        RPage<LogOperationHistoryVO> page = api.page(query);

        assertEquals(2, page.pageNo());
        assertEquals(16, page.total());
        assertEquals(List.of(OperationType.UPDATE), page.data().stream().map(LogOperationHistoryVO::operationType).toList());
        List<Instant> window = List.of(Instant.parse("2026-10-11T07:00:00Z"), Instant.parse("2026-10-11T09:00:00Z"));
        verify(dataChanges).findDataChangeByTraces(List.of("T1"), "1001", window, scope);
        verify(dataChanges).countOtherRowsByTraces(List.of("T1"), "1001", window, scope);
    }

    @Test
    void missingRangeDefaultsToTheLastNinetyDays() {
        when(guard.currentScope()).thenReturn(LogQueryScope.platform());
        LogOperationHistoryQueryDTO query = query(null);
        query.setRecordedAt(null);
        when(operations.findPageBizTimeline(any(), anyList(), any())).thenReturn(RPage.of(1, 20, 0, List.of()));

        api.page(query);

        ArgumentCaptor<List<Instant>> range = ArgumentCaptor.captor();
        verify(operations).findPageBizTimeline(same(query), range.capture(), eq(LogQueryScope.platform()));
        assertEquals(Duration.ofDays(90), Duration.between(range.getValue().getFirst(), range.getValue().getLast()));
        verifyNoInteractions(dataChanges);
    }

    @Test
    void changesBelongToTheNonAttachmentOperationOfEachTrace() {
        LogQueryScope scope = LogQueryScope.tenant(88L);
        when(guard.currentScope()).thenReturn(scope);
        LogOperationHistoryQueryDTO query = query(null);
        LogOperationTimelineEntry upload = new LogOperationTimelineEntry(UUID.randomUUID(), false,
            OperationType.FILE_UPLOAD, "WEB", "上传附件", null, Instant.parse("2026-10-12T08:00:05Z"),
            Instant.parse("2026-10-12T08:00:05Z"), "平台管理员", "张三", "T1",
            "{\"files\":[{\"id\":\"9\",\"name\":\"合同.pdf\"}]}", null, null);
        LogOperationTimelineEntry update = operation(OperationType.UPDATE, "T1", "2026-10-12T08:00:00Z");
        LogOperationTimelineEntry create = operation(OperationType.CREATE, "T2", "2026-10-10T08:00:00Z");
        LogOperationTimelineEntry untraced = operation(OperationType.EXECUTE, null, "2026-10-09T08:00:00Z");
        LogOperationTimelineEntry direct = new LogOperationTimelineEntry(UUID.randomUUID(), true, OperationType.UPDATE,
            "DATABASE", null, null, Instant.parse("2026-10-13T08:00:00Z"), Instant.parse("2026-10-13T08:00:00Z"),
            null, null, null,
            "{}", "[{\"field\":\"bill_type\",\"value_type\":\"string\",\"before\":\"STANDARD\",\"after\":\"SAMPLE\","
                + "\"before_present\":true,\"after_present\":true,\"masked\":false}]", "sls_order");
        when(operations.findPageBizTimeline(any(), anyList(), any()))
            .thenReturn(RPage.of(1, 20, 5, List.of(direct, upload, update, create, untraced)));
        when(dataChanges.findDataChangeByTraces(anyList(), any(), anyList(), any())).thenReturn(List.of(
            change("T2", "[{\"field\":\"remark\",\"value_type\":\"string\",\"before\":null,\"after\":\"首单\","
                + "\"before_present\":false,\"after_present\":true,\"masked\":false}]"),
            change("T1", "[{\"field\":\"amount\",\"value_type\":\"number\",\"before\":1,\"after\":2,"
                + "\"before_present\":true,\"after_present\":true,\"masked\":false},"
                + "{\"field\":\"dept_id\",\"value_type\":\"number\",\"before\":10,\"after\":20,"
                + "\"before_present\":true,\"after_present\":true,\"masked\":false}]"),
            change("T1", "[{\"field\":\"amount\",\"value_type\":\"number\",\"before\":2,\"after\":3,"
                + "\"before_present\":true,\"after_present\":true,\"masked\":false}]")));
        when(dataChanges.countOtherRowsByTraces(anyList(), any(), anyList(), any()))
            .thenReturn(List.of(new LogDataChangeTableCount("T1", "sys_file", 2)));

        List<LogOperationHistoryVO> items = api.page(query).data();

        // 1. 每个追踪标识只查一次，时间窗覆盖用于显示修改项的操作前后各一小时
        List<Instant> window = List.of(Instant.parse("2026-10-10T07:00:00Z"), Instant.parse("2026-10-12T09:00:00Z"));
        verify(dataChanges).findDataChangeByTraces(List.of("T1", "T2"), "1001", window, scope);

        // 2. 直接修改取自身记录，列名转成驼峰属性名
        assertEquals(List.of(new LogOperationFieldChangeVO("billType", "string", "STANDARD", "SAMPLE", true, true, false)),
            items.get(0).changes());
        assertEquals("DATABASE", items.get(0).source());

        // 3. 同一请求的附件操作不重复显示修改项，附加数据原样返回；代入时操作人是真实操作人，另返回被代入成员
        assertEquals(List.of(), items.get(1).changes());
        assertEquals(List.of(), items.get(1).relatedChanges());
        assertEquals(Map.of("files", List.of(Map.of("id", "9", "name", "合同.pdf"))), items.get(1).extra());
        assertEquals("平台管理员", items.get(1).actorName());
        assertEquals("张三", items.get(1).effectiveUserName());

        // 4. 同一请求两次改同一字段时取第一次的旧值和最后一次的新值
        assertEquals(List.of(new LogOperationFieldChangeVO("amount", "number", 1, 3, true, true, false),
            new LogOperationFieldChangeVO("deptId", "number", 10, 20, true, true, false)), items.get(2).changes());
        assertEquals(List.of(new LogOperationRelatedChangeVO("sys_file", 2)), items.get(2).relatedChanges());
        assertEquals(Map.of(), items.get(2).extra());
        assertEquals(List.of("remark"), items.get(3).changes().stream().map(LogOperationFieldChangeVO::field).toList());
        assertEquals(List.of(), items.get(4).changes());
    }

    @Test
    void pageFiltersHiddenFieldsFromTraceAndDirectChanges() {
        DataResourceRegistry dataResourceRegistry = mock(DataResourceRegistry.class);
        when(dataResourceRegistry.findByTableName("sls_order")).thenReturn(Optional.of(
            DataResourceMetadata.builder()
                .code(SalesDataResources.ORDER)
                .labelKey("data-resource.sales.order")
                .tableName("sls_order")
                .entityType(SalesOrderDO.class)
                .build()));
        FieldPermissionRegistry fieldRegistry = new FieldPermissionRegistry(List.of(SalesOrderVO.class));
        FieldPermissionAuthorizer authorizer = resourceCode -> Map.of(
            "amount", FieldPermissionLevel.HIDDEN,
            "billType", FieldPermissionLevel.HIDDEN,
            "remark", FieldPermissionLevel.READ_ONLY);
        LogOperationHistoryService filteredService = new LogOperationHistoryService(
            List.of(orders),
            apiLogs,
            dataChanges,
            operations,
            guard,
            new LogFieldChangeSanitizer(dataResourceRegistry, fieldRegistry, authorizer),
            new LogOperationHistoryAssemblerImpl());

        LogQueryScope scope = LogQueryScope.tenant(88L);
        when(guard.currentScope()).thenReturn(scope);
        LogOperationTimelineEntry direct = new LogOperationTimelineEntry(UUID.randomUUID(), true, OperationType.UPDATE,
            "DATABASE", null, null, Instant.parse("2026-10-13T08:00:00Z"), Instant.parse("2026-10-13T08:00:00Z"),
            null, null, null, "{}",
            "[{\"field\":\"bill_type\",\"value_type\":\"string\",\"before\":\"STANDARD\",\"after\":\"SAMPLE\","
                + "\"before_present\":true,\"after_present\":true,\"masked\":false},"
                + "{\"field\":\"remark\",\"value_type\":\"string\",\"before\":\"旧备注\",\"after\":\"新备注\","
                + "\"before_present\":true,\"after_present\":true,\"masked\":false}]",
            "sls_order");
        LogOperationTimelineEntry update = operation(OperationType.UPDATE, "T1", "2026-10-12T08:00:00Z");
        when(operations.findPageBizTimeline(any(), anyList(), any()))
            .thenReturn(RPage.of(1, 20, 2, List.of(direct, update)));
        when(dataChanges.findDataChangeByTraces(anyList(), any(), anyList(), any())).thenReturn(List.of(
            change("T1", "[{\"field\":\"amount\",\"value_type\":\"number\",\"before\":100,\"after\":200,"
                + "\"before_present\":true,\"after_present\":true,\"masked\":false},"
                + "{\"field\":\"dept_id\",\"value_type\":\"number\",\"before\":10,\"after\":20,"
                + "\"before_present\":true,\"after_present\":true,\"masked\":false}]")));
        when(dataChanges.countOtherRowsByTraces(anyList(), any(), anyList(), any())).thenReturn(List.of());

        List<LogOperationHistoryVO> items = filteredService.page(query(null)).data();

        assertEquals(List.of("remark"),
            items.get(0).changes().stream().map(LogOperationFieldChangeVO::field).toList());
        assertEquals(List.of("deptId"),
            items.get(1).changes().stream().map(LogOperationFieldChangeVO::field).toList());
    }

    @Test
    void pageSanitizesExtFieldsByVisibleKeys() {
        DataResourceRegistry dataResourceRegistry = mock(DataResourceRegistry.class);
        when(dataResourceRegistry.findByTableName("sls_order")).thenReturn(Optional.of(
            DataResourceMetadata.builder()
                .code(SalesDataResources.ORDER)
                .labelKey("data-resource.sales.order")
                .tableName("sls_order")
                .entityType(SalesOrderDO.class)
                .build()));
        FieldPermissionRegistry fieldRegistry = new FieldPermissionRegistry(List.of(SalesOrderVO.class));
        FieldPermissionAuthorizer authorizer = new FieldPermissionAuthorizer() {
            @Override
            public Map<String, FieldPermissionLevel> getResourceLevels(String resourceCode) {
                return Map.of("ext.secret_cost", FieldPermissionLevel.HIDDEN);
            }

            @Override
            public Optional<java.util.Set<String>> visibleCustomFieldKeys(String resourceCode) {
                return Optional.of(java.util.Set.of("season"));
            }
        };
        LogOperationHistoryService filteredService = new LogOperationHistoryService(
            List.of(orders),
            apiLogs,
            dataChanges,
            operations,
            guard,
            new LogFieldChangeSanitizer(dataResourceRegistry, fieldRegistry, authorizer),
            new LogOperationHistoryAssemblerImpl());

        LogQueryScope scope = LogQueryScope.tenant(88L);
        when(guard.currentScope()).thenReturn(scope);
        LogOperationTimelineEntry direct = new LogOperationTimelineEntry(UUID.randomUUID(), true, OperationType.UPDATE,
            "DATABASE", null, null, Instant.parse("2026-10-13T08:00:00Z"), Instant.parse("2026-10-13T08:00:00Z"),
            null, null, null, "{}",
            "[{\"field\":\"ext_fields\",\"value_type\":\"json\",\"before\":{\"season\":\"A\",\"secret_cost\":1},"
                + "\"after\":{\"season\":\"B\",\"secret_cost\":2},\"before_present\":true,\"after_present\":true,"
                + "\"masked\":false}]",
            "sls_order");
        when(operations.findPageBizTimeline(any(), anyList(), any()))
            .thenReturn(RPage.of(1, 20, 1, List.of(direct)));

        List<LogOperationHistoryVO> items = filteredService.page(query(null)).data();
        assertEquals(1, items.getFirst().changes().size());
        LogOperationFieldChangeVO change = items.getFirst().changes().getFirst();
        assertEquals("extFields", change.field());
        assertEquals(Map.of("season", "A"), change.before());
        assertEquals(Map.of("season", "B"), change.after());
    }

    @Test
    void unreadableBizIsNotFoundBeforeAnyLogIsRead() {
        LogOperationHistoryQueryDTO query = query(null);
        query.setBizId(3003L);

        BizException page = assertThrows(BizException.class, () -> api.page(query));
        BizException request = assertThrows(BizException.class,
            () -> api.getOperationRequest(requestQuery(3003L, UUID.randomUUID())));

        assertEquals("common.not-found", page.getMessageKey());
        assertEquals("common.not-found", request.getMessageKey());
        verifyNoInteractions(operations, dataChanges, apiLogs);
    }

    @Test
    void requestOfAnotherBizOrMissingOperationIsNotFound() {
        LogQueryScope scope = LogQueryScope.tenant(88L);
        when(guard.currentScope()).thenReturn(scope);
        LogOperation other = loggedOperation("2002", OperationType.UPDATE, UUID.randomUUID());
        when(operations.findOperation(other.id(), scope)).thenReturn(Optional.of(other));
        UUID missing = UUID.randomUUID();
        when(operations.findOperation(missing, scope)).thenReturn(Optional.empty());

        BizException mismatch = assertThrows(BizException.class, () -> api.getOperationRequest(requestQuery(1001L, other.id())));
        BizException absent = assertThrows(BizException.class, () -> api.getOperationRequest(requestQuery(1001L, missing)));

        assertEquals("log.query.not-found", mismatch.getMessageKey());
        assertEquals("log.query.not-found", absent.getMessageKey());
        verifyNoInteractions(apiLogs, dataChanges);
    }

    @Test
    void operationWithoutApiLogHasNoRequest() {
        when(guard.currentScope()).thenReturn(LogQueryScope.tenant(88L));
        LogOperation job = loggedOperation("1001", OperationType.UPDATE, null);
        when(operations.findOperation(job.id(), LogQueryScope.tenant(88L))).thenReturn(Optional.of(job));

        assertNull(api.getOperationRequest(requestQuery(1001L, job.id())));
        verifyNoInteractions(apiLogs, dataChanges);
    }

    @Test
    void liveApiLogIsReadWithinAnHourAroundTheOperation() {
        LogQueryScope scope = LogQueryScope.tenant(88L);
        when(guard.currentScope()).thenReturn(scope);
        LogOperation update = loggedOperation("1001", OperationType.UPDATE, UUID.randomUUID());
        when(operations.findOperation(update.id(), scope)).thenReturn(Optional.of(update));
        List<Instant> window = List.of(Instant.parse("2026-10-11T07:00:00Z"), Instant.parse("2026-10-11T09:00:00Z"));
        when(apiLogs.findApi(update.apiLogId(), window, scope)).thenReturn(Optional.of(apiLog(update.apiLogId())));

        LogOperationRequestVO request = api.getOperationRequest(requestQuery(1001L, update.id()));

        assertEquals(new LogOperationRequestVO("PUT", "/sls/order", 200, "SUCCESS", 85, "10.0.0.8", "内网IP",
            Instant.parse("2026-10-11T08:00:01Z"), false), request);
        verifyNoInteractions(dataChanges);
    }

    @Test
    void expiredApiLogBorrowsTheClientIpOfTheSameRequest() {
        LogQueryScope scope = LogQueryScope.tenant(88L);
        when(guard.currentScope()).thenReturn(scope);
        LogOperation update = loggedOperation("1001", OperationType.UPDATE, UUID.randomUUID());
        when(operations.findOperation(update.id(), scope)).thenReturn(Optional.of(update));
        when(apiLogs.findApi(any(), anyList(), any())).thenReturn(Optional.empty());
        LogDataChange withoutIp = change("T1", "[]");
        LogDataChange withIp = new LogDataChange(UUID.randomUUID(), withoutIp.occurredAt(), withoutIp.recordedAt(), "T1",
            88L, 7L, "张三", "WEB", "10.0.0.8", "内网IP", "sls_order", "1001", "UPDATE", new String[]{"amount"}, "[]", "{}");
        List<Instant> window = List.of(Instant.parse("2026-10-11T07:00:00Z"), Instant.parse("2026-10-11T09:00:00Z"));
        when(dataChanges.findDataChangeByTraces(List.of("T1"), "1001", window, scope))
            .thenReturn(List.of(withoutIp, withIp));

        LogOperationRequestVO request = api.getOperationRequest(requestQuery(1001L, update.id()));

        assertEquals(new LogOperationRequestVO(null, null, null, null, null, "10.0.0.8", "内网IP",
            update.occurredAt(), true), request);
    }

    @Test
    void expiredAttachmentRequestHasNoClientIp() {
        when(guard.currentScope()).thenReturn(LogQueryScope.tenant(88L));
        LogOperation upload = loggedOperation("1001", OperationType.FILE_UPLOAD, UUID.randomUUID());
        when(operations.findOperation(any(), any())).thenReturn(Optional.of(upload));
        when(apiLogs.findApi(any(), anyList(), any())).thenReturn(Optional.empty());

        LogOperationRequestVO request = api.getOperationRequest(requestQuery(1001L, upload.id()));

        assertEquals(new LogOperationRequestVO(null, null, null, null, null, null, null, upload.occurredAt(), true),
            request);
        verifyNoInteractions(dataChanges);
    }

    /**
     * 销售订单 1001 的查询条件
     *
     * @param operationTypes 操作类型
     * @return {@link LogOperationHistoryQueryDTO} 查询条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private static LogOperationHistoryQueryDTO query(List<OperationType> operationTypes) {
        LogOperationHistoryQueryDTO query = new LogOperationHistoryQueryDTO();
        query.setBizId(1001L);
        query.setOperationTypes(operationTypes);
        query.setRecordedAt(RANGE);
        return query;
    }

    /**
     * 单据某条操作的接口请求查询
     *
     * @param bizId       单据 ID
     * @param operationId 操作 ID
     * @return {@link LogOperationRequestQueryDTO} 查询条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private static LogOperationRequestQueryDTO requestQuery(Long bizId, UUID operationId) {
        LogOperationRequestQueryDTO query = new LogOperationRequestQueryDTO();
        query.setBizId(bizId);
        query.setOperationId(operationId);
        return query;
    }

    /**
     * 只能读取指定单据的读取判断替身
     *
     * @param bizId 可以读取的单据 ID
     * @return {@link BizAccessProvider} 读取判断
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private static BizAccessProvider readableProvider(Long bizId) {
        return bizId::equals;
    }

    /**
     * 构造一条操作日志
     *
     * @param type       操作类型
     * @param traceId    追踪标识
     * @param recordedAt 记录时间
     * @return {@link LogOperationTimelineEntry} 时间线项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private static LogOperationTimelineEntry operation(OperationType type, String traceId, String recordedAt) {
        Instant time = Instant.parse(recordedAt);
        return new LogOperationTimelineEntry(UUID.randomUUID(), false, type, "WEB", "操作", null, time, time,
            "张三", null, traceId, "{}", null, null);
    }

    /**
     * 构造一条已记录的操作日志，记录时间为 2026-10-11 08:00 UTC
     *
     * @param bizId    业务对象 ID
     * @param type     操作类型
     * @param apiLogId 关联的接口日志 ID，没有接口请求时为空
     * @return {@link LogOperation} 操作日志
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private static LogOperation loggedOperation(String bizId, OperationType type, UUID apiLogId) {
        Instant time = Instant.parse("2026-10-11T08:00:00Z");
        return new LogOperation(UUID.randomUUID(), bizId, "SO-" + bizId, type, "操作", null, time, time,
            7L, "张三", 88L, "WEB", "T1", apiLogId, "{}", "{}");
    }

    /**
     * 构造一条成功的接口日志
     *
     * @param id 接口日志 ID
     * @return {@link LogApi} 接口日志
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private static LogApi apiLog(UUID id) {
        Instant end = Instant.parse("2026-10-11T08:00:01Z");
        return new LogApi(id, "修改销售订单", List.of("sls:order:update"), end, end, "T1", 88L, 7L, "张三", "WEB",
            "10.0.0.8", "内网IP", "INBOUND", end.minusMillis(85), "PUT", "/sls/order", "/sls/order", null, 200, null,
            "SUCCESS", 85, null, null, null, null, null, "{}", "{}");
    }

    /**
     * 构造单据主表行的一条数据变更
     *
     * @param traceId 追踪标识
     * @param changes 变化明细
     * @return {@link LogDataChange} 数据变更
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private static LogDataChange change(String traceId, String changes) {
        Instant time = Instant.parse("2026-10-12T08:00:00Z");
        return new LogDataChange(UUID.randomUUID(), time, time, traceId, 88L, 7L, "张三", "WEB", null, null,
            "sls_order", "1001", "UPDATE", new String[]{"amount"}, changes, "{}");
    }
}
