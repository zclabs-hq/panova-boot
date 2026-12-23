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

package cn.zclabs.panova.infrastructure.datascope;

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.DataScopeType;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.filter.FilterExpression;
import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeAssignment;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceRegistry;
import cn.zclabs.panova.modules.sales.domain.constants.SalesDataResources;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 校验 {@link DataScopeOwnershipBuilder} 在保守模式下跳过不可下推的筛选规则，不将其放宽为本人归属
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
class DataScopeOwnershipBuilderTest {

    /**
     * 数据资源注册表替身
     */
    private DataResourceRegistry resourceRegistry;

    /**
     * 运行时范围提供器替身
     */
    private DataScopeRuntimeProvider runtimeProvider;

    /**
     * 被测归属范围构造器
     */
    private DataScopeOwnershipBuilder ownershipBuilder;

    @BeforeEach
    void setUp() {
        resourceRegistry = mock(DataResourceRegistry.class);
        runtimeProvider = mock(DataScopeRuntimeProvider.class);
        ownershipBuilder = new DataScopeOwnershipBuilder(resourceRegistry, runtimeProvider);

        DataResourceMetadata metadata = DataResourceMetadata.builder()
            .code(SalesDataResources.ORDER)
            .labelKey("data-resource.sales.order")
            .tableName("sls_order")
            .entityType(Object.class)
            .ownerColumn("created_by")
            .orgColumn("org_id")
            .deptColumn("dept_id")
            .filterFields(List.of("billType"))
            .workspace(WorkspaceType.TENANT)
            .build();
        when(resourceRegistry.findByCode(SalesDataResources.ORDER)).thenReturn(Optional.of(metadata));
        when(resourceRegistry.requireByCode(SalesDataResources.ORDER)).thenReturn(metadata);

        WorkspaceTestSupport.bindUser(UserContext.builder()
            .userId(99L)
            .account("staff")
            .realName("普通业务员")
            .orgIds(List.of(10L))
            .deptIds(List.of(20L))
            .timeZone("Asia/Shanghai")
            .build());
        WorkspaceTestSupport.enter(100L);
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void buildConservativeSkipsFilteredRulesWithoutWideningToSelf() {
        FilterExpression.Group filter = filterGroup();
        when(runtimeProvider.listAssignments(SalesDataResources.ORDER, DataScopeAction.READ)).thenReturn(List.of(
            new DataScopeAssignment(DataScopeType.CUSTOM_FILTER, List.of(), filter),
            new DataScopeAssignment(DataScopeType.ORG, List.of(), filter)));

        DataScopeOwnershipBuilder.AllowedOwnership onlyFiltered =
            ownershipBuilder.buildConservative(SalesDataResources.ORDER, DataScopeAction.READ);

        assertThat(onlyFiltered.unrestricted()).isFalse();
        assertThat(onlyFiltered.isEmpty()).isTrue();
        assertThat(onlyFiltered.ownerIds()).isEmpty();
        assertThat(onlyFiltered.orgIds()).isEmpty();

        // 若同时存在无筛选的普通结构规则（如 ORG），仅保留无筛选规则，仍不把含筛选规则扩成 SELF
        when(runtimeProvider.listAssignments(SalesDataResources.ORDER, DataScopeAction.READ)).thenReturn(List.of(
            new DataScopeAssignment(DataScopeType.CUSTOM_FILTER, List.of(), filter),
            new DataScopeAssignment(DataScopeType.ORG, List.of(), null)));

        DataScopeOwnershipBuilder.AllowedOwnership mixed =
            ownershipBuilder.buildConservative(SalesDataResources.ORDER, DataScopeAction.READ);

        assertThat(mixed.unrestricted()).isFalse();
        assertThat(mixed.ownerIds()).isEmpty();
        assertThat(mixed.orgIds()).containsExactly(10L);
    }

    @Test
    void buildForWritePrecheckStillAcceptsFilteredRulesWhenSqlReverifyFollows() {
        FilterExpression.Group filter = filterGroup();
        when(runtimeProvider.listAssignments(SalesDataResources.ORDER, DataScopeAction.WRITE)).thenReturn(List.of(
            new DataScopeAssignment(DataScopeType.ORG, List.of(), filter)));

        DataScopeOwnershipBuilder.AllowedOwnership precheck =
            ownershipBuilder.buildForWritePrecheck(SalesDataResources.ORDER);

        assertThat(precheck.unrestricted()).isFalse();
        assertThat(precheck.orgIds()).containsExactly(10L);
        assertThat(precheck.ownerIds()).isEmpty();
    }

    private static FilterExpression.Group filterGroup() {
        FilterExpression.Rule rule = new FilterExpression.Rule();
        rule.setFieldKey("billType");
        rule.setOperator(FilterOperator.EQ);
        rule.setValue("STANDARD");
        FilterExpression.Group group = new FilterExpression.Group();
        group.setLogic(FilterExpression.Logic.AND);
        group.setChildren(List.of(rule));
        return group;
    }
}
