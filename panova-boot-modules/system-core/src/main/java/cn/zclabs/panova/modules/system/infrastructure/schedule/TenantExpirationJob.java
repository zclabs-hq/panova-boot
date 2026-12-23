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
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.job.PanovaJob;
import cn.zclabs.panova.infrastructure.job.PanovaJobContext;
import cn.zclabs.panova.modules.system.application.service.SysTenantService;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 租户到期巡检任务：每天凌晨扫描已过订阅到期日仍启用的租户
 * 逐个调用应用服务的状态变更方法停用并下线在线会话，不在本类内批量处理，
 * 保证每次停用是独立事务，单个失败不影响其余租户
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TenantExpirationJob {

    private final SysTenantService sysTenantService;

    /**
     * 由任务执行器扫描并调用
     * 停用已到期的启用租户；单个失败不影响其他租户，任务以平台身份执行并自带 traceId
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    @SuppressWarnings("unused")
    @PanovaJob("panovaTenantExpiration")
    public void disableTenantsOnSchedule() {
        PanovaJobContext.log("到期租户巡检开始");
        BackgroundIdentity.runAsPlatform("tenant-expiry-reaper", this::disableExpiredTenants);
    }

    /**
     * 逐个停用已到期的启用租户，单个失败不影响其余租户，并向调度中心报告失败
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    private void disableExpiredTenants() {
        List<SysTenant> expired = sysTenantService.listExpiredActiveTenants();
        if (expired.isEmpty()) {
            PanovaJobContext.log("到期租户巡检完成: 无待处理租户");
            return;
        }

        // 1. 逐个按当前状态停用，扫描后已经续期的租户不会被停用
        int disabled = 0;
        int failures = 0;
        for (SysTenant tenant : expired) {
            try {
                if (sysTenantService.disableExpiredTenant(tenant.getId())) {
                    disabled++;
                }
            } catch (RuntimeException ex) {
                // 2. 单个租户失败只记告警，继续处理本轮其他租户
                log.warn("到期租户停用失败: tenantId={}", tenant.getId(), ex);
                failures++;
            }
        }
        log.info("到期租户巡检完成, 命中={}, 成功停用={}, 失败={}", expired.size(), disabled, failures);
        PanovaJobContext.log("到期租户巡检完成: 命中={}, 成功停用={}, 失败={}", expired.size(), disabled, failures);
        if (failures > 0) {
            PanovaJobContext.handleFail(I18nUtils.getLogMessage("job.result.tenant-expiration-failed", failures));
            throw new IllegalStateException("到期租户停用失败 %d 个".formatted(failures));
        }
    }
}
