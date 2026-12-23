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

package cn.zclabs.panova.modules.system.application.service;

import cn.zclabs.panova.common.context.DataScopeContext;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.modules.system.domain.entity.SysRole;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceRegistry;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.tablefilter.compile.ResourceFilterCompiler;
import cn.zclabs.panova.modules.system.api.enums.RoleCode;
import cn.zclabs.panova.modules.system.application.assembler.SysRoleDataRuleAssemblerImpl;
import cn.zclabs.panova.modules.system.application.dto.role.SysRoleDataRuleAssignDTO;
import cn.zclabs.panova.modules.system.application.guard.DataScopeAssignGuard;
import cn.zclabs.panova.modules.system.application.guard.RoleAssignGuard;
import cn.zclabs.panova.modules.system.application.guard.UserGuard;
import cn.zclabs.panova.modules.system.controller.vo.role.SysDataResourceVO;
import cn.zclabs.panova.modules.system.controller.vo.role.SysRoleDataRuleVO;
import cn.zclabs.panova.modules.system.controller.vo.table.filter.SysTableFilterInitFieldVO;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleDataRule;
import cn.zclabs.panova.modules.system.domain.event.RoleDataRuleChangedEvent;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleDataRuleRepository;
import cn.zclabs.panova.modules.system.infrastructure.cache.DataScopeRuleCache;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.io.Serial;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_MOCKS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 物理表名仅对当前平台管理员返回，隐藏展示字段不改变资源授权规则
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@ExtendWith(MockitoExtension.class)
class SysRoleDataRuleServiceTest {

    @Mock
    private DataResourceRegistry dataResourceRegistry;

    @Mock
    private SysRoleDataRuleRepository sysRoleDataRuleRepository;

    @Mock
    private SysRoleService sysRoleService;

    @Mock
    private DataScopeAssignGuard dataScopeAssignGuard;

    @Mock
    private RoleAssignGuard roleAssignGuard;

    @Mock
    private ResourceFilterCompiler resourceFilterCompiler;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    /** 捕获提交给仓储的规则，验证保存参数不依赖物理表名 */
    @Captor
    private ArgumentCaptor<List<SysRoleDataRule>> rulesCaptor;

    /** 被测角色数据规则服务 */
    private SysRoleDataRuleService service;

    /** 检查序列化结果是否省略无权查看的字段 */
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    /** 被测普通角色，供默认 mock 返回 */
    private SysRole targetRole;

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        messages.setDefaultEncoding("UTF-8");
        new I18nUtils(messages);
        LocaleContextHolder.setLocale(Locale.SIMPLIFIED_CHINESE);
        UserContextHolder.clear();
        DataScopeContextHolder.set(DataScopeContext.unscoped());
        targetRole = new SysRole();
        targetRole.setId(7L);
        targetRole.setVersion(0);
        lenient().when(sysRoleService.requireCurrentContextRole(7L)).thenReturn(targetRole);
        lenient().when(sysRoleService.isBuiltinAdminRole(targetRole)).thenReturn(false);
        lenient().when(sysRoleService.incrementVersion(eq(7L), any(), eq(0))).thenReturn(true);
        service = new SysRoleDataRuleService(dataResourceRegistry, mock(OperationLogRecorder.class, RETURNS_MOCKS),
            sysRoleDataRuleRepository, new SysRoleDataRuleAssemblerImpl(), sysRoleService, dataScopeAssignGuard,
            roleAssignGuard, new UserGuard(), eventPublisher, resourceFilterCompiler);
        lenient().when(dataResourceRegistry.list()).thenReturn(List.of(DataResourceMetadata.builder()
            .code("sales.order")
            .labelKey("data-resource.sales.order")
            .tableName("sls_order")
            .entityType(Object.class)
            .ownerColumn("created_by")
            .orgColumn("org_id")
            .deptColumn("dept_id")
            .filterFields(List.of("billType"))
            .build()));
    }

    @AfterEach
    void tearDown() {
        LocaleContextHolder.resetLocaleContext();
        TransactionSynchronizationManager.clear();
        DataScopeContextHolder.clear();
        UserContextHolder.clear();
    }

    @Test
    void platformAdminRuleReadReturnsAllOnlyForApplicableResources() {
        WorkspaceTestSupport.enter(null);
        when(sysRoleService.isBuiltinAdminRole(targetRole)).thenReturn(true);
        when(dataResourceRegistry.list()).thenReturn(List.of(
            new DataResourceMetadata("job.executor", "执行器", "xxl_job_group", Object.class,
                null, null, null, List.of(), WorkspaceType.PLATFORM),
            new DataResourceMetadata("shared", "公共资源", "shared", Object.class,
                null, null, null, List.of(), WorkspaceType.ALL),
            new DataResourceMetadata("tenant.only", "租户资源", "tenant_only", Object.class,
                null, null, null, List.of(), WorkspaceType.TENANT)));

        List<SysRoleDataRuleVO> rules = service.listByRoleId(7L).rules();

        assertEquals(List.of("job.executor", "job.executor", "shared", "shared"),
            rules.stream().map(SysRoleDataRuleVO::getResourceCode).toList());
        assertEquals(List.of("READ", "WRITE", "READ", "WRITE"), rules.stream().map(SysRoleDataRuleVO::getAction).toList());
        assertTrue(rules.stream().allMatch(rule -> "ALL".equals(rule.getScopeType()) && rule.getRoleId().equals(7L)));
        verifyNoInteractions(sysRoleDataRuleRepository);
    }

    @Test
    void builtinScopeCannotBeOverwrittenEvenByAnEmptyRequest() {
        WorkspaceTestSupport.enter(null);
        when(sysRoleService.isBuiltinAdminRole(targetRole)).thenReturn(true);
        SysRoleDataRuleAssignDTO request = new SysRoleDataRuleAssignDTO();
        request.setRoleId(7L);
        request.setVersion(0);
        request.setRules(List.of());

        BizException error = assertThrows(BizException.class, () -> service.assign(request));

        assertEquals(ResultCode.API_PERMISSION_DENIED, error.getResultCode());
        verifyNoInteractions(sysRoleDataRuleRepository, dataScopeAssignGuard, eventPublisher);
    }

    @Test
    void tenantAdminRuleReadReturnsAllForTenantResourcesAndCannotBeOverwritten() {
        WorkspaceTestSupport.enter(9L);
        when(sysRoleService.isBuiltinAdminRole(targetRole)).thenReturn(true);
        when(dataResourceRegistry.list()).thenReturn(List.of(
            new DataResourceMetadata("job.executor", "执行器", "xxl_job_group", Object.class,
                null, null, null, List.of(), WorkspaceType.PLATFORM),
            new DataResourceMetadata("shared", "公共资源", "shared", Object.class,
                null, null, null, List.of(), WorkspaceType.ALL),
            new DataResourceMetadata("tenant.only", "租户资源", "tenant_only", Object.class,
                null, null, null, List.of(), WorkspaceType.TENANT)));

        List<SysRoleDataRuleVO> rules = service.listByRoleId(7L).rules();

        assertEquals(List.of("shared", "shared", "tenant.only", "tenant.only"),
            rules.stream().map(SysRoleDataRuleVO::getResourceCode).toList());
        assertTrue(rules.stream().allMatch(rule -> "ALL".equals(rule.getScopeType())));
        SysRoleDataRuleAssignDTO request = new SysRoleDataRuleAssignDTO();
        request.setRoleId(7L);
        request.setVersion(0);
        request.setRules(List.of());
        BizException error = assertThrows(BizException.class, () -> service.assign(request));
        assertEquals(ResultCode.API_PERMISSION_DENIED, error.getResultCode());
        verifyNoInteractions(sysRoleDataRuleRepository);
    }

    @Test
    void platformRoleNamedTenantAdminHasNoBuiltinScope() {
        WorkspaceTestSupport.enter(null);
        when(sysRoleService.isBuiltinAdminRole(targetRole)).thenReturn(false);

        service.listByRoleId(7L);

        verify(sysRoleDataRuleRepository).findVOByRoleId(7L);
    }

    @Test
    void administratorCanStillEditAnOrdinaryTargetRole() {
        WorkspaceTestSupport.enter(null);
        setCurrentRole("PLATFORM_ADMIN");
        when(sysRoleService.isBuiltinAdminRole(targetRole)).thenReturn(false);
        SysRoleDataRuleAssignDTO request = new SysRoleDataRuleAssignDTO();
        request.setRoleId(7L);
        request.setVersion(0);
        request.setRules(List.of(rule("sales.order", "READ", "SELF")));

        service.assign(request);

        verify(sysRoleDataRuleRepository).saveAll(rulesCaptor.capture());
        assertEquals("SELF", rulesCaptor.getValue().getFirst().getScopeType());
    }

    @Test
    void authorizationFieldsEndWithOwnershipFieldsOfScopeTypeOptions() {
        WorkspaceTestSupport.enter(1L);
        DataResourceMetadata resource = dataResourceRegistry.list().getFirst();
        when(dataResourceRegistry.findByCode("sales.order")).thenReturn(Optional.of(resource));
        when(resourceFilterCompiler.resourceFields(resource))
            .thenReturn(new ResourceFilterCompiler(null).resourceFields(resource));

        List<SysTableFilterInitFieldVO> fields = service.listAuthorizationFields("sales.order");

        List<String> keys = fields.stream().map(SysTableFilterInitFieldVO::fieldKey).toList();
        assertEquals(List.of("OWNER", "ORG", "DEPT"), keys.subList(keys.size() - 3, keys.size()));
        SysTableFilterInitFieldVO org = fields.get(keys.indexOf("ORG"));
        assertEquals("所属组织", org.label());
        assertEquals("FIXED", org.valueSource());
        assertEquals(List.of("ORG", "ORG_AND_CHILD", "CHILD_ORG"), org.options());
    }

    @Test
    void resourceLabelFollowsTheCurrentLanguage() {
        setCurrentRole("PLATFORM_ADMIN");
        LocaleContextHolder.setLocale(Locale.US);

        assertEquals("Sales orders", service.listResources().getFirst().getLabel());
    }

    @ParameterizedTest
    @ValueSource(strings = {"PLATFORM_ADMIN", "TENANT_ADMIN", "COMMON_USER"})
    void exposesTableNameOnlyForPlatformAdminRole(String roleCode) {
        setCurrentRole(roleCode);

        SysDataResourceVO resource = service.listResources().getFirst();
        String json = jsonMapper.writeValueAsString(resource);
        assertEquals("sales.order", resource.getCode());
        assertEquals("销售订单", resource.getLabel());
        assertTrue(resource.getSupportedScopeTypes().contains("SELF"));
        assertTrue(resource.isFilterable());

        if (RoleCode.PLATFORM_ADMIN.getCode().equals(roleCode)) {
            assertEquals("sls_order", resource.getTableName());
            assertTrue(json.contains("\"tableName\":\"sls_order\""));
        } else {
            assertNull(resource.getTableName());
            assertFalse(json.contains("tableName"));
            assertFalse(json.contains("sls_order"));
        }
    }

    @Test
    void reevaluatesVisibilityAfterSwitchingToTenantIdentity() {
        setCurrentRole(RoleCode.PLATFORM_ADMIN.getCode());
        assertEquals("sls_order", service.listResources().getFirst().getTableName());

        setCurrentRole(RoleCode.TENANT_ADMIN.getCode());
        assertNull(service.listResources().getFirst().getTableName());
    }

    @Test
    void missingUserContextDoesNotExposeTableName() {
        assertNull(service.listResources().getFirst().getTableName());
    }

    @Test
    void tenantAdminCanSaveReadAndWriteRulesWithoutTableName() {
        setCurrentRole(RoleCode.TENANT_ADMIN.getCode());
        SysDataResourceVO resource = service.listResources().getFirst();
        assertNull(resource.getTableName());
        SysRoleDataRuleAssignDTO request = new SysRoleDataRuleAssignDTO();
        request.setRoleId(7L);
        request.setVersion(0);
        request.setRules(List.of(rule(resource.getCode(), "READ", "DEPT"), rule(resource.getCode(), "WRITE", "SELF")));

        service.assign(request);

        verify(sysRoleDataRuleRepository).removeByRoleId(7L);
        verify(sysRoleDataRuleRepository).saveAll(rulesCaptor.capture());
        List<SysRoleDataRule> saved = rulesCaptor.getValue();
        assertEquals(List.of("sales.order", "sales.order"), saved.stream().map(SysRoleDataRule::getResourceCode).toList());
        assertEquals(List.of("READ", "WRITE"), saved.stream().map(SysRoleDataRule::getAction).toList());
        assertEquals(List.of("DEPT", "SELF"), saved.stream().map(SysRoleDataRule::getScopeType).toList());
        verify(dataScopeAssignGuard).validateRules(request.getRules());
        verify(eventPublisher).publishEvent(any(RoleDataRuleChangedEvent.class));
    }

    @Test
    void rejectsMissingOrOtherWorkspaceRoleBeforeReadingOrReplacingRules() {
        when(sysRoleService.requireCurrentContextRole(7L))
            .thenThrow(BizException.i18n(ResultCode.BAD_REQUEST, "system.role.unavailable"));
        SysRoleDataRuleAssignDTO request = new SysRoleDataRuleAssignDTO();
        request.setRoleId(7L);
        request.setVersion(0);
        request.setRules(List.of());

        assertThrows(BizException.class, () -> service.listByRoleId(7L));
        assertThrows(BizException.class, () -> service.assign(request));

        verifyNoInteractions(sysRoleDataRuleRepository, eventPublisher);
    }

    @Test
    void publishesRuleChangeOnlyAfterCommit() {
        when(sysRoleDataRuleRepository.findByRoleId(7L)).thenReturn(
            List.of(SysRoleDataRule.of(7L, "sales.order", "READ", "ALL", null, null)));
        SysRoleDataRuleAssignDTO request = new SysRoleDataRuleAssignDTO();
        request.setRoleId(7L);
        request.setVersion(0);
        request.setRules(List.of());
        new TransactionTemplate(new TestTransactionManager()).executeWithoutResult(status -> {
            UserContextHolder.runInWorkspace(10L, () -> service.assign(request));
            verifyNoInteractions(eventPublisher);
        });
        verify(sysRoleDataRuleRepository).removeByRoleId(7L);
        verify(sysRoleDataRuleRepository).saveAll(List.of());
        ArgumentCaptor<RoleDataRuleChangedEvent> event = ArgumentCaptor.captor();
        verify(eventPublisher).publishEvent(event.capture());
        assertEquals(10L, event.getValue().getTenantId());
    }

    @Test
    void rollbackDoesNotPublishRuleChange() {
        SysRoleDataRuleAssignDTO request = new SysRoleDataRuleAssignDTO();
        request.setRoleId(7L);
        request.setVersion(0);
        request.setRules(List.of());
        assertThrows(IllegalStateException.class, () ->
            new TransactionTemplate(new TestTransactionManager()).executeWithoutResult(status -> {
                service.assign(request);
                throw new IllegalStateException("rollback");
            }));
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void committedRuleReplacementInvalidatesBothCacheNodesButRollbackDoesNot() {
        // 两个缓存实例共用 Redis 中的版本号，仓储替身区分待提交与已提交的规则
        SysRoleDataRule readAll = SysRoleDataRule.of(7L, "sales.order", "READ", "ALL", null, null);
        SysRoleDataRule writeAll = SysRoleDataRule.of(7L, "sales.order", "WRITE", "ALL", null, null);
        AtomicReference<List<SysRoleDataRule>> committed = new AtomicReference<>(List.of(readAll, writeAll));
        AtomicReference<List<SysRoleDataRule>> pending = new AtomicReference<>();
        when(sysRoleDataRuleRepository.findByRoleId(7L)).thenAnswer(call -> committed.get());
        AtomicLong sharedVersion = new AtomicLong();
        RedisClient redis = org.mockito.Mockito.mock(RedisClient.class);
        when(redis.get(anyString())).thenAnswer(call -> String.valueOf(sharedVersion.get()));
        when(redis.increment(anyString())).thenAnswer(call -> sharedVersion.incrementAndGet());
        when(sysRoleDataRuleRepository.findByRoleIdsAndResource(any(), eq("sales.order"), anyString()))
            .thenAnswer(call -> committed.get().stream()
                .filter(rule -> rule.getAction().equals(call.getArgument(2)))
                .toList());
        doAnswer(call -> {
            pending.set(List.of());
            return null;
        }).when(sysRoleDataRuleRepository).removeByRoleId(7L);
        doAnswer(call -> {
            pending.set(List.copyOf(call.getArgument(0)));
            return null;
        }).when(sysRoleDataRuleRepository).saveAll(any());

        DataScopeRuleCache nodeA = new DataScopeRuleCache(sysRoleDataRuleRepository, redis);
        DataScopeRuleCache nodeB = new DataScopeRuleCache(sysRoleDataRuleRepository, redis);
        doAnswer(call -> {
            nodeA.evict(call.getArgument(0));
            return null;
        }).when(eventPublisher).publishEvent(any(RoleDataRuleChangedEvent.class));
        for (DataScopeRuleCache cache : List.of(nodeA, nodeB)) {
            assertEquals("ALL", cache.list(List.of(7L), "sales.order", "READ").getFirst().getScopeType());
            assertEquals("ALL", cache.list(List.of(7L), "sales.order", "WRITE").getFirst().getScopeType());
        }

        // 清空规则时，两个缓存实例在事务提交前应继续读取原授权
        SysRoleDataRuleAssignDTO clearRequest = new SysRoleDataRuleAssignDTO();
        clearRequest.setRoleId(7L);
        clearRequest.setVersion(0);
        clearRequest.setRules(List.of());
        new TransactionTemplate(new TestTransactionManager(() -> committed.set(pending.get())))
            .executeWithoutResult(status -> {
                service.assign(clearRequest);
                assertEquals(0L, sharedVersion.get());
                for (DataScopeRuleCache cache : List.of(nodeA, nodeB)) {
                    assertEquals("ALL", cache.list(List.of(7L), "sales.order", "READ").getFirst().getScopeType());
                    assertEquals("ALL", cache.list(List.of(7L), "sales.order", "WRITE").getFirst().getScopeType());
                }
            });

        // 共享版本递增后，未直接收到变更事件的缓存实例也应重新读取规则
        assertEquals(1L, sharedVersion.get());
        for (DataScopeRuleCache cache : List.of(nodeA, nodeB)) {
            assertTrue(cache.list(List.of(7L), "sales.order", "READ").isEmpty());
            assertTrue(cache.list(List.of(7L), "sales.order", "WRITE").isEmpty());
        }

        // 回滚时不发布变更事件，两个缓存实例应继续使用上次提交的规则
        assertThrows(IllegalStateException.class, () ->
            new TransactionTemplate(new TestTransactionManager(() -> committed.set(pending.get())))
                .executeWithoutResult(status -> {
                    service.assign(clearRequest);
                    throw new IllegalStateException("rollback");
                }));
        assertEquals(1L, sharedVersion.get());
        verify(eventPublisher, times(1)).publishEvent(any(RoleDataRuleChangedEvent.class));
        for (DataScopeRuleCache cache : List.of(nodeA, nodeB)) {
            assertTrue(cache.list(List.of(7L), "sales.order", "READ").isEmpty());
            assertTrue(cache.list(List.of(7L), "sales.order", "WRITE").isEmpty());
        }
    }

    /**
     * 只驱动 Spring 事务生命周期，不连接数据库
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private static final class TestTransactionManager extends AbstractPlatformTransactionManager {

            @Serial
        private static final long serialVersionUID = -6782104668377983931L;

        /** 模拟数据库提交后才让仓储的新规则对缓存读取可见 */
        private final Runnable commitAction;

        private TestTransactionManager() {
            this(() -> { });
        }

        private TestTransactionManager(Runnable commitAction) {
            this.commitAction = commitAction;
        }

        @Override
        protected Object doGetTransaction() {
            return new Object();
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
            commitAction.run();
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
        }
    }

    private static SysRoleDataRuleAssignDTO.Item rule(String resourceCode, String action, String scopeType) {
        SysRoleDataRuleAssignDTO.Item rule = new SysRoleDataRuleAssignDTO.Item();
        rule.setResourceCode(resourceCode);
        rule.setAction(action);
        rule.setScopeType(scopeType);
        return rule;
    }

    private static void setCurrentRole(String roleCode) {
        // 账号同为 admin，仍按当前身份的角色判断
        WorkspaceTestSupport.bindUser(new UserContext(101L, "admin", "测试用户", null, null,
            List.of(7L), List.of(roleCode), List.of(), null, null,
            List.of(), null, null, List.of(), List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null));
        // 未指定工作区的用例按平台工作区执行
        if (UserContextHolder.peekSession() == null) {
            WorkspaceTestSupport.enter(null);
        }
    }
}
