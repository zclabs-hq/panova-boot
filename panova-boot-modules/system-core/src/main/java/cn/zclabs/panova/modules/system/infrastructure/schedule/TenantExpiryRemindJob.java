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

package cn.zclabs.panova.modules.system.infrastructure.schedule;

import cn.zclabs.panova.common.context.BackgroundIdentity;
import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.job.PanovaJob;
import cn.zclabs.panova.infrastructure.job.PanovaJobContext;
import cn.zclabs.panova.modules.system.api.message.SysMessageApi;
import cn.zclabs.panova.modules.system.api.message.dto.MessageSendCommandDTO;
import cn.zclabs.panova.modules.system.application.service.SysSettingValueService;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantUserRepository;
import cn.zclabs.panova.modules.system.infrastructure.message.scene.SysNoticeMessageSceneProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 按租户到期日和配置的提醒天数，向所有者及租户管理员发送站内提醒，重复执行不重复发送
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */

@Slf4j
@Component
@RequiredArgsConstructor
public class TenantExpiryRemindJob {
    /**
     * 系统任务审计名称
     */
    private static final String JOB_NAME = "tenant-expiry-remind";

    private final SysSettingValueService sysSettingValueService;

    private final SysTenantRepository sysTenantRepository;
    private final SysTenantUserRepository sysTenantUserRepository;

    private final SysMessageApi sysMessageApi;

    /**
     * 每日检查哪些租户需要提醒，用消息业务键避免重复发送
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    @PanovaJob("panovaTenantExpiryRemind")
    public void remind() {
        BackgroundIdentity.runAsPlatform(JOB_NAME, this::sendReminders);
    }

    /**
     * 单个租户失败不阻止其余租户，任务仍报告失败以便重试
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    private void sendReminders() {
        // 1. 按业务时区计算提醒日期，同时检查到期后的第一天
        LocalDate today = LocalDate.now(SysTenant.EXPIRATION_ZONE);
        List<Integer> days = Objects.requireNonNullElse(
            sysSettingValueService.getMessageSetting(null).tenantExpiryReminderDays(), List.of(7, 1));
        Set<LocalDate> dates = days.stream()
            .map(today::plusDays)
            .collect(Collectors.toCollection(LinkedHashSet::new));
        dates.add(today.minusDays(1));

        // 2. 跳过已过宽限期或没有有效管理员的租户，按租户、到期日和剩余天数去重发送
        int failures = 0;
        for (SysTenant tenant : sysTenantRepository.findExpiringOn(List.copyOf(dates))) {
            long remaining = ChronoUnit.DAYS.between(today, tenant.getExpiredDate());
            if (tenant.subscriptionState(today, 0) == SysTenant.SubscriptionState.EXPIRED) {
                continue;
            }
            List<Long> recipients = sysTenantUserRepository.findActiveAdminUserIds(tenant.getId());
            if (recipients.isEmpty()) {
                continue;
            }
            MessageSendCommandDTO command = MessageSendCommandDTO.of(SysNoticeMessageSceneProvider.TENANT_EXPIRING)
                .bizKey("tenant:%s:%s:%s".formatted(tenant.getId(), tenant.getExpiredDate(), remaining))
                .variable("tenantName", tenant.getName())
                .variable("expireDate", tenant.getExpiredDate().toString())
                .variable("graceUntil", tenant.graceUntil().toString())
                .channels(MessageChannel.IN_APP);
            recipients.forEach(command::user);
            try {
                BackgroundIdentity.runInWorkspace(JOB_NAME, tenant.getId(), () -> sysMessageApi.send(command));
            } catch (RuntimeException ex) {
                log.warn("租户到期提醒失败: tenantId={}", tenant.getId(), ex);
                failures++;
            }
        }

        // 3. 汇总发送失败，让调度器报告失败，便于后续重试
        if (failures > 0) {
            PanovaJobContext.handleFail(I18nUtils.getLogMessage("job.result.tenant-reminder-failed", failures));
            throw new IllegalStateException("租户到期提醒失败 %d 个".formatted(failures));
        }
    }
}
