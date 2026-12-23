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
import cn.zclabs.panova.modules.system.application.service.SysFileService;
import cn.zclabs.panova.modules.system.domain.model.FilePurgeBatchResult;
import cn.zclabs.panova.modules.system.infrastructure.file.FileProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 定时清理已标记删除的实际文件和数据库记录；未关联业务的正常文件不会被清理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-29
 */
@Component
@RequiredArgsConstructor
public class FileObjectCleanupJob {

    private final SysFileService sysFileService;

    private final FileProperties fileProperties;

    /**
     * 上次处理到的文件 ID，下次从这个 ID 之后继续；每次任务按配置限制处理批数
     * 扫到末尾后从头重试，避免反复处理失败文件而跳过后续文件
     */
    private volatile long nextCursor;

    /**
     * 分批清理已删除文件，有失败时把任务标记为失败，失败的文件在下一轮重试
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-29
     */
    @PanovaJob("panovaFileObjectCleanup")
    public void purgeDeletedFiles() {
        BackgroundIdentity.runAsPlatform("file-object-cleanup", () -> {
            long cursor = nextCursor;
            int removed = 0;
            int failed = 0;
            for (int batch = 0; batch < fileProperties.getCleanupMaxBatches(); batch++) {
                FilePurgeBatchResult result = sysFileService.purgeDeleted(cursor);
                removed += result.removed();
                failed += result.failed();
                if (result.lastId() <= cursor) {
                    cursor = 0;
                    break;
                }
                cursor = result.lastId();
            }
            nextCursor = cursor;
            PanovaJobContext.log("本次确认清理 {} 个文件，待重试 {} 个", removed, failed);
            if (failed > 0) {
                PanovaJobContext.handleFail(I18nUtils.getLogMessage("job.result.file-cleanup-failed"));
            }
        });
    }
}
