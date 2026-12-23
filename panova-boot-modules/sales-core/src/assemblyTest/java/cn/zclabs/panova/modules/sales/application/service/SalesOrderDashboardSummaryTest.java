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

package cn.zclabs.panova.modules.sales.application.service;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.infrastructure.datascope.DataScopeTable;
import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeSqlParser;
import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.sensitive.DefaultUnmaskAuthorizer;
import cn.zclabs.panova.infrastructure.sensitive.UnmaskAuthorizer;
import cn.zclabs.panova.infrastructure.web.jackson.JacksonConfiguration;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import cn.zclabs.panova.modules.sales.SalesOrderTestSupport;
import cn.zclabs.panova.modules.sales.controller.SalesOrderController;
import cn.zclabs.panova.modules.sales.controller.vo.order.SalesOrderDashboardSummaryVO;
import cn.zclabs.panova.modules.sales.domain.model.SalesOrderDailyTrend;
import cn.zclabs.panova.modules.sales.domain.model.SalesOrderDashboardMetrics;
import cn.zclabs.panova.modules.sales.domain.repository.SalesOrderRepository;
import cn.zclabs.panova.modules.sales.infrastructure.persistence.dataobject.SalesOrderDO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_MOCKS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 销售订单工作台概览接口与服务测试，验证租户隔离、权限注解、数据权限边界与趋势补齐
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
class SalesOrderDashboardSummaryTest {

    /**
     * 销售订单仓储替身
     */
    private final SalesOrderRepository repository = mock(SalesOrderRepository.class);

    /**
     * 被测销售订单服务
     */
    private SalesOrderService service;

    /**
     * 按测试场景切换的字段权限配置
     */
    private java.util.Map<String, FieldPermissionLevel> permissionLevels = java.util.Map.of();

    @BeforeEach
    void setUp() {
        FieldPermissionAuthorizer authorizer = resourceCode -> permissionLevels;
        service = SalesOrderTestSupport.serviceBuilder(repository)
            .authorizer(authorizer)
            .operationLog(mock(OperationLogRecorder.class, RETURNS_MOCKS))
            .build();
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void rejectsPlatformWorkspaceSession() {
        WorkspaceTestSupport.enter(null);

        assertThatThrownBy(() -> service.getDashboardSummary())
            .isInstanceOf(BizException.class);
        verify(repository, never()).findDashboardMetrics(any());
    }

    @Test
    void aggregatesScopedMetricsAndSevenDayTrendInTenantWorkspace() {
        String userZoneId = "America/New_York";
        ZoneId userZone = TimeZones.zoneOf(userZoneId);
        WorkspaceTestSupport.bindUser(UserContext.ofSystem().withTimeZone(userZoneId));
        WorkspaceTestSupport.enter(404L);
        LocalDate today = LocalDate.now(userZone);
        Instant expectedMonthStart = today.withDayOfMonth(1).atStartOfDay(userZone).toInstant();
        Instant expectedTrendSince = today.minusDays(6L).atStartOfDay(userZone).toInstant();
        when(repository.findDashboardMetrics(eq(expectedMonthStart))).thenReturn(new SalesOrderDashboardMetrics(
            18L, 4L, 5L, 7L, 2L, 10L, new BigDecimal("98650.50")));
        when(repository.findDailyOrderTrend(eq(expectedTrendSince), eq(userZoneId))).thenReturn(List.of(
            new SalesOrderDailyTrend(today, 3L, new BigDecimal("12500.00"))));

        SalesOrderDashboardSummaryVO summary = service.getDashboardSummary();

        assertThat(summary.totalCount()).isEqualTo(18L);
        assertThat(summary.draftCount()).isEqualTo(4L);
        assertThat(summary.pendingCount()).isEqualTo(5L);
        assertThat(summary.approvedCount()).isEqualTo(7L);
        assertThat(summary.rejectedCount()).isEqualTo(2L);
        assertThat(summary.monthOrderCount()).isEqualTo(10L);
        assertThat(summary.monthAmount()).isEqualByComparingTo("98650.50");
        assertThat(summary.recentTrend()).hasSize(7);
        assertThat(summary.recentTrend().getLast().date()).isEqualTo(today.toString());
        assertThat(summary.recentTrend().getLast().orderCount()).isEqualTo(3L);
        assertThat(summary.recentTrend().getLast().amount()).isEqualByComparingTo("12500.00");
        verify(repository).findDashboardMetrics(eq(expectedMonthStart));
        verify(repository).findDailyOrderTrend(eq(expectedTrendSince), eq(userZoneId));
    }

    @Test
    void controllerRequiresSalesOrderPagePermissionAndEntityHasDataScope() throws NoSuchMethodException {
        Method method = SalesOrderController.class.getMethod("getDashboardSummary");
        SaCheckPermission permission = method.getAnnotation(SaCheckPermission.class);
        assertThat(permission).isNotNull();
        assertThat(permission.value()).containsExactly("sls:order:page");
        assertThat(SalesOrderDO.class.isAnnotationPresent(DataScopeTable.class)).isTrue();
    }

    @Test
    void dailyTrendSqlParsesForTenantAndDataScopeInterceptors() throws Exception {
        String sql = """
            SELECT CAST(created_at AT TIME ZONE ? AS DATE) AS date,
                   COUNT(*) AS order_count,
                   COALESCE(SUM(amount), 0) AS amount
            FROM sls_order
            WHERE deleted = 0
              AND created_at >= ?
            GROUP BY 1
            ORDER BY date ASC
            """;
        assertThat(CCJSqlParserUtil.parse(sql)).isNotNull();
        DataScopeSqlParser.Result parsed = DataScopeSqlParser.parse(sql, "sls_order");
        assertThat(parsed.outcome()).isEqualTo(DataScopeSqlParser.Outcome.MATCHED);
        assertThat(parsed.tableName()).isEqualTo("sls_order");
    }

    @Test
    void returnsNullAmountsWhenAmountFieldIsHidden() {
        permissionLevels = java.util.Map.of("amount", FieldPermissionLevel.HIDDEN);
        String userZoneId = "Asia/Shanghai";
        ZoneId userZone = TimeZones.zoneOf(userZoneId);
        WorkspaceTestSupport.bindUser(UserContext.ofSystem().withTimeZone(userZoneId));
        WorkspaceTestSupport.enter(404L);
        LocalDate today = LocalDate.now(userZone);
        when(repository.findDashboardMetrics(any())).thenReturn(new SalesOrderDashboardMetrics(
            12L, 3L, 2L, 6L, 1L, 5L, new BigDecimal("50000.00")));
        when(repository.findDailyOrderTrend(any(), eq(userZoneId))).thenReturn(List.of(
            new SalesOrderDailyTrend(today, 2L, new BigDecimal("8800.00"))));

        SalesOrderDashboardSummaryVO summary = service.getDashboardSummary();

        assertThat(summary.totalCount()).isEqualTo(12L);
        assertThat(summary.monthOrderCount()).isEqualTo(5L);
        assertThat(summary.monthAmount()).isNull();
        assertThat(summary.recentTrend()).hasSize(7);
        assertThat(summary.recentTrend().getLast().orderCount()).isEqualTo(2L);
        assertThat(summary.recentTrend()).allSatisfy(point -> assertThat(point.amount()).isNull());

        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();
        beanFactory.addBean("unmaskAuthorizer", new DefaultUnmaskAuthorizer());
        ObjectProvider<UnmaskAuthorizer> unmaskProvider = beanFactory.getBeanProvider(UnmaskAuthorizer.class);
        JsonMapper.Builder builder = JsonMapper.builder();
        new JacksonConfiguration().jsonMapperBuilderCustomizer(unmaskProvider).customize(builder);
        JsonMapper mapper = builder.build();

        JsonNode json = mapper.readTree(mapper.writeValueAsString(summary));
        assertThat(json.get("monthAmount").isNull()).isTrue();
        assertThat(json.get("recentTrend")).allSatisfy(pointNode -> assertThat(pointNode.get("amount").isNull()).isTrue());
    }

    @Test
    void normalizesNullAmountsToZeroWhenVisible() {
        String userZoneId = "Asia/Shanghai";
        ZoneId userZone = TimeZones.zoneOf(userZoneId);
        WorkspaceTestSupport.bindUser(UserContext.ofSystem().withTimeZone(userZoneId));
        WorkspaceTestSupport.enter(404L);
        LocalDate today = LocalDate.now(userZone);
        SalesOrderDashboardMetrics metrics = new SalesOrderDashboardMetrics(5L, 1L, 1L, 2L, 1L, 2L, null);
        SalesOrderDailyTrend trend = new SalesOrderDailyTrend(today, 2L, null);
        SalesOrderDailyTrend emptyTrend = SalesOrderDailyTrend.empty(today);

        assertThat(metrics.monthAmount()).isEqualTo(BigDecimal.ZERO);
        assertThat(trend.amount()).isEqualTo(BigDecimal.ZERO);
        assertThat(emptyTrend.date()).isEqualTo(today);
        assertThat(emptyTrend.orderCount()).isZero();
        assertThat(emptyTrend.amount()).isEqualTo(BigDecimal.ZERO);

        when(repository.findDashboardMetrics(any())).thenReturn(metrics);
        when(repository.findDailyOrderTrend(any(), eq(userZoneId))).thenReturn(List.of(trend));

        SalesOrderDashboardSummaryVO summary = service.getDashboardSummary();

        assertThat(summary.monthAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(summary.recentTrend()).hasSize(7);
        assertThat(summary.recentTrend().getLast().orderCount()).isEqualTo(2L);
        assertThat(summary.recentTrend().getLast().amount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(summary.recentTrend().subList(0, 6)).allSatisfy(point -> {
            assertThat(point.orderCount()).isZero();
            assertThat(point.amount()).isEqualByComparingTo(BigDecimal.ZERO);
        });
    }
}
