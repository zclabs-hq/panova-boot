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
import cn.zclabs.panova.infrastructure.job.PanovaJobContext;
import cn.zclabs.panova.modules.system.application.service.SysMessageDeliveryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 默认每天 02:30 按系统设置的保留天数删除过期的发送明细；保留天数为 0 时不删除，迁移脚本默认停用
 * 只删明细，消息主记录、统计和幂等键保留；公告的名单、阅读和回执状态不在清理范围内
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Component
@RequiredArgsConstructor
public class MessageCleanupJob {

    /**
     * 每批删除的明细数，每批单独提交，避免长事务锁住大量行
     */
    private static final int BATCH_SIZE = 1000;

    /**
     * 每次执行最多处理的批数，剩余的留到下次
     */
    private static final int MAX_BATCHES = 100;

    private final SysMessageDeliveryService sysMessageDeliveryService;

    /**
     * 分批删除过期明细，一批不满时说明已删完
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    @PanovaJob("panovaMessageCleanup")
    public void cleanup() {
        BackgroundIdentity.runAsPlatform("message-cleanup", () -> {
            int removed = 0;
            for (int batch = 0; batch < MAX_BATCHES; batch++) {
                int deleted = sysMessageDeliveryService.removeExpired(BATCH_SIZE);
                removed += deleted;
                if (deleted < BATCH_SIZE) {
                    break;
                }
            }
            PanovaJobContext.log("删除 {} 条过期的发送明细", removed);
        });
    }
}
