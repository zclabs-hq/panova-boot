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

package cn.zclabs.panova.infrastructure.tablefilter.registry;

import cn.dev33.satoken.annotation.SaMode;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import cn.zclabs.panova.common.context.BackgroundIdentity;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.filter.FilterSubmitTarget;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.infrastructure.tablefilter.TableFilterIgnore;
import cn.zclabs.panova.modules.system.application.dto.user.platform.SysPlatformUserQueryDTO;
import cn.zclabs.panova.modules.system.application.service.SysPlatformUserService;
import cn.zclabs.panova.modules.system.controller.SysPlatformUserController;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticApplicationContext;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;

/**
 * 验证字段目录与 SQL 语句映射的独立规则
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-07
 */
class FilterableTableTest {

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new Configuration(), ""), OrderDO.class);
    }

    @Test
    void catalogExcludesIgnoredFieldsFromFilterCapabilities() {
        List<FilterFieldDefinition> fields = FilterFieldCatalog.catalog(OrderQuery.class, true);
        FilterFieldDefinition status = find(fields, "status");
        FilterFieldDefinition manual = find(fields, "manualCondition");
        assertEquals(FilterSubmitTarget.FILTER, status.submitTarget());
        assertTrue(status.sortable());
        assertEquals(FilterSubmitTarget.QUERY, manual.submitTarget());
        assertFalse(manual.sortable());
        assertFalse(manual.advancedFilterable());
    }

    @Test
    void parserPrefersRootAndRequiresAsForJoin() {
        FilterStatement statement = FilterStatementParser.parse("demo.page",
            "SELECT o.status, c.status, c.name AS customer_name FROM filterable_order o "
                + "JOIN customer c ON c.id = o.customer_id", true, false);
        assertEquals("o.status", statement.column("status"));
        assertEquals("c.name", statement.column("customerName"));
        assertEquals(null, statement.column("name"));
    }

    @Test
    void parserMarksConflictingAliasesButAllowsSameColumn() {
        FilterStatement conflict = FilterStatementParser.parse("demo.page",
            "SELECT c.name AS customer_name, d.name AS customer_name FROM filterable_order o "
                + "JOIN customer c ON c.id = o.customer_id JOIN other d ON d.id = o.id", true, false);
        assertTrue(conflict.ambiguous().contains("customerName"));
        FilterStatement same = FilterStatementParser.parse("demo.page",
            "SELECT c.name AS customer_name, c.name AS customer_name FROM filterable_order o "
                + "JOIN customer c ON c.id = o.customer_id", true, false);
        assertEquals("c.name", same.column("customerName"));
    }

    @Test
    void parserUsesOuterPhysicalRootAfterCte() {
        FilterStatement statement = FilterStatementParser.parse("demo.page",
            "WITH x AS (SELECT 1) SELECT o.id FROM filterable_order o", true, false);
        assertEquals("o.id", statement.column("id"));
    }

    @Test
    void backgroundTaskUsesTheSamePermissionMatchingAsHttpRequests() {
        var table = FilterableTableDefinition.builder().tableKey("demo").workspaceType(WorkspaceType.TENANT)
            .permissions(List.of("demo:order:page")).build();
        var registry = spy(new FilterableTableRegistry(null));
        doReturn(table).when(registry).require("demo");
        var user = UserContext.builder().userId(7L).timeZone(TimeZones.DEFAULT_ID).build();

        BackgroundIdentity.runInWorkspace("export", 10L, () -> {
            var allowed = BackgroundIdentity.callAsInitiator(user, List.of("demo:order:*"),
                () -> registry.requireAccessible("demo"));
            assertEquals(table, allowed);

            assertThrows(BizException.class, () -> BackgroundIdentity.callAsInitiator(user, List.of("demo:file:*"),
                () -> registry.requireAccessible("demo")));
        });
    }

    @Test
    void orModeAllowsAnyDeclaredPermission() {
        var table = FilterableTableDefinition.builder()
            .tableKey("demo")
            .workspaceType(WorkspaceType.PLATFORM)
            .permissions(List.of("sys:user:page", "sys:tenant:create", "sys:tenant-user:add"))
            .permissionMode(SaMode.OR)
            .build();
        var registry = spy(new FilterableTableRegistry(null));
        doReturn(table).when(registry).require("demo");
        var user = UserContext.builder().userId(7L).timeZone(TimeZones.DEFAULT_ID).build();

        BackgroundIdentity.runAsPlatform("export", () -> {
            var createAllowed = BackgroundIdentity.callAsInitiator(user, List.of("sys:tenant:create"),
                () -> registry.requireAccessible("demo"));
            assertEquals(table, createAllowed);

            var addMemberAllowed = BackgroundIdentity.callAsInitiator(user, List.of("sys:tenant-user:add"),
                () -> registry.requireAccessible("demo"));
            assertEquals(table, addMemberAllowed);

            assertThrows(BizException.class, () -> BackgroundIdentity.callAsInitiator(user, List.of("demo:file:*"),
                () -> registry.requireAccessible("demo")));
        });
    }

    @Test
    void scannerReadsMultiplePermissionsAndOrModeFromPlatformUserPage() throws NoSuchMethodException {
        RequestMappingHandlerMapping mapping = new RequestMappingHandlerMapping();
        mapping.setApplicationContext(new StaticApplicationContext());
        var controller = new SysPlatformUserController(mock(SysPlatformUserService.class));
        var method = SysPlatformUserController.class.getMethod("page", SysPlatformUserQueryDTO.class);
        mapping.registerMapping(
            RequestMappingInfo.paths("/sys/platform-user/page").methods(RequestMethod.POST).build(),
            controller, method);

        List<FilterableTableDefinition> tables = FilterableTableScanner.scan(List.of(mapping));
        assertEquals(1, tables.size());
        FilterableTableDefinition scanned = tables.getFirst();
        assertEquals(List.of("sys:user:page", "sys:tenant:create", "sys:tenant-user:add"), scanned.permissions());
        assertEquals(SaMode.OR, scanned.permissionMode());
    }

    /**
     * 查找测试字段
     *
     * @param fields 字段目录
     * @param key 字段标识
     * @return {@link FilterFieldDefinition} 字段定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private static FilterFieldDefinition find(List<FilterFieldDefinition> fields, String key) {
        return fields.stream().filter(field -> key.equals(field.fieldKey())).findFirst().orElseThrow();
    }

    @SuppressWarnings("unused")
    private static class OrderQuery {
        /** 状态 */
        private Integer status;
        /** 手写查询条件 */
        @TableFilterIgnore
        private String manualCondition;
    }

    @SuppressWarnings("unused")
    @TableName("filterable_order")
    private static class OrderDO {
        /** 主键 */
        @TableId
        private Long id;
        /** 状态 */
        private Integer status;
        /** 客户编号 */
        private Long customerId;
    }
}
