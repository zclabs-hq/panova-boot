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

package cn.zclabs.panova.plugins.job.scheduler.bridge.dto;

import java.util.List;

/**
 * 独立调度端 {@code panova-job-server} 推送到主应用告警桥接接口的任务失败载荷
 *
 * @param executionId  执行记录 ID，作为消息中心幂等业务键
 * @param taskId       任务 ID
 * @param taskDesc     任务名称摘要
 * @param executorName 执行器名称摘要
 * @param alarmEmails  去重后的告警邮箱列表
 * @param alarmContent 去除 HTML 后的纯文本失败说明
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-25
 */
public record JobAlarmDispatchDTO(long executionId,
                                  int taskId,
                                  String taskDesc,
                                  String executorName,
                                  List<String> alarmEmails,
                                  String alarmContent) {
}
