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
import cn.zclabs.panova.infrastructure.job.PanovaJob;
import cn.zclabs.panova.modules.system.application.service.SysTenantQuotaService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 清理超过保留期的历史用量
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
@Component
@RequiredArgsConstructor
public class TenantUsageCleanupJob {
    private final SysTenantQuotaService sysTenantQuotaService;

    /**
     * 按月份清理超过保留期的统计
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    @PanovaJob("panovaTenantUsageCleanup")
    public void cleanup() {
        BackgroundIdentity.runAsPlatform("tenant-usage-cleanup", sysTenantQuotaService::removeExpiredHistory);
    }
}
