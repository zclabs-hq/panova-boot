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
 * 当前任务代码
 *
 * @param id             任务 ID
 * @param jobGroup       执行器分组 ID
 * @param glueType       任务运行类型
 * @param glueSource     代码正文
 * @param glueRemark     代码备注
 * @param glueUpdatetime 代码更新时间
 * @param version        所属任务的配置版本号
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public record JobCodeVO(Integer id, Integer jobGroup, String glueType, String glueSource,
                        String glueRemark, String glueUpdatetime, Integer version) {
}
