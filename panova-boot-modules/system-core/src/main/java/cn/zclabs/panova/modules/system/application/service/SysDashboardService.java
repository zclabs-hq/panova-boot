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

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.core.PageQuery;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.util.DateTimeUtils;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.security.WorkspaceContextGuard;
import cn.zclabs.panova.modules.system.application.assembler.SysTaskAssembler;
import cn.zclabs.panova.modules.system.application.dto.announcement.SysAnnouncementBoardQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.announcement.SysAnnouncementBoardVO;
import cn.zclabs.panova.modules.system.controller.vo.announcement.SysAnnouncementNoticeVO;
import cn.zclabs.panova.modules.system.controller.vo.dashboard.SysPlatformDashboardVO;
import cn.zclabs.panova.modules.system.controller.vo.dashboard.SysWorkspaceDashboardVO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantUsageVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserContextVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTask;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.model.TenantDailyGrowth;
import cn.zclabs.panova.modules.system.domain.model.TenantDashboardSummary;
import cn.zclabs.panova.modules.system.domain.model.TenantPlanDistribution;
import cn.zclabs.panova.modules.system.domain.repository.*;
import cn.zclabs.panova.plugins.log.storage.api.LogStorage;
import cn.zclabs.panova.plugins.log.storage.api.dto.*;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogExceptionType;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogLoginAction;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 工作台系统概览服务
 * <p>
 * 仅聚合 {@code system} 核心数据与 {@code log-storage-api} 运行指标，不依赖任何可选业务模块
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysDashboardService {

    /**
     * 平台概览短时缓存键，前缀为 panova:system:dashboard:
     */
    public static final String PLATFORM_OVERVIEW_CACHE_KEY = "panova:system:dashboard:platform-overview";

    /**
     * 平台概览缓存有效期（45 秒，兼顾实时性与聚合查询开销）
     */
    private static final Duration PLATFORM_OVERVIEW_CACHE_TTL = Duration.ofSeconds(45);

    /**
     * 租户临期预警天数窗口
     */
    private static final int EXPIRING_SOON_DAYS = 7;

    /**
     * 新增租户趋势统计天数
     */
    private static final int TENANT_GROWTH_DAYS = 30;

    /**
     * 接口与系统异常趋势统计天数
     */
    private static final int API_TREND_DAYS = 7;

    /**
     * 工作台展示的最新公告、任务和登录记录条数上限
     */
    private static final int RECENT_LIST_LIMIT = 5;

    /**
     * 近期后台任务统计回溯天数
     */
    private static final int RECENT_TASK_LOOKBACK_DAYS = 7;

    /**
     * 近期登录安全记录查询回溯天数
     */
    private static final int RECENT_LOGIN_LOOKBACK_DAYS = 30;

    /**
     * 平台概览全局缓存统计日界使用的固定业务时区，与租户到期计算保持一致
     */
    private static final ZoneId PLATFORM_STATS_ZONE = SysTenant.EXPIRATION_ZONE;

    /**
     * 平台概览全局缓存统计归日使用的时区 ID
     */
    private static final String PLATFORM_STATS_ZONE_ID = SysTenant.EXPIRATION_ZONE_ID;

    private final SysTenantRepository sysTenantRepository;
    private final SysLoginSessionRepository sysLoginSessionRepository;
    private final SysMessageDeliveryRepository sysMessageDeliveryRepository;
    private final SysTaskRepository sysTaskRepository;
    private final SysUserRepository sysUserRepository;

    private final SysTaskAssembler sysTaskAssembler;

    private final SysAnnouncementService sysAnnouncementService;
    private final SysTenantQuotaService sysTenantQuotaService;
    private final SysUserService sysUserService;

    private final RedisClient redisClient;

    private final ObjectProvider<LogStorage> logStorageProvider;

    /**
     * 平台概览缓存未命中时的重建互斥锁，防止并发请求同时触发多路聚合查询
     */
    private final Object platformOverviewLock = new Object();

    /**
     * 读取平台后台概览，统计较慢，结果在 Redis 短时缓存
     *
     * @return {@link SysPlatformDashboardVO} 平台工作台概览
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public SysPlatformDashboardVO getPlatformOverview() {
        WorkspaceContextGuard.assertPlatform();

        // 1. 有缓存时直接返回平台概览
        SysPlatformDashboardVO cached = readCachedPlatformOverview();
        if (cached != null) {
            return cached;
        }

        // 2. 同一实例内只由一个线程重新统计，取得锁后先检查其他线程是否已写入缓存
        synchronized (platformOverviewLock) {
            cached = readCachedPlatformOverview();
            if (cached != null) {
                return cached;
            }
            return rebuildPlatformOverview();
        }
    }

    /**
     * 重新统计平台概览并更新缓存
     *
     * @return {@link SysPlatformDashboardVO} 平台工作台概览
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private SysPlatformDashboardVO rebuildPlatformOverview() {
        // 1. 聚合租户状态、30 天新增趋势与套餐占比
        Instant now = Instant.now();
        LocalDate today = LocalDate.now(PLATFORM_STATS_ZONE);
        TenantDashboardSummary tenantSummary = sysTenantRepository.findDashboardSummary(
            today, today.plusDays(EXPIRING_SOON_DAYS));
        List<SysPlatformDashboardVO.DailyCount> growthTrend = buildTenantGrowthTrend(today);
        List<SysPlatformDashboardVO.PlanDistribution> planDistributions = buildPlanDistributions();

        // 2. 聚合当前在线会话与日志存储中的登录、接口及异常统计
        long activeSessions = sysLoginSessionRepository.countActiveSessions(now);
        LogStorage logStorage = logStorageProvider.getIfAvailable();
        List<LogDashboardDayDTO> days = loadPlatformLogCounts(logStorage, today);
        List<SysPlatformDashboardVO.ApiTrendPoint> recentApiTrend = days.stream()
            .map(day -> SysPlatformDashboardVO.ApiTrendPoint.builder().date(day.date().toString())
                .apiCount(day.apiCount()).exceptionCount(day.exceptionCount()).build())
            .toList();
        LogDashboardDayDTO todayCounts = days.getLast();

        SysPlatformDashboardVO overview = SysPlatformDashboardVO.builder()
            .totalTenants(tenantSummary.totalTenants())
            .activeTenants(tenantSummary.activeTenants())
            .expiringSoonTenants(tenantSummary.expiringSoonTenants())
            .disabledOrExpiredTenants(tenantSummary.disabledOrExpiredTenants())
            .activeSessions(activeSessions)
            .todayLoginCount(todayCounts.loginCount())
            .todayLoginFailureCount(todayCounts.loginFailureCount())
            .todayApiCount(todayCounts.apiCount())
            .todayExceptionCount(todayCounts.exceptionCount())
            .tenantGrowthTrend(growthTrend)
            .planDistributions(planDistributions)
            .recentApiTrend(recentApiTrend)
            .build();

        // 3. 写回 Redis 短时缓存，缓存异常不影响响应返回
        writeCachedPlatformOverview(overview);
        return overview;
    }

    /**
     * 按当前用户和所在租户汇总工作区概览
     *
     * @return {@link SysWorkspaceDashboardVO} 租户工作台概览
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public SysWorkspaceDashboardVO getWorkspaceOverview() {
        WorkspaceContextGuard.assertTenant();

        Long tenantId = UserContextHolder.tenantId();
        Long userId = UserContextHolder.userId();
        ZoneId userZone = UserContextHolder.zoneId();

        // 1. 读取当前租户信息与各项资源配额用量
        SysTenant tenant = sysTenantRepository.findById(tenantId);
        List<SysTenantUsageVO> quotas = tenant == null ? List.of() : sysTenantQuotaService.listUsage(tenant);

        // 2. 读取当前用户未读站内信、公告未读数及最新可见公告
        long unreadMessages = sysMessageDeliveryRepository.findInboxUnreadCount(tenantId, userId);
        SysAnnouncementNoticeVO notice = sysAnnouncementService.getNotice();
        long unreadAnnouncements = notice == null ? 0L : notice.unread();
        List<SysWorkspaceDashboardVO.AnnouncementItem> announcements = loadRecentAnnouncements();

        // 3. 读取当前用户进行中与近期后台任务
        long activeTasks = sysTaskRepository.countOwnerActive(tenantId, userId);
        List<SysWorkspaceDashboardVO.RecentTask> recentTasks = loadRecentTasks(tenantId, userId, userZone);

        // 4. 读取当前用户近期登录安全记录与密码到期状态
        SysUser user = sysUserRepository.findById(userId);
        List<SysWorkspaceDashboardVO.LoginRecord> recentLogins = loadRecentLogins(tenantId, user, userZone);
        SysUserContextVO.PasswordSecurity passwordSecurity = sysUserService.getPasswordSecurity(user);

        return SysWorkspaceDashboardVO.builder()
            .tenantName(tenant == null ? null : tenant.getName())
            .planName(tenant == null ? null : tenant.getPlanName())
            .expiredDate(tenant == null ? null : tenant.getExpiredDate())
            .unreadMessageCount(unreadMessages)
            .unreadAnnouncementCount(unreadAnnouncements)
            .activeTaskCount(activeTasks)
            .quotas(quotas)
            .announcements(announcements)
            .recentTasks(recentTasks)
            .recentLogins(recentLogins)
            .passwordSecurity(passwordSecurity)
            .build();
    }

    /**
     * 读取平台概览缓存，Redis 不可用时降级实时统计
     *
     * @return {@link SysPlatformDashboardVO} 命中的缓存对象，未命中或读取异常时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private SysPlatformDashboardVO readCachedPlatformOverview() {
        try {
            return redisClient.getObject(PLATFORM_OVERVIEW_CACHE_KEY, SysPlatformDashboardVO.class);
        } catch (RuntimeException ex) {
            log.warn("读取平台工作台概览缓存失败，降级实时查询", ex);
            return null;
        }
    }

    /**
     * 写入平台概览缓存，Redis 不可用时记录告警并跳过缓存
     *
     * @param overview 待缓存的平台概览数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private void writeCachedPlatformOverview(SysPlatformDashboardVO overview) {
        try {
            redisClient.setObject(PLATFORM_OVERVIEW_CACHE_KEY, overview, PLATFORM_OVERVIEW_CACHE_TTL);
        } catch (RuntimeException ex) {
            log.warn("写入平台工作台概览缓存失败", ex);
        }
    }

    /**
     * 构造连续 30 天新增租户趋势，无新增日期补 0
     *
     * @param today 当前基准日期
     * @return {@link List} 连续 30 天每日新增租户数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private List<SysPlatformDashboardVO.DailyCount> buildTenantGrowthTrend(LocalDate today) {
        LocalDate startDate = today.minusDays(TENANT_GROWTH_DAYS - 1L);
        Instant since = startDate.atStartOfDay(PLATFORM_STATS_ZONE).toInstant();
        Map<LocalDate, Long> countByDate = sysTenantRepository.findDailyGrowth(since, PLATFORM_STATS_ZONE_ID).stream()
            .filter(row -> row.date() != null)
            .collect(Collectors.toMap(TenantDailyGrowth::date, TenantDailyGrowth::count, Long::sum));

        return DateTimeUtils.fillDailySeries(startDate, TENANT_GROWTH_DAYS,
            day -> SysPlatformDashboardVO.DailyCount.builder()
                .date(day.toString())
                .count(countByDate.getOrDefault(day, 0L))
                .build());
    }

    /**
     * 组装套餐租户分布列表，未分配套餐时 {@code planName} 返回 {@code null}
     *
     * @return {@link List} 套餐租户分布列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private List<SysPlatformDashboardVO.PlanDistribution> buildPlanDistributions() {
        List<TenantPlanDistribution> rows = sysTenantRepository.findPlanDistributions();
        if (ObjectUtils.isEmpty(rows)) {
            return List.of();
        }
        return rows.stream()
            .map(row -> SysPlatformDashboardVO.PlanDistribution.builder()
                .planId(row.planId())
                .planName(StringUtils.trimToNull(row.planName()))
                .tenantCount(row.tenantCount())
                .build())
            .toList();
    }

    /**
     * 统计近 7 天的接口与系统异常数量，以及当天的登录结果
     *
     * @param logStorage 可选日志存储插件
     * @param today      当前基准日期
     * @return {@link List} 连续 7 天的日志统计，最后一天包含登录数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private List<LogDashboardDayDTO> loadPlatformLogCounts(LogStorage logStorage, LocalDate today) {
        LocalDate startDate = today.minusDays(API_TREND_DAYS - 1L);

        // 1. 支持按日统计的插件一次返回整段数据，缺少的日期补零
        if (logStorage != null) {
            try {
                List<LogDashboardDayDTO> days = logStorage
                    .countPlatformActivityByDay(startDate, today, PLATFORM_STATS_ZONE)
                    .orElse(null);
                if (days != null) {
                    Map<LocalDate, LogDashboardDayDTO> byDate = days.stream()
                        .collect(Collectors.toMap(LogDashboardDayDTO::date, day -> day));
                    return DateTimeUtils.fillDailySeries(startDate, API_TREND_DAYS,
                        day -> Objects.requireNonNullElseGet(byDate.get(day),
                            () -> LogDashboardDayDTO.builder().date(day).build()));
                }
            } catch (RuntimeException ex) {
                log.warn("读取平台日志汇总失败，按日期分别统计", ex);
            }
        }

        // 2. 旧插件沿用分页总数，某一天或某一类日志不可用时仍能显示其余统计
        return DateTimeUtils.fillDailySeries(startDate, API_TREND_DAYS, day -> {
            long apiCount = countPlatformLog(logStorage, day, "接口", common -> logStorage.findPageApi(
                LogApiStorageQueryDTO.builder().common(common).page(firstPage(1)).build()));
            long exceptionCount = LogExceptionType.SYSTEM_TYPES.stream()
                .mapToLong(type -> countPlatformLog(logStorage, day, type, common -> logStorage.findPageException(
                    LogExceptionStorageQueryDTO.builder().common(common).page(firstPage(1)).exceptionType(type).build())))
                .sum();
            var counts = LogDashboardDayDTO.builder()
                .date(day)
                .apiCount(apiCount)
                .exceptionCount(exceptionCount);
            if (day.equals(today)) {
                counts.loginCount(countLoginAttempts(logStorage, today, null))
                    .loginFailureCount(countLoginAttempts(logStorage, today, LogResult.FAILURE)
                        + countLoginAttempts(logStorage, today, LogResult.REJECTED));
            }
            return counts.build();
        });
    }

    /**
     * 只统计登录尝试，排除令牌刷新、切换租户等会话动作
     *
     * @param logStorage 日志存储插件
     * @param day        统计日期
     * @param result     登录结果，空时统计所有登录尝试
     * @return {@code long} 登录次数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private long countLoginAttempts(LogStorage logStorage, LocalDate day, LogResult result) {
        return countPlatformLog(logStorage, day, "登录", common -> logStorage.findPageLogin(LogLoginStorageQueryDTO.builder()
            .common(common)
            .page(firstPage(1))
            .action(LogLoginAction.LOGIN.name())
            .result(result == null ? null : result.name())
            .build()));
    }

    /**
     * 按单日分页查询统计平台全量指定类型日志总数，插件未装配或查询异常时返回 0
     *
     * @param logStorage 日志存储插件，未装配时返回 0
     * @param day        统计日期
     * @param label      日志类型描述，用于告警日志标识
     * @param query      接收公共日期与平台范围条件并返回分页结果的查询函数
     * @return {@code long} 命中总数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static long countPlatformLog(LogStorage logStorage, LocalDate day, String label,
                                         Function<LogQueryFilterDTO, RPage<?>> query) {
        if (logStorage == null) {
            return 0L;
        }
        try {
            LogQueryFilterDTO common = LogQueryFilterDTO.builder()
                .recordedAt(dayRange(day))
                .tenantFilter(LogTenantFilterDTO.builder().tenantWorkspace(false).build())
                .build();
            RPage<?> page = query.apply(common);
            return page == null ? 0L : page.total();
        } catch (RuntimeException ex) {
            log.warn("统计平台{}日志失败: day={}", label, day, ex);
            return 0L;
        }
    }

    /**
     * 读取当前用户在租户工作区可见的最新公告摘要
     *
     * @return {@link List} 最新可见公告列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private List<SysWorkspaceDashboardVO.AnnouncementItem> loadRecentAnnouncements() {
        SysAnnouncementBoardQueryDTO query = new SysAnnouncementBoardQueryDTO();
        query.setPageNo(1);
        query.setPageSize(RECENT_LIST_LIMIT);
        RPage<SysAnnouncementBoardVO> page = sysAnnouncementService.pageBoard(query);
        if (page == null || ObjectUtils.isEmpty(page.data())) {
            return List.of();
        }
        return page.data().stream()
            .map(item -> SysWorkspaceDashboardVO.AnnouncementItem.builder()
                .id(item.id())
                .title(item.title())
                .sectionCode(item.sectionCode())
                .urgency(item.urgency())
                .top(item.top())
                .read(item.readAt() != null)
                .publishedAt(item.publishedAt())
                .build())
            .toList();
    }

    /**
     * 读取当前用户最近 7 个自然日内发起的后台任务摘要
     *
     * @param tenantId 当前租户 ID
     * @param userId   当前用户 ID
     * @param userZone 当前登录用户时区
     * @return {@link List} 近期后台任务摘要列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private List<SysWorkspaceDashboardVO.RecentTask> loadRecentTasks(Long tenantId, Long userId, ZoneId userZone) {
        Instant since = LocalDate.now(userZone).minusDays(RECENT_TASK_LOOKBACK_DAYS - 1L).atStartOfDay(userZone).toInstant();
        RPage<SysTask> page = sysTaskRepository.findOwnerPage(tenantId, userId, since, firstPage(RECENT_LIST_LIMIT));
        if (page == null || ObjectUtils.isEmpty(page.data())) {
            return List.of();
        }
        return page.data().stream()
            .map(task -> SysWorkspaceDashboardVO.RecentTask.builder()
                .id(task.getId())
                .type(task.getType())
                .typeName(sysTaskAssembler.typeName(task.getType()))
                .status(task.getStatus() == null ? null : task.getStatus().name())
                .total(task.getTotal())
                .succeeded(task.getSucceeded())
                .failed(task.getFailed())
                .createdAt(task.getCreatedAt())
                .finishedAt(task.getFinishedAt())
                .build())
            .toList();
    }

    /**
     * 读取当前用户在当前租户下最近 30 个自然日内最多 5 条登录安全记录
     *
     * @param tenantId 当前租户 ID
     * @param user     当前登录用户
     * @param userZone 当前登录用户时区
     * @return {@link List} 近期登录安全记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private List<SysWorkspaceDashboardVO.LoginRecord> loadRecentLogins(Long tenantId, SysUser user, ZoneId userZone) {
        // 1. 检查日志存储插件与当前用户账号，缺失时直接返回空列表
        LogStorage logStorage = logStorageProvider.getIfAvailable();
        if (logStorage == null || user == null || StringUtils.isBlank(user.getAccount())) {
            return List.of();
        }
        try {
            // 2. 按用户时区构造近 30 天查询窗口，以精确账号模式分页拉取近期登录记录
            Instant now = Instant.now();
            Instant since = LocalDate.now(userZone).minusDays(RECENT_LOGIN_LOOKBACK_DAYS - 1L)
                .atStartOfDay(userZone).toInstant();
            List<Instant> range = List.of(since, now.plus(Duration.ofMinutes(1)));
            LogQueryFilterDTO common = LogQueryFilterDTO.builder()
                .recordedAt(range)
                .tenantFilter(LogTenantFilterDTO.builder().tenantId(tenantId).tenantWorkspace(true).build())
                .build();
            RPage<LogLoginDTO> page = logStorage.findPageLogin(LogLoginStorageQueryDTO.builder()
                .common(common)
                .page(firstPage(RECENT_LIST_LIMIT))
                .account(user.getAccount())
                .exactAccount(true)
                .build());
            if (page == null || ObjectUtils.isEmpty(page.data())) {
                return List.of();
            }

            // 3. 过滤精确匹配的账号记录并映射为登录安全记录视图
            return page.data().stream()
                .filter(row -> user.getAccount().equals(row.account()))
                .map(row -> SysWorkspaceDashboardVO.LoginRecord.builder()
                    .occurredAt(row.occurredAt())
                    .clientIp(row.clientIp())
                    .clientRegion(row.clientRegion())
                    .loginDevice(row.loginDevice())
                    .action(row.action())
                    .result(row.result())
                    .build())
                .toList();
        } catch (RuntimeException ex) {
            log.warn("查询租户工作台登录安全记录失败: tenantId={}, userId={}",
                tenantId, user.getId(), ex);
            return List.of();
        }
    }

    /**
     * 构造单个自然日的半开时间区间 [当日零点, 次日零点)
     *
     * @param day 目标日期
     * @return {@link List} 含起止时刻的列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static List<Instant> dayRange(LocalDate day) {
        return List.of(
            day.atStartOfDay(PLATFORM_STATS_ZONE).toInstant(),
            day.plusDays(1).atStartOfDay(PLATFORM_STATS_ZONE).toInstant());
    }

    /**
     * 工作台只查第一页，只需总数时将每页条数设为 1
     *
     * @param pageSize 每页条数
     * @return {@link PageQuery} 首页查询参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static PageQuery firstPage(int pageSize) {
        PageQuery page = new PageQuery();
        page.setPageNo(1);
        page.setPageSize(pageSize);
        return page;
    }
}
