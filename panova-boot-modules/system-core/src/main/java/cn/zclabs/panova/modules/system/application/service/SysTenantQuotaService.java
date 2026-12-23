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

import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.infrastructure.security.WorkspaceContextGuard;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.api.enums.TenantQuotaType;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantUsageVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.domain.repository.SysFileRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantUsageRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantUserRepository;
import cn.zclabs.panova.modules.system.domain.valueobject.TenantQuotas;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * 检查租户配额，并累计每月被渠道成功受理的短信和邮件数量
 * 读取租户时已同时取得套餐配额，计算额度时无需再查套餐
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-08
 */
@Service
@RequiredArgsConstructor
public class SysTenantQuotaService {

    /**
     * 月度用量的统计时区，与租户到期日的时区各自独立定义
     */
    public static final ZoneId USAGE_PERIOD_ZONE = TimeZones.DEFAULT_ZONE;

    private final SysFileRepository sysFileRepository;
    private final SysTenantRepository sysTenantRepository;
    private final SysTenantUsageRepository sysTenantUsageRepository;
    private final SysTenantUserRepository sysTenantUserRepository;

    /**
     * 查询租户并检查启用成员配额，调用方须在 SERIALIZABLE 事务中执行
     *
     * @param tenantId 租户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    @BizTransactional
    public void assertMemberIncrease(Long tenantId) {
        SysTenant tenant = requiredTenant(tenantId);
        assertMemberIncrease(tenant);
    }

    /**
     * 复用已读取的租户检查启用成员配额，避免重复查库
     *
     * @param tenant 已校验作用域的租户实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public void assertMemberIncrease(SysTenant tenant) {
        assertTarget(tenant.getId());
        requireCapacity(tenant.quotaLimit(TenantQuotaType.MEMBER_COUNT), memberCount(tenant.getId()), 1);
    }

    /**
     * 预检同一批附件时共用当前用量，不预占空间，登记时按实际文件大小重新检查
     *
     * @param tenant 选择上传存储时已读取的租户
     * @return {@link FileCapacity} 本批逐件预检使用的限额和用量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    FileCapacity fileCapacity(SysTenant tenant) {
        if (tenant == null) {
            throw BizException.i18n("system.tenant.not-found");
        }
        assertTarget(tenant.getId());
        return new FileCapacity(tenant.quotaLimit(TenantQuotaType.FILE_STORAGE_BYTES), fileBytes(tenant.getId()));
    }

    /**
     * 上传预检时的存储配额
     *
     * @param limit 空间上限
     * @param used  已用空间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    record FileCapacity(long limit, long used) {
        /**
         * 检查单件大小是否超出当前剩余空间
         *
         * @param bytes 声明的文件大小
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-20
         */
        void check(long bytes) {
            requireCapacity(limit, used, bytes);
        }
    }

    /**
     * 登记文件时查询租户并按实际文件大小检查剩余空间，调用方须处于 SERIALIZABLE 事务中
     *
     * @param tenantId 租户 ID，平台文件为空
     * @param bytes    实际文件字节数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    @BizTransactional
    public void assertFileIncrease(Long tenantId, long bytes) {
        if (tenantId != null) {
            SysTenant tenant = requiredTenant(tenantId);
            requireCapacity(tenant.quotaLimit(TenantQuotaType.FILE_STORAGE_BYTES), fileBytes(tenantId), bytes);
        }
    }

    /**
     * 发送前检查本月消息额度，此时不预占额度，并发发送可能超额
     *
     * @param tenantId 租户 ID，平台发送为空
     * @param type     短信或邮件配额
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    public void assertMessageCapacity(Long tenantId, TenantQuotaType type) {
        if (tenantId != null) {
            SysTenant tenant = requiredTenant(tenantId);
            long used = sysTenantUsageRepository.findUsed(tenantId, type.getCode(), month());
            requireCapacity(tenant.quotaLimit(type), used, 1);
        }
    }

    /**
     * 渠道受理成功后累计用量，由数据库直接将计数加一，避免并发更新漏计
     * 此时不再检查额度，避免因额度不足而回滚已受理的发送结果，导致重试时重复发送
     *
     * @param tenantId   租户 ID，平台发送为空时跳过
     * @param type       短信或邮件配额
     * @param acceptedAt 受理时间，为空时取当前时间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @BizTransactional
    public void recordMessageAccepted(Long tenantId, TenantQuotaType type, Instant acceptedAt) {
        if (tenantId == null) {
            return;
        }
        Instant countedAt = Objects.requireNonNullElseGet(acceptedAt, Instant::now);
        String period = YearMonth.from(countedAt.atZone(USAGE_PERIOD_ZONE)).toString();
        sysTenantUsageRepository.increment(tenantId, type.getCode(), period);
    }

    /**
     * 列出各项配额的套餐值、生效值和已用量
     *
     * @param tenant 带套餐配额的租户
     * @return {@link List} 配额用量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    public List<SysTenantUsageVO> listUsage(SysTenant tenant) {
        assertTarget(tenant.getId());
        TenantQuotas overrides = Objects.requireNonNullElse(tenant.getQuotaOverrides(), TenantQuotas.empty());
        return Arrays.stream(TenantQuotaType.values()).map(type -> SysTenantUsageVO.builder()
            .code(type.getCode())
            .period(type.isMonthly() ? month() : "")
            .planLimit(TenantQuotas.empty().limitOf(type, tenant.getPlanQuotas()))
            .limit(tenant.quotaLimit(type))
            .overridden(overrides.has(type))
            .used(used(tenant.getId(), type))
            .build()).toList();
    }

    /**
     * 当前租户上下文的生效额度，平台上下文不限
     *
     * @param type 配额种类
     * @return {@code long} 生效额度，-1 表示不限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    public long getCurrentLimit(TenantQuotaType type) {
        Long tenantId = UserContextHolder.tenantId();
        return tenantId == null ? TenantQuotas.UNLIMITED : requiredTenant(tenantId).quotaLimit(type);
    }

    /**
     * 删除十二个月以前的月度用量
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    @BizTransactional
    public void removeExpiredHistory() {
        WorkspaceContextGuard.assertPlatform();
        sysTenantUsageRepository.removeHistory(YearMonth.now(USAGE_PERIOD_ZONE).minusMonths(12).toString());
    }

    /**
     * 当前用量，成员和文件实时统计，消息取本月累计
     *
     * @param tenantId 租户 ID
     * @param type     配额种类
     * @return {@code long} 已用量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    private long used(Long tenantId, TenantQuotaType type) {
        return switch (type) {
            case MEMBER_COUNT -> memberCount(tenantId);
            case FILE_STORAGE_BYTES -> fileBytes(tenantId);
            case SMS_MONTHLY, EMAIL_MONTHLY -> sysTenantUsageRepository.findUsed(tenantId, type.getCode(), month());
        };
    }

    /**
     * 读取租户并校验访问范围，同时带出套餐配额
     *
     * @param tenantId 租户 ID
     * @return {@link SysTenant} 租户
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    private SysTenant requiredTenant(Long tenantId) {
        assertTarget(tenantId);
        return Optional.ofNullable(sysTenantRepository.findById(tenantId))
            .orElseThrow(() -> BizException.i18n("system.tenant.not-found"));
    }

    /**
     * 启用成员数，跨数据范围统计
     *
     * @param tenantId 租户 ID
     * @return {@code long} 启用成员数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    private long memberCount(Long tenantId) {
        return DataScopeContextHolder.callUnscoped(() -> sysTenantUserRepository.countActiveByTenantId(tenantId));
    }

    /**
     * 统计整个租户计入配额的文件大小，不受当前用户可见数据范围的限制
     *
     * @param tenantId 租户 ID
     * @return {@code long} 文件字节数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    private long fileBytes(Long tenantId) {
        return DataScopeContextHolder.callUnscoped(() -> sysFileRepository.countQuotaBytes(tenantId));
    }

    /**
     * 只允许平台或当前租户访问
     *
     * @param tenantId 租户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    private static void assertTarget(Long tenantId) {
        if (tenantId == null || UserContextHolder.session().isTenant()
            && !Objects.equals(tenantId, UserContextHolder.tenantId())) {
            throw BizException.i18n("common.row.not-accessible");
        }
    }

    /**
     * 额度不足时拒绝
     *
     * @param limit  生效额度
     * @param used   已用量
     * @param amount 本次新增量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    private static void requireCapacity(long limit, long used, long amount) {
        if (!TenantQuotas.permits(limit, used, amount)) {
            throw BizException.i18n("system.tenant-quota.exceeded");
        }
    }

    /**
     * 当前统计月份
     *
     * @return {@link String} yyyy-MM
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    private static String month() {
        return YearMonth.now(USAGE_PERIOD_ZONE).toString();
    }
}
