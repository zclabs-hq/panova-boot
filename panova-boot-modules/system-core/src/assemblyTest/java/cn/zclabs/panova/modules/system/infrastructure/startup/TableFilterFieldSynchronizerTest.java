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

package cn.zclabs.panova.modules.system.infrastructure.startup;

import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.common.filter.FilterOptionType;
import cn.zclabs.panova.common.filter.FilterSubmitTarget;
import cn.zclabs.panova.common.filter.FilterValueKind;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterFieldDefinition;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterableTableDefinition;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterableTableRegistry;
import cn.zclabs.panova.modules.system.domain.entity.SysTableFilterField;
import cn.zclabs.panova.modules.system.domain.repository.SysTableFilterFieldRepository;
import cn.zclabs.panova.modules.system.infrastructure.cache.TableFilterFieldCache;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.support.TransactionOperations;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

class TableFilterFieldSynchronizerTest {

    /** 测试表格标识 */
    private static final String TABLE_KEY = "platform.log.operation";
    /** 筛选字段仓储替身 */
    private final SysTableFilterFieldRepository repository = mock(SysTableFilterFieldRepository.class);
    /** 表格查询目录替身 */
    private final FilterableTableRegistry registry = mock(FilterableTableRegistry.class);
    /** 筛选字段缓存替身 */
    private final TableFilterFieldCache cache = mock(TableFilterFieldCache.class);
    /** 被测字段同步器 */
    private final TableFilterFieldSynchronizer synchronizer = new TableFilterFieldSynchronizer(
        repository, registry, cache, TransactionOperations.withoutTransaction());

    @Test
    void invalidatesOnlyAffectedTableAfterNewFieldsAreSaved() {
        registerFields();
        when(repository.findAll()).thenReturn(List.of());

        synchronizer.run(null);

        var order = inOrder(repository, cache);
        order.verify(repository).saveAll(argThat(fields -> fields.size() == 1 && fields.stream().anyMatch(field ->
            "EQ".equals(field.getDefaultOperator())
                && "NONE".equals(field.getValueSource())
                && field.getValueSourceKey() == null
                && field.getI18nKey() == null
                && Integer.valueOf(0).equals(field.getBasicBarVisible()))));
        order.verify(cache).evictAfterCommit(TABLE_KEY);
        verifyNoMoreInteractions(cache);
    }

    @Test
    void keepsExistingConfigurationAndCacheUntouched() {
        registerFields();
        when(repository.findAll()).thenReturn(List.of(SysTableFilterField.builder()
            .tableKey(TABLE_KEY).fieldKey("actionName").build()));

        synchronizer.run(null);

        verify(repository, never()).saveAll(anyList());
        verifyNoInteractions(cache);
    }

    @Test
    void alsoInvalidatesWhenAnotherInstanceCreatedTheFields() {
        registerFields();
        when(repository.findAll()).thenReturn(List.of());
        doThrow(new DuplicateKeyException("Concurrent initialization")).when(repository).saveAll(anyList());

        synchronizer.run(null);

        verify(cache).evictAfterCommit(TABLE_KEY);
    }

    @Test
    void queryParameterFieldStartsWithoutFilterSql() {
        FilterableTableDefinition table = mock(FilterableTableDefinition.class);
        when(table.tableKey()).thenReturn(TABLE_KEY);
        when(table.fields()).thenReturn(List.of(FilterFieldDefinition.builder()
            .fieldKey("scope").fieldName("用户范围")
            .valueKind(FilterValueKind.OPTION).optionType(FilterOptionType.NONE)
            .operators(List.of(FilterOperator.EQ)).defaultOperator(FilterOperator.EQ)
            .submitTarget(FilterSubmitTarget.QUERY)
            .advancedFilterable(false).layoutSpan(2).layoutSpanMax(2)
            .build()));
        when(registry.list()).thenReturn(List.of(table));
        when(repository.findAll()).thenReturn(List.of());

        synchronizer.run(null);

        verify(repository).saveAll(argThat(fields -> fields.size() == 1
            && fields.stream().anyMatch(field -> "QUERY".equals(field.getSubmitTarget())
            && Integer.valueOf(0).equals(field.getFilterActive()))));
    }

    private void registerFields() {
        FilterableTableDefinition table = mock(FilterableTableDefinition.class);
        when(table.tableKey()).thenReturn(TABLE_KEY);
        when(table.fields()).thenReturn(List.of(FilterFieldDefinition.builder()
            .fieldKey("actionName").fieldName("操作名称")
            .valueKind(FilterValueKind.TEXT).optionType(FilterOptionType.NONE)
            .operators(List.of(FilterOperator.EQ)).defaultOperator(FilterOperator.EQ)
            .submitTarget(FilterSubmitTarget.FILTER)
            .advancedFilterable(true).layoutSpan(2).layoutSpanMax(3)
            .build()));
        when(registry.list()).thenReturn(List.of(table));
    }
}
