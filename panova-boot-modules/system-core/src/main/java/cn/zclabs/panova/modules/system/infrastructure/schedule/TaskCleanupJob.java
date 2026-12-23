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
import cn.zclabs.panova.modules.system.application.service.SysTaskService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 预设每 5 分钟处理任务中断和到期清理，迁移脚本默认停用
 * <p>
 * 任务记录和导入导出文件不设清理期限；本任务将长时间无进展的任务标为失败，并清理未登记的上传文件和已到期的附件压缩包
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-29
 */
@Component
@RequiredArgsConstructor
public class TaskCleanupJob {

    /**
     * 每批处理的任务数
     */
    private static final int BATCH_SIZE = 200;

    /**
     * 每次执行最多处理的批数，剩余的留到下次
     */
    private static final int MAX_BATCHES = 10;

    private final SysTaskService sysTaskService;

    /**
     * 依次处理中断和到期；单个任务到期处理失败时记录日志，下次执行时重试
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-29
     */
    @PanovaJob("panovaTaskCleanup")
    public void cleanup() {
        BackgroundIdentity.runAsPlatform("task-cleanup", () -> {
            // 1. 没有心跳的进行中任务、迟迟未开始的等待任务改为失败
            int interrupted = sysTaskService.failInterrupted();

            // 2. 到期任务按类型清理，上传任务删除未登记的对象，打包任务删除结果文件
            int expired = 0;
            for (int batch = 0; batch < MAX_BATCHES; batch++) {
                int handled = sysTaskService.expireDue(BATCH_SIZE);
                expired += handled;
                if (handled < BATCH_SIZE) {
                    break;
                }
            }

            PanovaJobContext.log("中断 {} 个任务，到期处理 {} 个", interrupted, expired);
        });
    }
}
