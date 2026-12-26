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

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.modules.system.application.assembler.SysTaskAssembler;
import cn.zclabs.panova.modules.system.controller.vo.announcement.SysAnnouncementBoardVO;
import cn.zclabs.panova.modules.system.controller.vo.announcement.SysAnnouncementNoticeVO;
import cn.zclabs.panova.modules.system.controller.vo.dashboard.SysPlatformDashboardVO;
import cn.zclabs.panova.modules.system.controller.vo.dashboard.SysWorkspaceDashboardVO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantUsageVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTask;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.model.TenantDailyGrowth;
import cn.zclabs.panova.modules.system.domain.model.TenantDashboardSummary;
import cn.zclabs.panova.modules.system.domain.model.TenantPlanDistribution;
import cn.zclabs.panova.modules.system.domain.repository.*;
import cn.zclabs.panova.plugins.log.storage.api.LogStorage;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogApiDTO;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogDashboardDayDTO;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogExceptionDTO;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogExceptionStorageQueryDTO;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogLoginDTO;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogLoginStorageQueryDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 工作台系统级概览服务测试，覆盖平台与租户工作区隔离、Redis 缓存命中及实时统计聚合
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
class SysDashboardServiceTest {

    /**
     * 租户仓储替身
     */
    private final SysTenantRepository tenantRepository = mock(SysTenantRepository.class);

    /**
     * 登录会话仓储替身
     */
    private final SysLoginSessionRepository loginSessionRepository = mock(SysLoginSessionRepository.class);

    /**
     * 站内信投递仓储替身
     */
    private final SysMessageDeliveryRepository messageDeliveryRepository = mock(SysMessageDeliveryRepository.class);

    /**
     * 后台任务仓储替身
     */
    private final SysTaskRepository taskRepository = mock(SysTaskRepository.class);

    /**
     * 任务转换器，按类型键翻译任务名称
     */
    private final SysTaskAssembler taskAssembler = Mappers.getMapper(SysTaskAssembler.class);

    /**
     * 用户仓储替身
     */
    private final SysUserRepository userRepository = mock(SysUserRepository.class);

    /**
     * 公告服务替身
     */
    private final SysAnnouncementService announcementService = mock(SysAnnouncementService.class);

    /**
     * 租户配额服务替身
     */
    private final SysTenantQuotaService tenantQuotaService = mock(SysTenantQuotaService.class);

    /**
     * 系统设置运行时服务替身
     */
    /**
     * 用户服务替身，提供密码到期状态
     */
    private final SysUserService userService = mock(SysUserService.class);

    /**
     * Redis 客户端替身
     */
    private final RedisClient redisClient = mock(RedisClient.class);

    /**
     * 日志存储插件提供器替身
     */
    @SuppressWarnings("unchecked")
    private final ObjectProvider<LogStorage> logStorageProvider = mock(ObjectProvider.class);

    /**
     * 日志存储插件替身
     */
    private final LogStorage logStorage = mock(LogStorage.class);

    /**
     * 被测工作台概览服务
     */
    private SysDashboardService service;

    @BeforeEach
    void setUp() {
        when(logStorageProvider.getIfAvailable()).thenReturn(logStorage);
        service = new SysDashboardService(
            tenantRepository,
            loginSessionRepository,
            messageDeliveryRepository,
            taskRepository,
            userRepository,
            taskAssembler,
            announcementService,
            tenantQuotaService,
            userService,
            redisClient,
            logStorageProvider);
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void platformOverviewRejectsTenantSession() {
        WorkspaceTestSupport.enter(101L);

        assertThatThrownBy(() -> service.getPlatformOverview())
            .isInstanceOf(BizException.class);
        verify(tenantRepository, never()).findDashboardSummary(any(), any());
    }

    @Test
    void platformOverviewReturnsCachedPayloadWithoutQueryingDatabase() {
        WorkspaceTestSupport.enter(null);
        SysPlatformDashboardVO cached = SysPlatformDashboardVO.builder()
            .totalTenants(12L)
            .activeTenants(10L)
            .expiringSoonTenants(1L)
            .disabledOrExpiredTenants(2L)
            .activeSessions(33L)
            .tenantGrowthTrend(List.of())
            .planDistributions(List.of())
            .recentApiTrend(List.of())
            .build();
        when(redisClient.getObject(SysDashboardService.PLATFORM_OVERVIEW_CACHE_KEY, SysPlatformDashboardVO.class))
            .thenReturn(cached);

        SysPlatformDashboardVO actual = service.getPlatformOverview();

        assertThat(actual).isEqualTo(cached);
        verify(tenantRepository, never()).findDashboardSummary(any(), any());
        verify(loginSessionRepository, never()).countActiveSessions(any());
    }

    @Test
    void platformOverviewAggregatesRealStatsAndWritesCache() {
        WorkspaceTestSupport.enter(null);
        when(redisClient.getObject(SysDashboardService.PLATFORM_OVERVIEW_CACHE_KEY, SysPlatformDashboardVO.class))
            .thenReturn(null);
        when(tenantRepository.findDashboardSummary(any(), any()))
            .thenReturn(new TenantDashboardSummary(8L, 6L, 2L, 2L));
        LocalDate today = LocalDate.now(SysTenant.EXPIRATION_ZONE);
        when(tenantRepository.findDailyGrowth(any(), eq(SysTenant.EXPIRATION_ZONE_ID)))
            .thenReturn(List.of(new TenantDailyGrowth(today, 3L)));
        when(tenantRepository.findPlanDistributions())
            .thenReturn(List.of(new TenantPlanDistribution(1L, "专业版", 5L)));
        when(loginSessionRepository.countActiveSessions(any())).thenReturn(15L);
        when(logStorage.countPlatformActivityByDay(any(), any(), eq(SysTenant.EXPIRATION_ZONE)))
            .thenAnswer(call -> Optional.of(List.of(new LogDashboardDayDTO(call.getArgument(1), 120L, 4L, 20L, 3L))));

        SysPlatformDashboardVO actual = service.getPlatformOverview();

        assertThat(actual.totalTenants()).isEqualTo(8L);
        assertThat(actual.activeTenants()).isEqualTo(6L);
        assertThat(actual.expiringSoonTenants()).isEqualTo(2L);
        assertThat(actual.activeSessions()).isEqualTo(15L);
        assertThat(actual.tenantGrowthTrend()).hasSize(30);
        assertThat(actual.tenantGrowthTrend().getLast().count()).isEqualTo(3L);
        assertThat(actual.planDistributions()).hasSize(1);
        assertThat(actual.planDistributions().getFirst().planName()).isEqualTo("专业版");
        assertThat(actual.recentApiTrend()).hasSize(7);
        assertThat(actual.recentApiTrend().getFirst().apiCount()).isZero();
        assertThat(actual.todayLoginCount()).isEqualTo(20L);
        assertThat(actual.todayLoginFailureCount()).isEqualTo(3L);
        verify(logStorage).countPlatformActivityByDay(any(), any(), eq(SysTenant.EXPIRATION_ZONE));
        verify(logStorage, never()).findPageApi(any());
        verify(logStorage, never()).findPageException(any());
        verify(logStorage, never()).findPageLogin(any());
        assertThat(actual.todayApiCount()).isEqualTo(120L);
        assertThat(actual.todayExceptionCount()).isEqualTo(4L);
        verify(tenantRepository).findDailyGrowth(any(), eq(SysTenant.EXPIRATION_ZONE_ID));
        verify(redisClient).setObject(eq(SysDashboardService.PLATFORM_OVERVIEW_CACHE_KEY), eq(actual), any(Duration.class));
    }

    @Test
    void platformOverviewFallbackCountsLoginAttemptsAndSystemExceptions() {
        WorkspaceTestSupport.enter(null);
        when(tenantRepository.findDashboardSummary(any(), any()))
            .thenReturn(new TenantDashboardSummary(4L, 3L, 1L, 1L));
        when(logStorage.findPageException(any())).thenAnswer(call -> {
            LogExceptionStorageQueryDTO query = call.getArgument(0);
            long count = switch (query.exceptionType()) {
                case "BUG" -> 1L;
                case "DEPENDENCY" -> 2L;
                case "UNEXPECTED" -> 4L;
                case null, default -> throw new AssertionError(query.exceptionType());
            };
            return RPage.of(1, 1, count, List.<LogExceptionDTO>of());
        });
        when(logStorage.findPageLogin(any())).thenAnswer(call -> {
            LogLoginStorageQueryDTO query = call.getArgument(0);
            assertThat(query.action()).isEqualTo("LOGIN");
            assertThat(query.account()).isNull();
            assertThat(query.page().normalizedPageNo()).isOne();
            assertThat(query.page().normalizedPageSize()).isOne();
            assertThat(query.common().tenantFilter().tenantWorkspace()).isFalse();
            assertThat(query.common().tenantFilter().tenantId()).isNull();
            long count = switch (query.result()) {
                case null -> 10L;
                case "FAILURE" -> 2L;
                case "REJECTED" -> 3L;
                default -> throw new AssertionError(query.result());
            };
            return RPage.of(1, 1, count, List.<LogLoginDTO>of());
        });

        SysPlatformDashboardVO actual = service.getPlatformOverview();

        assertThat(actual.todayLoginCount()).isEqualTo(10L);
        assertThat(actual.todayLoginFailureCount()).isEqualTo(5L);
        assertThat(actual.todayExceptionCount()).isEqualTo(7L);
        assertThat(actual.recentApiTrend()).hasSize(7).allSatisfy(point -> assertThat(point.exceptionCount()).isEqualTo(7L));
        verify(logStorage, times(3)).findPageLogin(any());
    }

    @Test
    void workspaceOverviewRejectsPlatformSession() {
        WorkspaceTestSupport.enter(null);

        assertThatThrownBy(() -> service.getWorkspaceOverview())
            .isInstanceOf(BizException.class);
        verify(tenantRepository, never()).findById(any());
    }

    @Test
    void workspaceOverviewAggregatesCurrentTenantAndUserStats() {
        String userZoneId = "America/New_York";
        ZoneId userZone = TimeZones.zoneOf(userZoneId);
        WorkspaceTestSupport.bindUser(UserContext.ofSystem().withTimeZone(userZoneId));
        WorkspaceTestSupport.enter(303L);
        Long userId = UserContextHolder.userId();
        Instant expectedTaskSince = LocalDate.now(userZone).minusDays(6L).atStartOfDay(userZone).toInstant();

        SysTenant tenant = new SysTenant();
        tenant.setId(303L);
        tenant.setName("星河科技");
        tenant.setPlanName("企业版");
        tenant.setExpiredDate(LocalDate.of(2027, 6, 30));
        when(tenantRepository.findById(303L)).thenReturn(tenant);
        when(tenantQuotaService.listUsage(tenant)).thenReturn(List.of(
            SysTenantUsageVO.builder().code("member.count").period("").planLimit(100).limit(100).used(24).build()));
        when(messageDeliveryRepository.findInboxUnreadCount(303L, userId)).thenReturn(7L);
        when(announcementService.getNotice()).thenReturn(SysAnnouncementNoticeVO.builder()
            .unread(2L).popups(List.of()).banners(List.of()).build());
        when(announcementService.pageBoard(any())).thenReturn(RPage.of(1, 5, 1, List.of(
            new SysAnnouncementBoardVO(11L, "ANN-01", "系统维护通知", null, "notice", "NORMAL",
                "技术部", null, List.of(), "READ", null, List.of(), true, false, Instant.now(), null, null, null))));
        when(taskRepository.countOwnerActive(303L, userId)).thenReturn(1L);
        when(taskRepository.findOwnerPage(eq(303L), eq(userId), any(), any()))
            .thenReturn(RPage.of(1, 5, 0, List.<SysTask>of()));
        SysUser user = new SysUser();
        user.setId(userId);
        user.setAccount("alice");
        when(userRepository.findById(userId)).thenReturn(user);
        Instant loginAt = Instant.now();
        when(logStorage.findPageLogin(any())).thenReturn(RPage.of(1, 5, 2, List.of(
            new LogLoginDTO(UUID.randomUUID(), loginAt, loginAt, "trace-1", 303L, userId, "Alice",
                "WEB", "198.51.100.1", "上海", 1L, userId, "alice", "LOGIN", "SUCCESS", null, "UA", "WEB", null, "{}"),
            new LogLoginDTO(UUID.randomUUID(), loginAt, loginAt, "trace-2", 303L, 999L, "Other",
                "WEB", "198.51.100.2", "北京", 2L, 999L, "alice_other", "LOGIN", "SUCCESS", null, "UA", "WEB", null, "{}"))));

        SysWorkspaceDashboardVO overview = service.getWorkspaceOverview();

        assertThat(overview.tenantName()).isEqualTo("星河科技");
        assertThat(overview.planName()).isEqualTo("企业版");
        assertThat(overview.unreadMessageCount()).isEqualTo(7L);
        assertThat(overview.unreadAnnouncementCount()).isEqualTo(2L);
        assertThat(overview.activeTaskCount()).isEqualTo(1L);
        assertThat(overview.quotas()).hasSize(1);
        assertThat(overview.announcements()).hasSize(1);
        assertThat(overview.announcements().getFirst().read()).isFalse();
        assertThat(overview.recentLogins()).singleElement().satisfies(
            record -> assertThat(record.clientIp()).isEqualTo("198.51.100.1"));
        ArgumentCaptor<LogLoginStorageQueryDTO> queryCaptor = ArgumentCaptor.forClass(LogLoginStorageQueryDTO.class);
        verify(logStorage).findPageLogin(queryCaptor.capture());
        assertThat(queryCaptor.getValue().exactAccount()).isTrue();
        assertThat(queryCaptor.getValue().account()).isEqualTo("alice");
        assertThat(queryCaptor.getValue().action()).isNull();
        assertThat(queryCaptor.getValue().page().normalizedPageNo()).isOne();
        assertThat(queryCaptor.getValue().page().normalizedPageSize()).isEqualTo(5L);
        assertThat(queryCaptor.getValue().common().tenantFilter().tenantId()).isEqualTo(303L);
        assertThat(queryCaptor.getValue().common().tenantFilter().tenantWorkspace()).isTrue();
        verify(tenantRepository, never()).findVOById(any());
        verify(taskRepository).findOwnerPage(eq(303L), eq(userId), eq(expectedTaskSince), any());
    }

    @Test
    void platformOverviewSerializesConcurrentCacheMissRebuild() throws Exception {
        AtomicReference<SysPlatformDashboardVO> cacheSlot = new AtomicReference<>();
        when(redisClient.getObject(SysDashboardService.PLATFORM_OVERVIEW_CACHE_KEY, SysPlatformDashboardVO.class))
            .thenAnswer(invocation -> cacheSlot.get());
        doAnswer(invocation -> {
            cacheSlot.set(invocation.getArgument(1));
            return null;
        }).when(redisClient).setObject(eq(SysDashboardService.PLATFORM_OVERVIEW_CACHE_KEY), any(), any(Duration.class));

        CountDownLatch enteredRebuild = new CountDownLatch(1);
        CountDownLatch releaseRebuild = new CountDownLatch(1);
        when(tenantRepository.findDashboardSummary(any(), any())).thenAnswer(invocation -> {
            enteredRebuild.countDown();
            assertThat(releaseRebuild.await(5, TimeUnit.SECONDS)).isTrue();
            return new TenantDashboardSummary(4L, 3L, 1L, 1L);
        });
        when(tenantRepository.findDailyGrowth(any(), eq(SysTenant.EXPIRATION_ZONE_ID))).thenReturn(List.of());
        when(tenantRepository.findPlanDistributions()).thenReturn(List.of());
        when(loginSessionRepository.countActiveSessions(any())).thenReturn(5L);
        when(logStorage.findPageLogin(any())).thenReturn(RPage.of(1, 1, 0L, List.<LogLoginDTO>of()));
        when(logStorage.findPageApi(any())).thenReturn(RPage.of(1, 1, 0L, List.<LogApiDTO>of()));
        when(logStorage.findPageException(any())).thenReturn(RPage.of(1, 1, 0L, List.<LogExceptionDTO>of()));

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<SysPlatformDashboardVO> first = pool.submit(() -> {
                WorkspaceTestSupport.enter(null);
                try {
                    return service.getPlatformOverview();
                } finally {
                    UserContextHolder.clear();
                }
            });
            assertThat(enteredRebuild.await(5, TimeUnit.SECONDS)).isTrue();
            Future<SysPlatformDashboardVO> second = pool.submit(() -> {
                WorkspaceTestSupport.enter(null);
                try {
                    return service.getPlatformOverview();
                } finally {
                    UserContextHolder.clear();
                }
            });
            releaseRebuild.countDown();

            SysPlatformDashboardVO result1 = first.get(5, TimeUnit.SECONDS);
            SysPlatformDashboardVO result2 = second.get(5, TimeUnit.SECONDS);
            assertThat(result1).isEqualTo(result2);
            verify(tenantRepository, times(1)).findDashboardSummary(any(), any());
        } finally {
            pool.shutdownNow();
        }
    }
}
