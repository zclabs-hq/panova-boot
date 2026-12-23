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

import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceRegistry;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionRegistry;
import cn.zclabs.panova.modules.log.api.dto.DataChangeHistoryItemDTO;
import cn.zclabs.panova.modules.log.application.assembler.LogDataChangeAssemblerImpl;
import cn.zclabs.panova.modules.log.application.guard.LogFieldChangeSanitizer;
import cn.zclabs.panova.modules.log.application.guard.LogQueryGuard;
import cn.zclabs.panova.modules.log.domain.entity.LogDataChange;
import cn.zclabs.panova.modules.log.domain.model.LogQueryScope;
import cn.zclabs.panova.modules.log.domain.repository.LogDataChangeRepository;
import cn.zclabs.panova.modules.sales.controller.vo.order.SalesOrderVO;
import cn.zclabs.panova.modules.sales.domain.constants.SalesDataResources;
import cn.zclabs.panova.modules.sales.infrastructure.persistence.dataobject.SalesOrderDO;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 单据履历查询的时间窗校验
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-05
 */
class LogDataChangeHistoryApiServiceTest {

    /**
     * 为履历查询提供可控记录的仓储替身
     */
    private final LogDataChangeRepository repository = mock(LogDataChangeRepository.class);

    /**
     * 被测日志可见范围校验器
     */
    private final LogQueryGuard guard = mock(LogQueryGuard.class);

    /**
     * 被测数据变更履历接口实现
     */
    private final LogDataChangeHistoryApiService api = new LogDataChangeHistoryApiService(repository, guard,
        new LogDataChangeAssemblerImpl(), LogFieldChangeSanitizer.passThrough());

    @Test
    void rejectsInvertedRange() {
        Instant now = Instant.now();
        BizException exception = assertThrows(BizException.class,
            () -> api.listByRow("sys_user", 1L, List.of(now, now.minus(1, ChronoUnit.DAYS))));
        assertEquals("log.query.range.invalid", exception.getMessageKey());
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsRangeOverNinetyDays() {
        Instant to = Instant.now();
        BizException exception = assertThrows(BizException.class,
            () -> api.listByRow("sys_user", 1L, List.of(to.minus(91, ChronoUnit.DAYS), to)));
        assertEquals("log.query.range.too-long", exception.getMessageKey());
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsEqualBounds() {
        Instant end = Instant.parse("2026-09-22T00:00:00Z");
        BizException exception = assertThrows(BizException.class,
            () -> api.listByRow("sys_user", 1L, List.of(end, end)));
        assertEquals("log.query.range.invalid", exception.getMessageKey());
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsFractionPastNinetyDays() {
        Instant end = Instant.parse("2026-09-22T00:00:00Z");
        BizException exception = assertThrows(BizException.class,
            () -> api.listByRow("sys_user", 1L, List.of(end.minus(90, ChronoUnit.DAYS).minusNanos(1), end)));
        assertEquals("log.query.range.too-long", exception.getMessageKey());
        verifyNoInteractions(repository);
    }

    @Test
    void emptyRangeUsesNinetyDays() {
        when(guard.currentScope()).thenReturn(LogQueryScope.tenant(1L));
        when(repository.findDataChangeByRow(eq("sys_user"), eq(1L), any(), any())).thenReturn(List.of());

        api.listByRow("sys_user", 1L, null);

        ArgumentCaptor<List<Instant>> range = ArgumentCaptor.captor();
        verify(repository).findDataChangeByRow(eq("sys_user"), eq(1L), range.capture(), any());
        assertEquals(90, ChronoUnit.DAYS.between(range.getValue().get(0), range.getValue().get(1)));
    }

    @Test
    void listByRowFiltersHiddenColumnsFromChangedFieldsAndRawChanges() {
        DataResourceRegistry dataResourceRegistry = mock(DataResourceRegistry.class);
        when(dataResourceRegistry.findByTableName("sls_order")).thenReturn(Optional.of(
            DataResourceMetadata.builder()
                .code(SalesDataResources.ORDER)
                .labelKey("data-resource.sales.order")
                .tableName("sls_order")
                .entityType(SalesOrderDO.class)
                .build()));
        FieldPermissionRegistry fieldRegistry = new FieldPermissionRegistry(List.of(SalesOrderVO.class));
        FieldPermissionAuthorizer authorizer = resourceCode -> Map.of("amount", FieldPermissionLevel.HIDDEN);
        LogDataChangeHistoryApiService filteredApi = new LogDataChangeHistoryApiService(
            repository,
            guard,
            new LogDataChangeAssemblerImpl(),
            new LogFieldChangeSanitizer(dataResourceRegistry, fieldRegistry, authorizer));

        Instant now = Instant.now();
        String rawChanges = "[{\"field\":\"amount\",\"before\":100,\"after\":200,\"masked\":false,\"value_type\":\"number\"},"
            + "{\"field\":\"remark\",\"before\":\"A\",\"after\":\"B\",\"masked\":false,\"value_type\":\"string\"}]";
        LogDataChange row = new LogDataChange(UUID.randomUUID(), now, now, "trace", 9L, 42L, "业务员", "WEB", null, null,
            "sls_order", "501", "UPDATE", new String[]{"amount", "remark"}, rawChanges, "{}");
        when(guard.currentScope()).thenReturn(LogQueryScope.tenant(9L));
        when(repository.findDataChangeByRow(eq("sls_order"), eq(501L), any(), any())).thenReturn(List.of(row));

        List<DataChangeHistoryItemDTO> items = filteredApi.listByRow("sls_order", 501L, null);

        assertEquals(1, items.size());
        DataChangeHistoryItemDTO item = items.getFirst();
        assertEquals(List.of("remark"), item.getChangedFields());
        assertFalse(item.getChanges().contains("\"amount\""));
        assertTrue(item.getChanges().contains("\"remark\""));
    }

    @Test
    void listByRowReturnsEmptyJsonArrayWhenRawChangesIsEmptyOrMalformedAndHiddenColumnsExist() {
        DataResourceRegistry dataResourceRegistry = mock(DataResourceRegistry.class);
        when(dataResourceRegistry.findByTableName("sls_order")).thenReturn(Optional.of(
            DataResourceMetadata.builder()
                .code(SalesDataResources.ORDER)
                .labelKey("data-resource.sales.order")
                .tableName("sls_order")
                .entityType(SalesOrderDO.class)
                .build()));
        FieldPermissionRegistry fieldRegistry = new FieldPermissionRegistry(List.of(SalesOrderVO.class));
        FieldPermissionAuthorizer authorizer = resourceCode -> Map.of("amount", FieldPermissionLevel.HIDDEN);
        LogDataChangeHistoryApiService filteredApi = new LogDataChangeHistoryApiService(
            repository,
            guard,
            new LogDataChangeAssemblerImpl(),
            new LogFieldChangeSanitizer(dataResourceRegistry, fieldRegistry, authorizer));

        Instant now = Instant.now();
        LogDataChange malformed = new LogDataChange(UUID.randomUUID(), now, now, "trace", 9L, 42L, "业务员", "WEB", null,
            null, "sls_order", "502", "UPDATE", new String[]{"amount"}, "{\"field\":\"amount\",\"before\":999", "{}");
        LogDataChange emptyArray = new LogDataChange(UUID.randomUUID(), now, now, "trace", 9L, 42L, "业务员", "WEB", null,
            null, "sls_order", "503", "UPDATE", new String[]{"amount"}, "[]", "{}");
        when(guard.currentScope()).thenReturn(LogQueryScope.tenant(9L));
        when(repository.findDataChangeByRow(eq("sls_order"), eq(502L), any(), any()))
            .thenReturn(List.of(malformed, emptyArray));

        List<DataChangeHistoryItemDTO> items = filteredApi.listByRow("sls_order", 502L, null);

        assertEquals(2, items.size());
        assertEquals("[]", items.getFirst().getChanges());
        assertEquals("[]", items.get(1).getChanges());
    }

    @Test
    void listByRowSanitizesExtFieldsAndDropsMalformedValues() {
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
        LogDataChangeHistoryApiService filteredApi = new LogDataChangeHistoryApiService(
            repository,
            guard,
            new LogDataChangeAssemblerImpl(),
            new LogFieldChangeSanitizer(dataResourceRegistry, fieldRegistry, authorizer));

        Instant now = Instant.now();
        String rawChanges = "[{\"field\":\"ext_fields\",\"before\":{\"season\":\"A\",\"secret_cost\":1},"
            + "\"after\":{\"season\":\"B\",\"secret_cost\":2},\"masked\":false,\"value_type\":\"json\"}]";
        String badExt = "[{\"field\":\"ext_fields\",\"before\":\"{broken\",\"after\":\"{broken\","
            + "\"masked\":false,\"value_type\":\"json\"}]";
        LogDataChange row = new LogDataChange(UUID.randomUUID(), now, now, "trace", 9L, 42L, "业务员", "WEB", null, null,
            "sls_order", "504", "UPDATE", new String[]{"ext_fields"}, rawChanges, "{}");
        LogDataChange malformed = new LogDataChange(UUID.randomUUID(), now, now, "trace", 9L, 42L, "业务员", "WEB", null,
            null, "sls_order", "504", "UPDATE", new String[]{"ext_fields"}, badExt, "{}");
        String hiddenOnly = """
            [{"field":"extFields","before":{"season":"A","secret_cost":1},"after":{"season":"A","secret_cost":2}},
             {"field":"remark","after":"A","value_type":"string","before_present":false}]
            """;
        LogDataChange mixed = new LogDataChange(UUID.randomUUID(), now, now, "trace", 9L, 42L, "业务员", "WEB", null,
            null, "sls_order", "504", "UPDATE", new String[]{"extFields", "remark"}, hiddenOnly, "{}");
        when(guard.currentScope()).thenReturn(LogQueryScope.tenant(9L));
        when(repository.findDataChangeByRow(eq("sls_order"), eq(504L), any(), any()))
            .thenReturn(List.of(row, malformed, mixed));

        List<DataChangeHistoryItemDTO> items = filteredApi.listByRow("sls_order", 504L, null);
        assertEquals(List.of("ext_fields"), items.getFirst().getChangedFields());
        assertTrue(items.getFirst().getChanges().contains("season"));
        assertFalse(items.getFirst().getChanges().contains("secret_cost"));
        assertTrue(items.get(1).getChangedFields().isEmpty());
        assertEquals("[]", items.get(1).getChanges());
        assertEquals(List.of("remark"), items.get(2).getChangedFields());
        assertFalse(items.get(2).getChanges().contains("extFields"));
        assertTrue(items.get(2).getChanges().contains("\"before_present\":false"));
        assertTrue(items.get(2).getChanges().contains("\"value_type\":\"string\""));
        assertEquals(hiddenOnly, mixed.changes());
    }
}
