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
import cn.zclabs.panova.modules.system.application.service.SysImpersonationSessionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 定时处理已经过期的代入会话；代入令牌到期后 Sa-Token 登录态会自己过期，但代入记录可能仍为
 * {@code ACTIVE}，导致发起人无法再次发起代入；本任务定期将超时记录批量标记为 {@code EXPIRED}
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-21
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ImpersonationSessionExpirationJob {

    private final SysImpersonationSessionService sysImpersonationSessionService;

    /**
     * 由任务执行器扫描并调用
     * 处理超时的代入会话，超时标准由应用服务根据令牌有效期计算
     * 任务以平台身份执行并自带 traceId，便于把一次巡检的日志串起来
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    @SuppressWarnings("unused")
    @PanovaJob("panovaImpersonationSessionExpiration")
    public void expireSessionsOnSchedule() {
        PanovaJobContext.log("代入会话过期巡检开始");
        BackgroundIdentity.runAsPlatform("impersonation-session-reaper", () -> {
            try {
                sysImpersonationSessionService.expireTimedOutSessions();
                PanovaJobContext.log("代入会话过期巡检完成");
            } catch (RuntimeException ex) {
                log.error("代入会话过期巡检执行失败", ex);
                PanovaJobContext.log("代入会话过期巡检失败: {}", ex.getClass().getSimpleName());
                PanovaJobContext.handleFail(I18nUtils.getLogMessage("job.result.impersonation-expiration-failed"));
                throw ex;
            }
        });
    }
}
