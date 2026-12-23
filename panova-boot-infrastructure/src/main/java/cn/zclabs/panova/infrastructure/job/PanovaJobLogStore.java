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

package cn.zclabs.panova.infrastructure.job;

import cn.zclabs.panova.infrastructure.job.protocol.JobLogChunkPayload;

/**
 * 任务执行日志持久化与按行分片读取接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public interface PanovaJobLogStore {

    /**
     * 追加单条日志到目标执行日志文件
     *
     * @param logId       执行记录 ID
     * @param logDateTime 触发时间戳（毫秒）
     * @param line        已格式化的单行日志内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    void appendLine(long logId, long logDateTime, String line);

    /**
     * 从指定起始行读取执行日志分片
     *
     * @param logId       执行记录 ID
     * @param logDateTime 触发时间戳（毫秒）
     * @param fromLineNum 起始行号（从 1 开始）
     * @param running     该执行记录是否仍在运行
     * @return {@link JobLogChunkPayload} 日志分片结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    JobLogChunkPayload readLines(long logId, long logDateTime, int fromLineNum, boolean running);

    /**
     * 按配置的保留天数清理过期日志目录
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    void cleanupExpiredLogs();
}
