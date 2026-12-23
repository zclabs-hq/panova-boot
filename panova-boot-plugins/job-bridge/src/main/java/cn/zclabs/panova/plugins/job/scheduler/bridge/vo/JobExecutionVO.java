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

package cn.zclabs.panova.plugins.job.scheduler.bridge.vo;

/**
 * 任务执行记录
 *
 * @param id                     执行记录 ID
 * @param jobGroup               执行器分组 ID
 * @param jobId                  任务 ID
 * @param executorAddress        执行器地址
 * @param executorHandler        任务处理器名称
 * @param executorParam          执行参数
 * @param executorShardingParam  分片参数
 * @param executorFailRetryCount 失败重试次数
 * @param triggerTime            触发时间
 * @param triggerCode            触发结果码
 * @param triggerMsg             触发说明
 * @param handleTime             处理时间
 * @param handleCode             处理结果码
 * @param handleMsg              处理说明
 * @param alarmStatus            告警状态
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public record JobExecutionVO(Long id, Integer jobGroup, Integer jobId, String executorAddress,
                             String executorHandler, String executorParam, String executorShardingParam,
                             Integer executorFailRetryCount, String triggerTime, Integer triggerCode,
                             String triggerMsg, String handleTime, Integer handleCode, String handleMsg,
                             Integer alarmStatus) {
}
