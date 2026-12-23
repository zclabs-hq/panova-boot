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

package cn.zclabs.panova.infrastructure.datascope.registry;

import cn.zclabs.panova.infrastructure.datascope.DataScopeColumn;
import cn.zclabs.panova.infrastructure.datascope.DataScopeOwnershipField;
import cn.zclabs.panova.infrastructure.datascope.DataScopeTable;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTable;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTableRegistry;
import cn.zclabs.panova.plugins.job.scheduler.bridge.spi.JobDataResourceProvider;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * 数据资源由 DO 显式声明，归属列缺失和重复资源会阻止注册
 * @since 1.0.0 - 2026-02-22
 */
class DataResourceRegistryTest {

    @Test
    void unannotatedTableIsNotRegistered() {
        assertTrue(registry(UnregisteredDO.class).list().isEmpty());
    }

    @Test
    void annotatedTableReadsDefaultColumnsAndFilterWhitelist() {
        DataResourceRegistry registry = registry(OrderDO.class);
        DataResourceMetadata resource = registry.requireByCode("test.order");
        assertEquals("created_by", resource.ownerColumn());
        assertEquals("org_id", resource.orgColumn());
        assertEquals("dept_id", resource.deptColumn());
        assertEquals(List.of("billType"), resource.filterFields());
        assertSame(resource, registry.findByTableName("TEST_ORDER").orElseThrow());
        assertSame(resource, registry.findByTableName("\"test_order\"").orElseThrow());
        assertEquals(List.of("test_order"), List.copyOf(registry.tableNames()));
    }

    @Test
    void specialOwnerAndUnsupportedDepartmentAreExplicit() {
        DataResourceMetadata resource = registry(SpecialOrderDO.class).requireByCode("test.special");
        assertEquals("salesman_id", resource.ownerColumn());
        assertEquals("org_id", resource.orgColumn());
        assertNull(resource.deptColumn());
    }

    @Test
    void unsupportedDepartmentHidesDepartmentOwnershipField() {
        DataResourceMetadata resource = registry(SpecialOrderDO.class).requireByCode("test.special");
        assertEquals(List.of(DataScopeOwnershipField.OWNER, DataScopeOwnershipField.ORG),
            DataScopeOwnershipField.supportedBy(resource));
    }

    @Test
    void missingRequiredColumnFailsRegistration() {
        assertThrows(IllegalStateException.class, () -> registry(MissingDeptDO.class));
    }

    @Test
    void duplicateResourceCodeFailsRegistration() {
        assertThrows(IllegalStateException.class, () -> registry(OrderDO.class, DuplicateCodeDO.class));
    }

    @Test
    void unknownFilterPropertyFailsRegistration() {
        assertThrows(IllegalStateException.class, () -> registry(UnknownFilterDO.class));
    }

    @Test
    void arrayFilterFieldFailsRegistration() {
        var error = assertThrows(IllegalStateException.class, () -> registry(ArrayFilterDO.class));
        assertTrue(error.getMessage().contains("无法映射为标量"));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(classes = Object.class)
    void invalidExplicitFilterTypeFailsRegistration(Class<?> type) {
        var resource = DataResourceMetadata.builder()
            .code("test.explicit")
            .labelKey("data-resource.test")
            .tableName("test_explicit")
            .explicitFilterFields(List.of(new DataResourceFilterField("bad", "bad_col", type)))
            .build();
        DataResourceProvider provider = () -> List.of(resource);
        var error = assertThrows(IllegalStateException.class, () -> registry(List.of(), List.of(provider)));
        assertTrue(error.getMessage().contains("无法映射为标量"));
    }

    @Test
    void enumFilterFieldIsRegistered() {
        var resource = registry(EnumFilterDO.class).requireByCode("test.enum-filter");
        assertEquals(List.of("workspaceType"), resource.filterFields());
    }

    @Test
    void schemaQualifiedPlatformResourceRequiresExplicitWorkspace() {
        var registry = registry(PlatformExecutorDO.class);
        var resource = registry.requireByCode("test.platform-executor");
        assertSame(resource, registry.findByTableName("xxl_job_group").orElseThrow());
        assertSame(resource, registry.findByTableName("public.xxl_job_group").orElseThrow());
        assertTrue(resource.supportsWorkspace(WorkspaceType.PLATFORM));
        assertFalse(resource.supportsWorkspace(WorkspaceType.TENANT));
        assertThrows(IllegalStateException.class, () -> registry(UndeclaredPlatformDO.class));
    }

    @Test
    void externalProviderRegistersJobResourcesWithoutLocalTableInfo() {
        var registry = registry(List.of(), List.of(new JobDataResourceProvider()));
        DataResourceMetadata executor = registry.requireByCode("job.executor");
        assertSame(executor, registry.findByTableName("xxl_job_group").orElseThrow());
        assertTrue(executor.supportsAuthorizationFilter());
        assertTrue(executor.filterFields().containsAll(List.of("id", "appName")));
        assertTrue(registry.requireByCode("job.task").filterFields().contains("jobGroup"));
        assertTrue(registry.requireByCode("job.execution").filterFields().contains("jobGroup"));
    }

    private static DataResourceRegistry registry(Class<?>... types) {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new Configuration(), "test");
        List<TableInfo> tables = Arrays.stream(types).map(type -> TableInfoHelper.initTableInfo(assistant, type)).toList();
        return registry(tables, List.of());
    }

    private static DataResourceRegistry registry(List<TableInfo> tables, List<DataResourceProvider> providers) {
        try (MockedStatic<TableInfoHelper> helper = mockStatic(TableInfoHelper.class, CALLS_REAL_METHODS)) {
            helper.when(TableInfoHelper::getTableInfos).thenReturn(tables);
            var registry = new DataResourceRegistry(new TenantIgnoreTableRegistry(List.of()), providers);
            registry.afterSingletonsInstantiated();
            return registry;
        }
    }

    private static class Columns {
        /** 主键 */
        @TableId
        private Long id;
        /** 归属人 */
        @TableField("created_by")
        private Long createdBy;
        /** 组织 */
        @TableField("org_id")
        private Long orgId;
        /** 部门 */
        @TableField("dept_id")
        private Long deptId;
        /** 授权筛选字段 */
        @TableField("bill_type")
        private String billType;
    }

    @TableName("test_unregistered")
    private static class UnregisteredDO extends Columns {
    }

    @TableName("test_order")
    @DataScopeTable(code = "test.order", labelKey = "data-resource.test", filterFields = "billType")
    private static class OrderDO extends Columns {
    }

    @TableName("test_duplicate")
    @DataScopeTable(code = "test.order", labelKey = "data-resource.test")
    private static class DuplicateCodeDO extends Columns {
    }

    @TableName("test_bad_filter")
    @DataScopeTable(code = "test.bad-filter", labelKey = "data-resource.test", filterFields = "missing")
    private static class UnknownFilterDO extends Columns {
    }

    @TableName("test_array_filter")
    @DataScopeTable(code = "test.array-filter", labelKey = "data-resource.test", filterFields = "tags")
    private static class ArrayFilterDO extends Columns {
        /** 非标量数组字段 */
        @TableField("tags")
        private String[] tags;
    }

    @TableName("test_enum_filter")
    @DataScopeTable(code = "test.enum-filter", labelKey = "data-resource.test", filterFields = "workspaceType")
    private static class EnumFilterDO extends Columns {
        /** 枚举筛选字段 */
        @TableField("workspace_type")
        private WorkspaceType workspaceType;
    }

    @TableName("test_special")
    @DataScopeTable(code = "test.special", labelKey = "data-resource.test", ownerProperty = "salesmanId",
        unsupportedColumns = DataScopeColumn.DEPT)
    private static class SpecialOrderDO {
        /** 主键 */
        @TableId
        private Long id;
        /** 业务员 */
        @TableField("salesman_id")
        private Long salesmanId;
        /** 组织 */
        @TableField("org_id")
        private Long orgId;
    }

    @TableName("test_missing_dept")
    @DataScopeTable(code = "test.missing-dept", labelKey = "data-resource.test")
    private static class MissingDeptDO {
        /** 主键 */
        @TableId
        private Long id;
        /** 归属人 */
        @TableField("created_by")
        private Long createdBy;
        /** 组织 */
        @TableField("org_id")
        private Long orgId;
    }
    @TenantIgnoreTable
    @TableName(value = "xxl_job_group", schema = "public")
    @DataScopeTable(code = "test.platform-executor", labelKey = "data-resource.test", workspace = WorkspaceType.PLATFORM)
    private static class PlatformExecutorDO extends Columns {
    }

    @TenantIgnoreTable
    @TableName(value = "xxl_job_group", schema = "public")
    @DataScopeTable(code = "test.undeclared-platform", labelKey = "data-resource.test")
    private static class UndeclaredPlatformDO extends Columns {
    }
}
