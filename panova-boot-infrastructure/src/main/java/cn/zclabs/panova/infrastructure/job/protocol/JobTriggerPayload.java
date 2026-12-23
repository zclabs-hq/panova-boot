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

package cn.zclabs.panova.infrastructure.job.protocol;

/**
 * 调度中心调用执行器 {@code /trigger} 的任务触发请求
 *
 * @param jobId                 任务 ID
 * @param executorHandler       任务处理器名称
 * @param executorParams        任务运行参数
 * @param executorBlockStrategy 阻塞处理策略
 * @param executorTimeout       超时秒数（不大于 0 表示不限制）
 * @param logId                 本次执行记录 ID
 * @param logDateTime           本次触发时间戳（毫秒）
 * @param glueType              运行模式，自研执行器仅接受 BEAN
 * @param glueSource            GLUE 源码正文，BEAN 模式下忽略
 * @param glueUpdatetime        GLUE 更新时间戳，BEAN 模式下忽略
 * @param broadcastIndex        分片序号
 * @param broadcastTotal        总分片数
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-11
 */
public record JobTriggerPayload(int jobId, String executorHandler, String executorParams,
                                String executorBlockStrategy, int executorTimeout, long logId, long logDateTime,
                                String glueType, String glueSource, long glueUpdatetime,
                                int broadcastIndex, int broadcastTotal) {
}
