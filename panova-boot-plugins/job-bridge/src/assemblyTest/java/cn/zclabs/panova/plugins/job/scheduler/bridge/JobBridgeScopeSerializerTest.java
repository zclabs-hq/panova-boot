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

package cn.zclabs.panova.plugins.job.scheduler.bridge;

import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.DataScopeType;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.filter.FilterExpression;
import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.datascope.DataScopeAction;
import cn.zclabs.panova.infrastructure.datascope.DataScopeRuntimeProvider;
import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeAssignment;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlCondition;
import cn.zclabs.panova.infrastructure.tablefilter.compile.ResourceFilterCompiler;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterLimits;
import cn.zclabs.panova.plugins.job.scheduler.bridge.constants.JobDataResources;
import cn.zclabs.panova.plugins.job.scheduler.bridge.scope.JobBridgeScopeHeader;
import cn.zclabs.panova.plugins.job.scheduler.bridge.scope.JobBridgeScopeHeader.FilterNode;
import cn.zclabs.panova.plugins.job.scheduler.bridge.scope.JobBridgeScopeHeader.ScopeMode;
import cn.zclabs.panova.plugins.job.scheduler.bridge.scope.JobBridgeScopeSerializer;
import cn.zclabs.panova.plugins.job.scheduler.bridge.spi.JobDataResourceProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.ObjectProvider;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * 验证 {@link JobBridgeScopeSerializer} 如何识别平台身份、合并角色授权、传递筛选条件并检查写权限
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
class JobBridgeScopeSerializerTest {

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void rejectsTenantWorkspaceAndNonPositiveUsers() {
        JobBridgeScopeSerializer serializer = new JobBridgeScopeSerializer(providerOf(null), providerOf(null));
        bindPlatformUser(101L);
        WorkspaceTestSupport.enter(9L);

        assertThatThrownBy(serializer::assertPlatformUser)
            .isInstanceOf(BizException.class)
            .satisfies(ex -> assertThat(((BizException) ex).getResultCode())
                .isEqualTo(ResultCode.API_PERMISSION_DENIED));

        WorkspaceTestSupport.enter(null);
        bindPlatformUser(0L);
        assertThatThrownBy(serializer::assertPlatformUser)
            .isInstanceOf(BizException.class)
            .satisfies(ex -> assertThat(((BizException) ex).getResultCode())
                .isEqualTo(ResultCode.API_PERMISSION_DENIED));
    }

    @Test
    void foldsAllAndCustomAndUnsupportedAssignmentsIntoHeader() {
        DataScopeRuntimeProvider runtimeProvider = mock(DataScopeRuntimeProvider.class);
        when(runtimeProvider.listAssignments(JobDataResources.EXECUTOR, DataScopeAction.READ)).thenReturn(List.of(
            new DataScopeAssignment(DataScopeType.SELF, List.of(), null),
            new DataScopeAssignment(DataScopeType.ALL, List.of(), null)));
        when(runtimeProvider.listAssignments(JobDataResources.EXECUTOR, DataScopeAction.WRITE)).thenReturn(List.of());

        FilterExpression.Rule groupRule = new FilterExpression.Rule();
        groupRule.setFieldKey("jobGroup");
        groupRule.setOperator(FilterOperator.EQ);
        groupRule.setValue(3);
        FilterExpression.Group customGroup = new FilterExpression.Group();
        customGroup.setLogic(FilterExpression.Logic.AND);
        customGroup.setChildren(List.of(groupRule));

        FilterExpression.Rule bogusRule = new FilterExpression.Rule();
        bogusRule.setFieldKey("jobGroup");
        bogusRule.setOperator(FilterOperator.EQ);
        bogusRule.setValue(9);
        FilterExpression.Group invalidAllFilter = new FilterExpression.Group();
        invalidAllFilter.setLogic(FilterExpression.Logic.AND);
        invalidAllFilter.setChildren(List.of(bogusRule));

        when(runtimeProvider.listAssignments(JobDataResources.TASK, DataScopeAction.READ)).thenReturn(List.of(
            new DataScopeAssignment(DataScopeType.ALL, List.of(), invalidAllFilter),
            new DataScopeAssignment(DataScopeType.CUSTOM_FILTER, List.of(), customGroup)));
        when(runtimeProvider.listAssignments(JobDataResources.TASK, DataScopeAction.WRITE)).thenReturn(List.of(
            new DataScopeAssignment(DataScopeType.ALL, List.of(), null)));
        when(runtimeProvider.listAssignments(JobDataResources.EXECUTION, DataScopeAction.READ)).thenReturn(List.of(
            new DataScopeAssignment(DataScopeType.DEPT, List.of(), null)));
        when(runtimeProvider.listAssignments(JobDataResources.EXECUTION, DataScopeAction.WRITE)).thenReturn(List.of(
            new DataScopeAssignment(DataScopeType.ALL, List.of(), null)));

        bindPlatformUser(101L);
        JobBridgeScopeSerializer serializer = new JobBridgeScopeSerializer(providerOf(runtimeProvider), providerOf(null));
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(true);
            stp.when(() -> StpUtil.hasPermission(JobBridgeScopeSerializer.EXECUTOR_UPDATE_PERMISSION)).thenReturn(true);

            JobBridgeScopeHeader header = serializer.buildHeader();
            assertThat(header.executor().read().mode()).isEqualTo(ScopeMode.ALL);
            assertThat(header.executor().write().mode()).isEqualTo(ScopeMode.NONE);
            assertThat(header.task().read().mode()).isEqualTo(ScopeMode.CUSTOM);
            assertThat(header.task().read().filters()).hasSize(1);
            assertThat(header.task().read().filters().getFirst().children().getFirst().fieldKey()).isEqualTo("jobGroup");
            assertThat(header.task().write().mode()).isEqualTo(ScopeMode.ALL);
            assertThat(header.execution().read().mode()).isEqualTo(ScopeMode.NONE);
            assertThat(header.canUseExternalTriggerAddress()).isTrue();

            assertThatThrownBy(() -> serializer.requireWritableScope(header, JobDataResources.EXECUTOR))
                .isInstanceOf(BizException.class)
                .satisfies(ex -> assertThat(((BizException) ex).getResultCode())
                    .isEqualTo(ResultCode.DATA_SCOPE_RUNTIME_DENIED));
            serializer.requireWritableScope(header, JobDataResources.TASK);

            String json = JsonUtils.toJson(header);
            JobBridgeScopeHeader decoded = JsonUtils.fromJson(json, JobBridgeScopeHeader.class);
            assertThat(decoded).isNotNull();
            assertThat(decoded.task().read().mode()).isEqualTo(ScopeMode.CUSTOM);
            assertThat(decoded.canUseExternalTriggerAddress()).isTrue();
        }
    }

    @Test
    void alignsTenLayerDepthWithResourceFilterCompilerAndNeverDropsDeepRestrictions() {
        DataResourceMetadata taskResource = new JobDataResourceProvider().provide().stream()
            .filter(meta -> JobDataResources.TASK.equals(meta.code()))
            .findFirst()
            .orElseThrow();
        assertThat(taskResource.workspace()).isEqualTo(WorkspaceType.PLATFORM);

        // 构造主条件，jobGroup >= 1 AND 十层嵌套分组内的 jobGroup = 1
        FilterExpression.Group deepFilter = andGroup(
            rule("jobGroup", FilterOperator.GTE, 1),
            nestedGroup(9, FilterExpression.Logic.AND, rule("jobGroup", FilterOperator.EQ, 1)));

        // 1. 当生效嵌套上限为 10 时，主系统校验通过且桥接必须完整保留全部层级条件
        TableFilterLimits tenLayerLimits = new TableFilterLimits(10, 200, 10, 500);
        ResourceFilterCompiler mainCompiler = new ResourceFilterCompiler(providerOf(() -> tenLayerLimits));
        SqlCondition mainSql = mainCompiler.validateResourceCondition(taskResource, deepFilter);
        assertThat(mainSql.isNoRows()).isFalse();
        assertThat(mainSql.params()).containsExactly(1, 1);

        DataScopeRuntimeProvider runtimeProvider = mock(DataScopeRuntimeProvider.class);
        when(runtimeProvider.listAssignments(JobDataResources.TASK, DataScopeAction.READ)).thenReturn(List.of(
            new DataScopeAssignment(DataScopeType.CUSTOM_FILTER, List.of(), deepFilter)));

        bindPlatformUser(101L);
        JobBridgeScopeSerializer tenLayerSerializer = new JobBridgeScopeSerializer(
            providerOf(runtimeProvider), providerOf(() -> tenLayerLimits));
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(false);

            JobBridgeScopeHeader header = tenLayerSerializer.buildHeader();
            assertThat(header.task().read().mode()).isEqualTo(ScopeMode.CUSTOM);
            FilterNode root = header.task().read().filters().getFirst();
            assertThat(root.children()).hasSize(2);
            assertThat(countRuleNodes(root)).isEqualTo(2);
            assertThat(maxGroupDepth(root)).isEqualTo(10);
        }

        // 2. 当生效嵌套上限为默认 5 层时，十层嵌套分支必须整支拒绝（NONE），绝不能丢弃深层规则后只剩 jobGroup >= 1
        JobBridgeScopeSerializer defaultLimitSerializer = new JobBridgeScopeSerializer(
            providerOf(runtimeProvider), providerOf(null));
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(false);

            JobBridgeScopeHeader header = defaultLimitSerializer.buildHeader();
            assertThat(header.task().read().mode()).isEqualTo(ScopeMode.NONE);
            assertThat(header.task().read().filters()).isEmpty();
        }
    }

    @Test
    void rejectsWholeBranchOnOverLimitOrIllegalNodesWhilePreservingValidRoleBranches() {
        TableFilterLimits maxLimits = new TableFilterLimits(10, 200, 10, 500);
        FilterExpression.Group elevenLayers = andGroup(
            rule("jobGroup", FilterOperator.GTE, 1),
            nestedGroup(10, FilterExpression.Logic.OR, rule("jobGroup", FilterOperator.EQ, 1)));
        FilterExpression.Group orWithMalformedChild = orGroup(
            rule("jobGroup", FilterOperator.EQ, 2),
            andGroup());
        FilterExpression.Group nullChildGroup = new FilterExpression.Group();
        nullChildGroup.setLogic(FilterExpression.Logic.AND);
        List<FilterExpression> withNull = new ArrayList<>();
        withNull.add(rule("jobGroup", FilterOperator.EQ, 3));
        withNull.add(null);
        nullChildGroup.setChildren(withNull);

        FilterExpression.Group missingOperator = andGroup(
            rule("jobGroup", FilterOperator.EQ, 4),
            rule("jobGroup", null, 5));
        FilterExpression.Group blankField = andGroup(
            rule("jobGroup", FilterOperator.EQ, 4),
            rule(" ", FilterOperator.EQ, 5));
        FilterExpression.Group tooManyRules = new FilterExpression.Group();
        tooManyRules.setLogic(FilterExpression.Logic.OR);
        tooManyRules.setChildren(IntStream.rangeClosed(1, 201)
            .mapToObj(index -> (FilterExpression) rule("jobGroup", FilterOperator.EQ, index))
            .toList());
        FilterExpression.Group tooManyMultiValues = andGroup(
            rule("jobGroup", FilterOperator.IN, IntStream.rangeClosed(1, 501).boxed().toList()));

        FilterExpression.Group validRoleBranch = andGroup(rule("jobGroup", FilterOperator.EQ, 7));

        bindPlatformUser(101L);
        DataScopeRuntimeProvider runtimeProvider = mock(DataScopeRuntimeProvider.class);
        JobBridgeScopeSerializer serializer = new JobBridgeScopeSerializer(
            providerOf(runtimeProvider), providerOf(() -> maxLimits));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(false);

            // 单个非法/超限分支在无其他有效角色时折叠为 NONE
            for (FilterExpression.Group bad : List.of(
                elevenLayers, orWithMalformedChild, nullChildGroup, missingOperator, blankField, tooManyRules, tooManyMultiValues)) {
                when(runtimeProvider.listAssignments(JobDataResources.TASK, DataScopeAction.READ))
                    .thenReturn(List.of(new DataScopeAssignment(DataScopeType.CUSTOM_FILTER, List.of(), bad)));
                JobBridgeScopeHeader header = serializer.buildHeader();
                assertThat(header.task().read().mode()).isEqualTo(ScopeMode.NONE);
                assertThat(header.task().read().filters()).isEmpty();
            }

            // 多角色并集时角色 A 非法整支丢弃，角色 B 有效保留
            when(runtimeProvider.listAssignments(JobDataResources.TASK, DataScopeAction.READ)).thenReturn(List.of(
                new DataScopeAssignment(DataScopeType.CUSTOM_FILTER, List.of(), elevenLayers),
                new DataScopeAssignment(DataScopeType.CUSTOM_FILTER, List.of(), validRoleBranch)));
            JobBridgeScopeHeader multiRoleCustom = serializer.buildHeader();
            assertThat(multiRoleCustom.task().read().mode()).isEqualTo(ScopeMode.CUSTOM);
            assertThat(multiRoleCustom.task().read().filters()).hasSize(1);
            assertThat(multiRoleCustom.task().read().filters().getFirst().children().getFirst().value()).isEqualTo(7);

            // 多角色并集时角色 A 非法且角色 B 为 ALL 折叠为 ALL
            when(runtimeProvider.listAssignments(JobDataResources.TASK, DataScopeAction.READ)).thenReturn(List.of(
                new DataScopeAssignment(DataScopeType.CUSTOM_FILTER, List.of(), orWithMalformedChild),
                new DataScopeAssignment(DataScopeType.ALL, List.of(), null)));
            JobBridgeScopeHeader multiRoleAll = serializer.buildHeader();
            assertThat(multiRoleAll.task().read().mode()).isEqualTo(ScopeMode.ALL);
        }
    }

    private static FilterExpression.Rule rule(String fieldKey, FilterOperator operator, Object value) {
        FilterExpression.Rule rule = new FilterExpression.Rule();
        rule.setFieldKey(fieldKey);
        rule.setOperator(operator);
        rule.setValue(value);
        return rule;
    }

    private static FilterExpression.Group andGroup(FilterExpression... children) {
        FilterExpression.Group group = new FilterExpression.Group();
        group.setLogic(FilterExpression.Logic.AND);
        group.setChildren(List.of(children));
        return group;
    }

    private static FilterExpression.Group orGroup(FilterExpression... children) {
        FilterExpression.Group group = new FilterExpression.Group();
        group.setLogic(FilterExpression.Logic.OR);
        group.setChildren(List.of(children));
        return group;
    }

    private static FilterExpression.Group nestedGroup(int extraLevels, FilterExpression.Logic logic, FilterExpression leaf) {
        FilterExpression current = leaf;
        for (int i = 0; i < extraLevels; i++) {
            FilterExpression.Group wrapper = new FilterExpression.Group();
            wrapper.setLogic(logic);
            wrapper.setChildren(List.of(current));
            current = wrapper;
        }
        return (FilterExpression.Group) current;
    }

    private static int countRuleNodes(FilterNode node) {
        if ("RULE".equals(node.nodeType())) {
            return 1;
        }
        return node.children().stream().mapToInt(JobBridgeScopeSerializerTest::countRuleNodes).sum();
    }

    private static int maxGroupDepth(FilterNode node) {
        if (!"GROUP".equals(node.nodeType())) {
            return 0;
        }
        int childMax = node.children().stream()
            .filter(child -> "GROUP".equals(child.nodeType()))
            .mapToInt(JobBridgeScopeSerializerTest::maxGroupDepth)
            .max()
            .orElse(0);
        return 1 + childMax;
    }

    private static void bindPlatformUser(long userId) {
        UserContext user = UserContext.builder()
            .userId(userId)
            .account("admin")
            .timeZone(TimeZones.DEFAULT_ID)
            .session(UserContext.Session.workspace(null))
            .build();
        UserContextHolder.set(user);
    }

    private static <T> ObjectProvider<T> providerOf(T instance) {
        return new ObjectProvider<>() {
            @Override
            public T getObject() {
                return instance;
            }

            @Override
            public T getObject(Object... args) {
                return instance;
            }

            @Override
            public T getIfAvailable() {
                return instance;
            }

            @Override
            public T getIfUnique() {
                return instance;
            }

            @Override
            public Stream<T> stream() {
                return instance == null ? Stream.empty() : Stream.of(instance);
            }
        };
    }
}
