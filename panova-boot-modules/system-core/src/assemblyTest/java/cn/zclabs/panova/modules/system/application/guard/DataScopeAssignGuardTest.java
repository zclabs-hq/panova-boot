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

package cn.zclabs.panova.modules.system.application.guard;

import cn.zclabs.panova.common.enums.WorkspaceType;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.DataScopeType;
import cn.zclabs.panova.modules.system.application.dto.role.SysRoleDataRuleAssignDTO;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.filter.FilterExpression;
import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceRegistry;
import cn.zclabs.panova.infrastructure.tablefilter.compile.ResourceFilterCompiler;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterLimitProvider;
import cn.zclabs.panova.modules.system.domain.repository.SysDeptRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysOrgRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantUserRepository;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * 校验资源支持的归属列、授权对象的租户归属和允许筛选的字段
 *
 * @since 1.0.0 - 2026-02-22
 */
class DataScopeAssignGuardTest {

    /** 测试数据资源 */
    private static final DataResourceMetadata RESOURCE = DataResourceMetadata.builder()
        .code("test.order")
        .labelKey("订单")
        .tableName("guard_order")
        .entityType(OrderDO.class)
        .ownerColumn("created_by")
        .orgColumn("org_id")
        .deptColumn("dept_id")
        .filterFields(List.of("billType"))
        .build();
    /** 资源目录 */
    private final DataResourceRegistry resources = mock(DataResourceRegistry.class);
    /** 组织仓储 */
    private final SysOrgRepository orgRepository = mock(SysOrgRepository.class);
    /** 部门仓储 */
    private final SysDeptRepository deptRepository = mock(SysDeptRepository.class);
    /** 租户成员仓储 */
    private final SysTenantUserRepository users = mock(SysTenantUserRepository.class);
    /** 角色与数据范围的授权校验器 */
    private final RoleAssignGuard roleAssignGuard = mock(RoleAssignGuard.class);
    /** 被测授权校验器 */
    private DataScopeAssignGuard guard;

    @BeforeEach
    void setUp() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new Configuration(), "test"), OrderDO.class);
        ResourceFilterCompiler compiler = new ResourceFilterCompiler(
            new StaticListableBeanFactory().getBeanProvider(TableFilterLimitProvider.class));
        guard = new DataScopeAssignGuard(resources, compiler, deptRepository, orgRepository, users,
            roleAssignGuard);
        when(resources.findByCode(RESOURCE.code())).thenReturn(Optional.of(RESOURCE));
        WorkspaceTestSupport.enter(1L);
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void platformResourceCanOnlyBeAssignedInPlatformWorkspace() {
        var resource = new DataResourceMetadata(RESOURCE.code(), RESOURCE.labelKey(), RESOURCE.tableName(),
            OrderDO.class, null, null, null, List.of(), WorkspaceType.PLATFORM);
        when(resources.findByCode(RESOURCE.code())).thenReturn(Optional.of(resource));
        assertThrows(BizException.class, () -> validate(DataScopeType.ALL, List.of(), null));
        WorkspaceTestSupport.enter(null);
        assertDoesNotThrow(() -> validate(DataScopeType.ALL, List.of(), null));
    }

    @Test
    void customUserOutsideTenantIsRejected() {
        assertThrows(BizException.class, () -> validate(DataScopeType.CUSTOM_USER, List.of(99L), null));
    }

    @Test
    void disabledCustomOrgIsRejected() {
        assertThrows(BizException.class, () -> validate(DataScopeType.CUSTOM_ORG, List.of(2L), null));
    }

    @Test
    void disabledCustomDeptIsRejected() {
        assertThrows(BizException.class, () -> validate(DataScopeType.CUSTOM_DEPT, List.of(5L), null));
    }

    @Test
    void enabledCustomDeptIsAccepted() {
        when(deptRepository.countEnabledByIds(Set.of(5L))).thenReturn(1);
        assertDoesNotThrow(() -> validate(DataScopeType.CUSTOM_DEPT, List.of(5L), null));
        verify(roleAssignGuard).assertScopeNotExceeding(RESOURCE.code(), "READ", DataScopeType.CUSTOM_DEPT,
            List.of(5L), Map.of());
    }

    @Test
    void noneDoesNotReadOperatorRules() {
        validate(DataScopeType.NONE, List.of(), null);
        verifyNoInteractions(roleAssignGuard);
    }

    @Test
    void validatesActionsSeparatelyWithOneOperatorLookup() {
        var read = new SysRoleDataRuleAssignDTO.Item();
        read.setResourceCode(RESOURCE.code());
        read.setScopeType("SELF");
        read.setAction("READ");
        var write = new SysRoleDataRuleAssignDTO.Item();
        write.setResourceCode(RESOURCE.code());
        write.setScopeType("SELF");
        write.setAction("WRITE");

        guard.validateRules(List.of(read, write));
        verify(roleAssignGuard).operatorRules();
        verify(roleAssignGuard).assertScopeNotExceeding(RESOURCE.code(), "READ", DataScopeType.SELF, null, Map.of());
        verify(roleAssignGuard).assertScopeNotExceeding(RESOURCE.code(), "WRITE", DataScopeType.SELF, null, Map.of());
        assertEquals("system.role-data-rule.duplicate", assertThrows(BizException.class,
            () -> guard.validateRules(List.of(read, read))).getMessageKey());
    }

    @Test
    void scopeExceedingOperatorIsRejected() {
        doThrow(BizException.i18n("system.data-scope.assign.exceed")).when(roleAssignGuard)
            .assertScopeNotExceeding(RESOURCE.code(), "READ", DataScopeType.ALL, List.of(), Map.of());
        assertThrows(BizException.class, () -> validate(DataScopeType.ALL, List.of(), null));
    }

    @Test
    void duplicateTargetsAreRejected() {
        assertThrows(BizException.class, () -> validate(DataScopeType.CUSTOM_DEPT, List.of(5L, 5L), null));
        verifyNoInteractions(deptRepository);
    }

    @Test
    void unknownResourceIsRejected() {
        when(resources.findByCode(RESOURCE.code())).thenReturn(Optional.empty());
        assertThrows(BizException.class, () -> validate(DataScopeType.SELF, List.of(), null));
    }

    @Test
    void missingDepartmentColumnRejectsDepartmentScope() {
        when(resources.findByCode(RESOURCE.code())).thenReturn(Optional.of(DataResourceMetadata.builder()
            .code(RESOURCE.code())
            .labelKey(RESOURCE.labelKey())
            .tableName(RESOURCE.tableName())
            .entityType(OrderDO.class)
            .ownerColumn("created_by")
            .orgColumn("org_id")
            .build()));
        assertThrows(BizException.class, () -> validate(DataScopeType.DEPT, List.of(), null));
    }

    @Test
    void tenantColumnOutsideResourceWhitelistIsRejected() {
        assertThrows(BizException.class, () -> validate(DataScopeType.SELF, List.of(), filter("tenantId", "1")));
    }

    @Test
    void allScopeCannotCarryFilter() {
        assertThrows(BizException.class, () -> validate(DataScopeType.ALL, List.of(), filter("billType", "STANDARD")));
    }

    @Test
    void customFilterRequiresEffectiveCondition() {
        assertThrows(BizException.class, () -> validate(DataScopeType.CUSTOM_FILTER, List.of(), null));
        assertThrows(BizException.class, () -> validate(DataScopeType.CUSTOM_FILTER, List.of(), filter("billType", "")));
    }

    @Test
    void structuralScopeCannotCarryVacantFilter() {
        assertThrows(BizException.class, () -> validate(DataScopeType.SELF, List.of(), filter("billType", "")));
    }

    @Test
    void resourceWhitelistAcceptsValidFilter() {
        assertDoesNotThrow(() -> validate(DataScopeType.CUSTOM_FILTER, List.of(), filter("billType", "STANDARD")));
    }

    private void validate(DataScopeType type, List<Long> ids, FilterExpression.Group filter) {
        SysRoleDataRuleAssignDTO.Item item = new SysRoleDataRuleAssignDTO.Item();
        item.setResourceCode(RESOURCE.code());
        item.setAction("READ");
        item.setScopeType(type.name());
        item.setScopeIds(ids);
        item.setScopeFilter(filter);
        guard.validateRules(List.of(item));
    }

    private static FilterExpression.Group filter(String key, String value) {
        FilterExpression.Rule rule = new FilterExpression.Rule();
        rule.setFieldKey(key);
        rule.setOperator(FilterOperator.EQ);
        rule.setValue(value);
        FilterExpression.Group group = new FilterExpression.Group();
        group.setLogic(FilterExpression.Logic.AND);
        group.getChildren().add(rule);
        return group;
    }

    @TableName("guard_order")
    private static class OrderDO {
        /** 主键 */
        @TableId
        private Long id;
        /** 可授权的单据类型 */
        @TableField("bill_type")
        private String billType;
    }
}
