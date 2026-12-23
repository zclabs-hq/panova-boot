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
import cn.zclabs.panova.modules.system.application.service.SysRecycleBinService;
import cn.zclabs.panova.modules.system.domain.entity.SysRecycleBin;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.BooleanUtils;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

/**
 * 定时物理清理已到期的回收站记录；永久保留（{@code expire_at IS NULL}）和未到期记录不受影响
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RecycleBinPurgeJob {

    /**
     * 后台执行身份任务标识
     */
    private static final String JOB_NAME = "recycle-bin-purge";

    /**
     * 单批拉取的最大记录数
     */
    private static final int BATCH_SIZE = 200;

    /**
     * 单次调度最多执行的批数，避免大批量清理长时间占用调度线程
     */
    private static final int MAX_BATCHES = 20;

    private final SysRecycleBinService sysRecycleBinService;

    /**
     * 分批扫描已到期的可恢复记录，按记录所属工作区切换身份逐条物理清理；单条失败记录日志并跳过，不阻塞整批
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @PanovaJob("panovaRecycleBinPurge")
    public void purgeExpired() {
        // 1. 初始化清理时间与游标，限制单次调度的最大批次数
        Instant now = Instant.now();
        long cursor = 0L;
        int purged = 0;
        int skipped = 0;
        int failed = 0;

        for (int batch = 0; batch < MAX_BATCHES; batch++) {
            // 2. 在平台身份下按主键游标拉取到期可恢复记录，空批直接结束
            final long currentCursor = cursor;
            List<SysRecycleBin> dueRecords = BackgroundIdentity.callAsPlatform(JOB_NAME,
                () -> sysRecycleBinService.listExpiredBatch(now, currentCursor, BATCH_SIZE));
            if (dueRecords.isEmpty()) {
                break;
            }

            // 3. 逐条切换所属工作区执行物理清理并推进游标，防止未装配模块的过期行阻塞后续记录
            for (SysRecycleBin item : dueRecords) {
                if (item.getId() != null && item.getId() > cursor) {
                    cursor = item.getId();
                }
                try {
                    boolean cleaned = BooleanUtils.isTrue(BackgroundIdentity.callInWorkspace(
                        JOB_NAME, item.getTenantId(), () -> sysRecycleBinService.purgeExpiredSingle(item.getId(), now)));
                    if (cleaned) {
                        purged++;
                    } else {
                        skipped++;
                    }
                } catch (Exception ex) {
                    failed++;
                    log.error("回收站到期记录清理失败: id={}, tenantId={}, bizType={}, bizId={}",
                        item.getId(), item.getTenantId(), item.getBizType(), item.getBizId(), ex);
                }
            }

            if (dueRecords.size() < BATCH_SIZE || cursor <= currentCursor) {
                break;
            }
        }

        PanovaJobContext.log("回收站到期清理完成：清理 {} 条，跳过 {} 条，失败 {} 条", purged, skipped, failed);
        if (failed > 0) {
            PanovaJobContext.handleFail(I18nUtils.getLogMessage("job.result.recycle-bin-purge-failed", failed));
        }
    }
}
