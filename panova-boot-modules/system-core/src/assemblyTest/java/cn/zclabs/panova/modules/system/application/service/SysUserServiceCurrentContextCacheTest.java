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

import cn.zclabs.panova.modules.system.controller.vo.setting.SysSettingCapabilitiesVO;
import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.modules.system.api.enums.MenuType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.security.session.SessionContextCache;
import cn.zclabs.panova.infrastructure.security.session.SessionRevocationManager;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.modules.system.application.assembler.SysUserAssembler;
import cn.zclabs.panova.modules.system.application.assembler.SysUserContextAssembler;
import cn.zclabs.panova.modules.system.application.dto.user.SysUserProfileUpdateDTO;
import cn.zclabs.panova.modules.system.application.guard.TenantMemberGuard;
import cn.zclabs.panova.modules.system.application.guard.UserGuard;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysAuthMenuTreeVO;
import cn.zclabs.panova.modules.system.controller.vo.menu.SysMenuVO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantSubscriptionStatusVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserContextVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.domain.entity.SysTenantUser;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantUserRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserDeptRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserOrgRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserPositionRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import cn.zclabs.panova.modules.system.domain.setting.MessageSetting;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.TransactionManager;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 当前用户上下文缓存：命中后不再查角色、菜单和组织；按 ID 查询不走缓存；资料更新清全部范围，并发修改未写入时不清缓存
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SysUserServiceCurrentContextCacheTest {
    @Mock(answer = Answers.RETURNS_DEEP_STUBS)
    private OperationLogRecorder operationLogRecorder;

    /**
     * 当前测试独享的内存数据库连接
     */
    @AutoClose
    private final SingleConnectionDataSource database = new SingleConnectionDataSource("jdbc:h2:mem:", true);

    /**
     * 测试用户 ID
     */
    private static final Long USER_ID = 1L;

    /**
     * 测试租户 ID
     */
    private static final Long TENANT_ID = 8L;

    @Mock
    private SysUserAssembler sysUserAssembler;

    @Mock
    private SysUserContextAssembler sysUserContextAssembler;

    @Mock
    private SysUserRepository sysUserRepository;

    @Mock
    private SysTenantUserRepository sysTenantUserRepository;

    @Mock
    private SysRoleService sysRoleService;

    @Mock
    private SysRoleRepository sysRoleRepository;

    @Mock
    private SysUserRoleService sysUserRoleService;

    @Mock
    private SysMenuService sysMenuService;

    @Mock
    private SysUserOrgService sysUserOrgService;

    @Mock
    private SysUserOrgRepository sysUserOrgRepository;

    @Mock
    private SysUserDeptService sysUserDeptService;

    @Mock
    private SysUserDeptRepository sysUserDeptRepository;

    @Mock
    private SysUserPositionService sysUserPositionService;

    @Mock
    private SysUserPositionRepository sysUserPositionRepository;

    @Mock
    private SysOrgService sysOrgService;

    @Mock
    private SysDeptService sysDeptService;

    @Mock
    private SysDeptPositionService sysDeptPositionService;

    @Mock
    private SessionRevocationManager sessionRevocationManager;

    @Mock
    private SysIdentityService sysIdentityService;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private UserGuard userGuard;

    @Mock
    private SysSettingRuntimeService sysSettingRuntimeService;

    @Mock
    private SysSettingValueService sysSettingValueService;

    @Mock
    private SysUserPreferenceService sysUserPreferenceService;

    @Mock
    private SessionContextCache sessionContextCache;

    @Mock
    private UserContextCache userContextCache;

    @Mock
    private SysTenantRepository sysTenantRepository;

    @Mock
    private TenantMemberGuard tenantMemberGuard;

    @InjectMocks
    private SysUserService sysUserService;

    @BeforeEach
    void setCaller() {
        WorkspaceTestSupport.bindUser(new UserContext(USER_ID, "admin", "管理员", null, null, List.of(), List.of(), List.of(),
            null, null, List.of(), null, null, List.of(), List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null));
        WorkspaceTestSupport.enter(TENANT_ID);
    }

    @AfterEach
    void clearCaller() {
        UserContextHolder.clear();
    }

    @Test
    void primaryOrgUpdatesTenantContextAfterCommit() {
        when(sysUserOrgService.updatePrimaryOrg(USER_ID, 100L)).thenReturn(true);
        when(sysTenantUserRepository.incrementVersionByTenantAndUser(TENANT_ID, USER_ID)).thenReturn(true);

        transactionalService().updateCurrentPrimaryOrg(100L);

        verify(sysTenantUserRepository).incrementVersionByTenantAndUser(TENANT_ID, USER_ID);
        verify(operationLogRecorder.update(USER_ID, null)).record("system.operation.user.primary-org");
        verify(userContextCache).evict(USER_ID, TENANT_ID);
    }

    @Test
    void primaryPositionUpdatesPlatformContext() {
        WorkspaceTestSupport.enter(null);
        when(sysUserPositionService.updatePrimaryPosition(USER_ID, 10L, 20L)).thenReturn(true);
        when(sysUserRepository.incrementVersions(List.of(USER_ID))).thenReturn(true);

        sysUserService.updateCurrentPrimaryPosition(10L, 20L);

        verify(sysUserRepository).incrementVersions(List.of(USER_ID));
        verify(operationLogRecorder.update(USER_ID, null)).record("system.operation.user.primary-position");
        verify(userContextCache).evict(USER_ID, null);
    }

    @Test
    void unchangedAssignmentsSkipVersionCacheAndLog() {
        sysUserService.updateCurrentPrimaryOrg(100L);
        sysUserService.updateCurrentPrimaryPosition(10L, 20L);
        verifyNoInteractions(sysTenantUserRepository, sysUserRepository, userContextCache, operationLogRecorder);
    }

    @Test
    void versionConflictRollsBackPrimaryPosition() {
        var jdbc = new JdbcTemplate(database);
        jdbc.execute("CREATE TABLE position_change (id BIGINT)");
        when(sysUserPositionService.updatePrimaryPosition(USER_ID, 10L, 20L))
            .thenAnswer(_ -> jdbc.update("INSERT INTO position_change VALUES (10)") == 1);
        when(sysTenantUserRepository.incrementVersionByTenantAndUser(TENANT_ID, USER_ID)).thenReturn(false);

        assertThatThrownBy(() -> transactionalService().updateCurrentPrimaryPosition(10L, 20L))
            .isInstanceOfSatisfying(BizException.class, ex -> assertEquals(ResultCode.CONCURRENT_UPDATE, ex.getResultCode()));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM position_change", Integer.class));
        verifyNoInteractions(userContextCache, operationLogRecorder);
    }

    @Test
    void rollbackAfterVersionUpdateSkipsCacheEviction() {
        when(sysUserOrgService.updatePrimaryOrg(USER_ID, 100L)).thenReturn(true);
        when(sysTenantUserRepository.incrementVersionByTenantAndUser(TENANT_ID, USER_ID)).thenReturn(true);
        when(operationLogRecorder.update(USER_ID, null)).thenThrow(IllegalStateException.class);

        assertThatThrownBy(() -> transactionalService().updateCurrentPrimaryOrg(100L)).isInstanceOf(IllegalStateException.class);
        verify(sysTenantUserRepository).incrementVersionByTenantAndUser(TENANT_ID, USER_ID);
        verifyNoInteractions(userContextCache);
    }

    private SysUserService transactionalService() {
        TransactionManager manager = new DataSourceTransactionManager(database);
        var proxy = new ProxyFactory(sysUserService);
        proxy.addAdvice(new TransactionInterceptor(manager, new AnnotationTransactionAttributeSource()));
        return (SysUserService) proxy.getProxy();
    }

    @Test
    void secondCurrentContextSkipsRoleMenuAndOrgReads() {
        SysUser user = user(USER_ID);
        when(sysUserRepository.findById(USER_ID)).thenReturn(user);
        when(sysRoleRepository.findEnabledByUserId(USER_ID)).thenReturn(List.of());
        when(sysMenuService.listGrantedMenus(eq(USER_ID), any(), eq(TENANT_ID))).thenReturn(List.of(
            SysMenuVO.builder().type(MenuType.MENU.getCode()).permission("ignored").build(),
            SysMenuVO.builder().type(MenuType.BUTTON.getCode()).permission("sys:user:page").build(),
            SysMenuVO.builder().type(MenuType.BUTTON.getCode()).permission("sys:user:page").build()));
        when(sysMenuService.buildNavMenuTree(any())).thenReturn(List.of());
        when(sysUserContextAssembler.toRoleSummaries(any())).thenReturn(List.of());
        when(sysUserAssembler.toContextProfile(any())).thenReturn(
            SysUserContextVO.Profile.builder().id(USER_ID).account("admin").build());
        when(sysUserOrgRepository.findContextSummariesByUserId(USER_ID)).thenReturn(List.of(
            SysUserContextVO.OrgSummary.builder().id(3L).name("总部").build()));
        when(sysUserDeptRepository.findContextSummariesByUserId(USER_ID)).thenReturn(List.of());
        when(sysUserPositionRepository.findContextSummariesByUserId(USER_ID)).thenReturn(List.of());
        AtomicReference<SysUserContextVO> stored = new AtomicReference<>();
        when(userContextCache.getView(eq(USER_ID), eq(TENANT_ID), eq(SysUserContextVO.class)))
            .thenAnswer(call -> Optional.ofNullable(stored.get()));
        when(userContextCache.loadAndSaveView(eq(USER_ID), eq(TENANT_ID), eq(SysUserContextVO.class), any(), any()))
            .thenAnswer(call -> {
                Supplier<SysUserContextVO> loader = call.getArgument(3);
                SysUserContextVO loaded = loader.get();
                stored.set(loaded);
                return loaded;
            });

        try (var stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getTokenValue).thenReturn(null);
            sysUserService.getCurrentContext();
            SysUserContextVO second = sysUserService.getCurrentContext();
            assertEquals(List.of("sys:user:page"), second.getPermissions());
        }

        verify(sysUserRepository, times(2)).findById(USER_ID);
        verify(userContextCache, times(1)).loadAndSaveView(
            eq(USER_ID), eq(TENANT_ID), eq(SysUserContextVO.class), any(), any());
        verify(sysRoleRepository, times(1)).findEnabledByUserId(USER_ID);
        verify(sysMenuService, never()).listGrantedPermissions(any(), any(), any());
        verify(sysMenuService, times(1)).listGrantedMenus(eq(USER_ID), any(), eq(TENANT_ID));
        verify(sysUserOrgRepository, times(1)).findContextSummariesByUserId(USER_ID);
        verify(sysUserDeptRepository, times(1)).findContextSummariesByUserId(USER_ID);
        verify(sysUserPositionRepository, times(1)).findContextSummariesByUserId(USER_ID);
        verify(userContextCache, times(2)).savePermissions(eq(USER_ID), eq(TENANT_ID), eq(List.of("sys:user:page")));
    }

    @Test
    void contextByIdNeverReadsTheViewCache() {
        SysTenantUser member = SysTenantUser.builder()
            .id(99L)
            .tenantId(TENANT_ID)
            .userId(9L)
            .version(0)
            .build();
        when(sysTenantUserRepository.findByTenantIdAndUserId(TENANT_ID, 9L)).thenReturn(member);
        when(sysUserRepository.findById(9L)).thenReturn(user(9L));
        when(sysRoleRepository.findEnabledByUserId(9L)).thenReturn(List.of());
        when(sysMenuService.listGrantedMenus(eq(9L), any(), eq(TENANT_ID))).thenReturn(List.of());
        when(sysMenuService.buildNavMenuTree(any())).thenReturn(List.of());
        when(sysUserContextAssembler.toRoleSummaries(any())).thenReturn(List.of());
        when(sysUserAssembler.toContextProfile(any())).thenReturn(SysUserContextVO.Profile.builder().id(9L).build());
        when(sysUserOrgRepository.findContextSummariesByUserId(9L)).thenReturn(List.of());
        when(sysUserDeptRepository.findContextSummariesByUserId(9L)).thenReturn(List.of());
        when(sysUserPositionRepository.findContextSummariesByUserId(9L)).thenReturn(List.of());

        sysUserService.getContextById(9L);

        verify(userContextCache, never()).getView(any(), any(), any());
        verify(userContextCache, never()).loadAndSaveView(any(), any(), any(), any(), any());
    }

    @Test
    void cachedProfileUsesFreshUser() {
        Instant loggedInAt = Instant.parse("2026-09-26T08:00:00Z");
        SysUser user = user(USER_ID);
        user.setNickname("新昵称");
        user.setLastLoginIp("10.0.0.8");
        user.setLastLoginTime(loggedInAt);
        when(sysUserRepository.findById(USER_ID)).thenReturn(user);
        when(sysUserAssembler.toContextProfile(user)).thenReturn(SysUserContextVO.Profile.builder()
            .id(USER_ID)
            .account("admin")
            .nickname("新昵称")
            .lastLoginIp("10.0.0.8")
            .lastLoginTime(loggedInAt)
            .build());
        SysSettingCapabilitiesVO capabilities = new SysSettingCapabilitiesVO(List.of("sales"), List.of("job-bridge"));
        when(sysSettingRuntimeService.getCapabilities()).thenReturn(capabilities);
        SysUserContextVO stale = SysUserContextVO.builder()
            .user(SysUserContextVO.Profile.builder()
                .id(USER_ID)
                .nickname("旧昵称")
                .lastLoginIp("1.1.1.1")
                .lastLoginTime(Instant.parse("2026-01-01T00:00:00Z"))
                .build())
            .permissions(List.of())
            .build();
        when(userContextCache.getView(eq(USER_ID), eq(TENANT_ID), eq(SysUserContextVO.class)))
            .thenReturn(Optional.of(stale));

        SysUserContextVO response;
        try (var stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getTokenValue).thenReturn(null);
            response = sysUserService.getCurrentContext();
        }

        assertEquals(capabilities, response.getCapabilities());
        assertEquals("新昵称", response.getUser().getNickname());
        assertEquals("10.0.0.8", response.getUser().getLastLoginIp());
        assertEquals(loggedInAt, response.getUser().getLastLoginTime());
        verify(userContextCache, never()).loadAndSaveView(any(), any(), any(), any(), any());
    }

    @Test
    void cachedContextRefreshesTenantSubscriptionAfterRenewal() {
        when(sysUserRepository.findById(USER_ID)).thenReturn(user(USER_ID));
        SysUserContextVO cached = SysUserContextVO.builder().build();
        when(userContextCache.getView(eq(USER_ID), eq(TENANT_ID), eq(SysUserContextVO.class)))
            .thenReturn(Optional.of(cached));
        LocalDate today = LocalDate.now(SysTenant.EXPIRATION_ZONE);
        SysTenant tenant = tenant(TENANT_ID, today.minusDays(1), 7);
        when(sysTenantRepository.findById(TENANT_ID)).thenReturn(tenant);
        when(sysUserContextAssembler.toTenantSummary(tenant)).thenAnswer(call ->
            SysUserContextVO.TenantSummary.builder().id(TENANT_ID).build());

        try (var stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getTokenValue).thenReturn(null);
            var before = sysUserService.getCurrentContext().getWorkspace().getTenant().getSubscriptionStatus();
            assertTrue(before.grace());
            assertFalse(before.expired());
            assertEquals(today.plusDays(6), before.graceUntil());

            tenant.setExpiredDate(today.plusDays(3));
            var renewed = sysUserService.getCurrentContext().getWorkspace().getTenant().getSubscriptionStatus();
            assertTrue(renewed.expiring());
            assertFalse(renewed.grace());
            assertEquals(today.plusDays(3), renewed.expiredDate());
        }

        verify(sysTenantRepository, times(2)).findById(TENANT_ID);
        verify(userContextCache, never()).loadAndSaveView(any(), any(), any(), any(), any());
        assertNull(cached.getWorkspace());
    }

    @Test
    void expiringWindowUsesLargestReminderDay() {
        LocalDate today = LocalDate.now(SysTenant.EXPIRATION_ZONE);
        when(sysSettingValueService.getMessageSetting(null)).thenReturn(MessageSetting.builder()
            .tenantExpiryReminderDays(List.of(1, 10)).build());

        assertTrue(currentSubscription(tenant(TENANT_ID, today.plusDays(10), 0)).expiring());
        assertFalse(currentSubscription(tenant(TENANT_ID, today.plusDays(11), 0)).expiring());
    }

    @Test
    void expiringWindowFallsBackToSevenDaysWhenReminderDaysEmpty() {
        LocalDate today = LocalDate.now(SysTenant.EXPIRATION_ZONE);
        when(sysSettingValueService.getMessageSetting(null)).thenReturn(MessageSetting.builder()
            .tenantExpiryReminderDays(List.of()).build());

        assertTrue(currentSubscription(tenant(TENANT_ID, today.plusDays(7), 0)).expiring());
        assertFalse(currentSubscription(tenant(TENANT_ID, today.plusDays(8), 0)).expiring());
    }

    @Test
    void subscriptionFollowsTenantSwitchAndIsAbsentInPlatform() {
        when(sysUserRepository.findById(USER_ID)).thenReturn(user(USER_ID));
        when(userContextCache.getView(eq(USER_ID), any(), eq(SysUserContextVO.class)))
            .thenReturn(Optional.of(SysUserContextVO.builder().build()));
        LocalDate today = LocalDate.now(SysTenant.EXPIRATION_ZONE);
        Long nextTenantId = TENANT_ID + 1;
        when(sysTenantRepository.findById(TENANT_ID)).thenReturn(tenant(TENANT_ID, today.minusDays(8), 7));
        when(sysTenantRepository.findById(nextTenantId)).thenReturn(tenant(nextTenantId, null, 0));
        when(sysUserContextAssembler.toTenantSummary(any(SysTenant.class))).thenAnswer(call -> {
            SysTenant selected = call.getArgument(0);
            return SysUserContextVO.TenantSummary.builder().id(selected.getId()).build();
        });

        try (var stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getTokenValue).thenReturn(null);
            var expired = sysUserService.getCurrentContext().getWorkspace().getTenant().getSubscriptionStatus();
            assertTrue(expired.expired());
            assertFalse(expired.grace());

            WorkspaceTestSupport.enter(nextTenantId);
            var switched = sysUserService.getCurrentContext().getWorkspace().getTenant();
            assertEquals(nextTenantId, switched.getId());
            assertNull(switched.getSubscriptionStatus().expiredDate());
            assertNull(switched.getSubscriptionStatus().graceUntil());
            assertFalse(switched.getSubscriptionStatus().expired());
            assertFalse(switched.getSubscriptionStatus().expiring());
            assertFalse(switched.getSubscriptionStatus().grace());

            WorkspaceTestSupport.enter(null);
            assertNull(sysUserService.getCurrentContext().getWorkspace().getTenant());
        }

        verify(sysTenantRepository).findById(TENANT_ID);
        verify(sysTenantRepository).findById(nextTenantId);
        verify(sysTenantRepository, never()).findById(null);
    }

    @Test
    void updateCurrentProfileEvictsEveryScope() {
        SysUser user = user(USER_ID);
        user.setVersion(0);
        SysUserProfileUpdateDTO dto = new SysUserProfileUpdateDTO();
        dto.setVersion(0);
        when(sysUserRepository.findById(USER_ID)).thenReturn(user);
        when(sysUserRepository.updateProfile(USER_ID, null, null, null, 0)).thenReturn(true);
        when(sysUserRepository.findVOById(USER_ID)).thenReturn(SysUserVO.builder().id(USER_ID).version(1).build());

        SysUserVO updated = sysUserService.updateCurrentProfile(dto);

        assertEquals(1, updated.getVersion());
        verify(userContextCache).evict(USER_ID);
        verify(userContextCache, never()).evict(anyLong(), any());
    }

    @Test
    void updateCurrentProfileConflictKeepsCaches() {
        SysUser user = user(USER_ID);
        user.setVersion(0);
        SysUserProfileUpdateDTO dto = new SysUserProfileUpdateDTO();
        dto.setVersion(0);
        when(sysUserRepository.findById(USER_ID)).thenReturn(user);
        when(sysUserRepository.updateProfile(USER_ID, null, null, null, 0)).thenReturn(false);

        assertThatThrownBy(() -> sysUserService.updateCurrentProfile(dto))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertEquals(ResultCode.CONCURRENT_UPDATE, ex.getResultCode()));

        verifyNoInteractions(sessionRevocationManager);
        verify(sysUserRepository, never()).findVOById(anyLong());
    }

    @Test
    void currentContextRoundTripsWithoutTableLayouts() {
        SysAuthMenuTreeVO menu = SysAuthMenuTreeVO.builder().id(3L).name("用户").children(List.of()).build();
        SysUserContextVO context = SysUserContextVO.builder()
            .user(SysUserContextVO.Profile.builder()
                .id(USER_ID)
                .account("admin")
                .lastLoginTime(Instant.parse("2026-09-26T00:00:00Z"))
                .build())
            .roles(List.of(SysUserContextVO.RoleSummary.builder().id(2L).name("管理员").code("ADMIN").build()))
            .permissions(List.of("sys:user:page"))
            .menus(List.of(menu))
            .organizations(List.of(SysUserContextVO.OrgSummary.builder().id(4L).name("总部").code("HQ").primaryFlag(1).build()))
            .departments(List.of(SysUserContextVO.DeptSummary.builder().id(5L).name("研发").code("RD").orgId(4L).build()))
            .positions(List.of(SysUserContextVO.PositionSummary.builder().id(6L).name("工程师").code("ENG").deptName("研发").build()))
            .build();
        String serialized = JsonUtils.toJson(context);
        assertFalse(serialized.contains("tableLayouts"));
        SysUserContextVO roundTripped = JsonUtils.fromJson(serialized, SysUserContextVO.class);

        assertEquals("admin", roundTripped.getUser().getAccount());
        assertEquals(Instant.parse("2026-09-26T00:00:00Z"), roundTripped.getUser().getLastLoginTime());
        assertEquals("管理员", roundTripped.getRoles().getFirst().getName());
        assertEquals("用户", roundTripped.getMenus().getFirst().getName());
        assertEquals("总部", roundTripped.getOrganizations().getFirst().getName());
        assertEquals("研发", roundTripped.getDepartments().getFirst().getName());
        assertEquals("工程师", roundTripped.getPositions().getFirst().getName());
    }

    /**
     * 以缓存命中的上下文读取当前租户的订阅状态
     *
     * @param tenant 当前租户
     * @return {@link SysTenantSubscriptionStatusVO} 订阅状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private SysTenantSubscriptionStatusVO currentSubscription(SysTenant tenant) {
        when(sysUserRepository.findById(USER_ID)).thenReturn(user(USER_ID));
        when(userContextCache.getView(eq(USER_ID), eq(TENANT_ID), eq(SysUserContextVO.class)))
            .thenReturn(Optional.of(SysUserContextVO.builder().build()));
        when(sysTenantRepository.findById(TENANT_ID)).thenReturn(tenant);
        when(sysUserContextAssembler.toTenantSummary(tenant)).thenAnswer(call ->
            SysUserContextVO.TenantSummary.builder().id(TENANT_ID).build());
        try (var stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getTokenValue).thenReturn(null);
            return sysUserService.getCurrentContext().getWorkspace().getTenant().getSubscriptionStatus();
        }
    }

    /**
     * 构造当前工作区的租户订阅
     *
     * @param tenantId 租户 ID
     * @param expiredDate 到期日期，空表示不限期
     * @param graceDays 宽限天数
     * @return {@link SysTenant} 测试租户
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private static SysTenant tenant(Long tenantId, LocalDate expiredDate, int graceDays) {
        SysTenant tenant = new SysTenant();
        tenant.setId(tenantId);
        tenant.setExpiredDate(expiredDate);
        tenant.setGraceDays(graceDays);
        return tenant;
    }

    /**
     * 构造只带主键的用户，供上下文组装读取
     *
     * @param userId 用户 ID
     * @return {@link SysUser} 测试用户
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private static SysUser user(Long userId) {
        SysUser user = new SysUser();
        user.setId(userId);
        user.setAccount("admin");
        return user;
    }
}
