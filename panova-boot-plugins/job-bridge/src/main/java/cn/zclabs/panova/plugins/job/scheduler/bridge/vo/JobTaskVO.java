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
 * 任务列表与详情字段，不包含脚本源码
 *
 * @param id                     任务 ID
 * @param jobGroup               执行器分组 ID
 * @param name                   任务名称
 * @param addTime                创建时间
 * @param updateTime             更新时间
 * @param author                 负责人
 * @param alarmEmail             告警邮箱
 * @param scheduleType           调度类型
 * @param scheduleConf           Cron 表达式或固定间隔秒数
 * @param misfireStrategy        过期策略
 * @param executorRouteStrategy  路由策略
 * @param executorHandler        任务处理器名称
 * @param executorParam          执行参数
 * @param executorBlockStrategy  阻塞策略
 * @param executorTimeout        执行超时秒数
 * @param executorFailRetryCount 失败重试次数
 * @param glueType               任务运行类型
 * @param glueRemark             代码备注
 * @param glueUpdatetime         代码更新时间
 * @param childJobId             逗号分隔的子任务 ID
 * @param triggerStatus          调度状态
 * @param triggerLastTime        上次触发时间，epoch 毫秒
 * @param triggerNextTime        下次触发时间，epoch 毫秒
 * @param version                配置版本号
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public record JobTaskVO(Integer id, Integer jobGroup, String name, String addTime, String updateTime,
                        String author, String alarmEmail, String scheduleType, String scheduleConf,
                        String misfireStrategy, String executorRouteStrategy, String executorHandler,
                        String executorParam, String executorBlockStrategy, Integer executorTimeout,
                        Integer executorFailRetryCount, String glueType, String glueRemark,
                        String glueUpdatetime, String childJobId, Integer triggerStatus,
                        long triggerLastTime, long triggerNextTime, Integer version) {
}
