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
import cn.zclabs.panova.modules.system.application.service.SysLoginSessionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 定时把到期仍为 ACTIVE 的登录会话标成 EXPIRED
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-21
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LoginSessionExpirationJob {

    /**
     * 单轮调度最多处理的过期会话批次数，避免持续占用调度线程
     */
    private static final int MAX_BATCHES = 20;

    private final SysLoginSessionService sysLoginSessionService;

    /**
     * 由任务执行器扫描并调用
     * 单次最多处理 20 批到期会话，避免一次巡检拖太久
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    @SuppressWarnings("unused")
    @PanovaJob("panovaLoginSessionExpiration")
    public void expireSessionsOnSchedule() {
        PanovaJobContext.log("登录会话过期巡检开始");
        BackgroundIdentity.runAsPlatform("login-session-expiry-reaper", () -> {
            try {
                int batches = 0;
                int total = 0;
                while (batches < MAX_BATCHES) {
                    int expired = sysLoginSessionService.expireStaleSessions();
                    if (expired == 0) {
                        break;
                    }
                    batches++;
                    total += expired;
                }
                PanovaJobContext.log("登录会话过期巡检完成: 批次={}, 过期会话={}", batches, total);
            } catch (RuntimeException ex) {
                log.error("登录会话过期巡检执行失败", ex);
                PanovaJobContext.log("登录会话过期巡检失败: {}", ex.getClass().getSimpleName());
                PanovaJobContext.handleFail(I18nUtils.getLogMessage("job.result.login-session-expiration-failed"));
                throw ex;
            }
        });
    }
}
