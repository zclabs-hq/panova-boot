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

import cn.zclabs.panova.common.constants.Chars;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.Objects;

/**
 * 新增或修改任务的字段
 *
 * @param id                     任务 ID，更新时以路径中的 ID 为准
 * @param jobGroup               执行器分组 ID
 * @param name                   任务名称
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
 * @param glueSource             代码正文
 * @param glueRemark             代码备注
 * @param childJobId             逗号分隔的子任务 ID
 * @param version                乐观锁版本号，修改时必传，新增时为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public record JobTaskSaveDTO(Integer id, @NotNull @Min(1) Integer jobGroup,
                             @NotBlank String name, @NotBlank String author, String alarmEmail,
                             @NotBlank String scheduleType, String scheduleConf,
                             @NotBlank String misfireStrategy, @NotBlank String executorRouteStrategy,
                             String executorHandler, String executorParam,
                             @NotBlank String executorBlockStrategy, @Min(0) Integer executorTimeout,
                             @Min(0) Integer executorFailRetryCount, @NotBlank String glueType,
                             String glueSource, String glueRemark, String childJobId,
                             @Min(value = 0, message = "{common.validation.version.required}") Integer version) {
    /**
     * 将空处理器名称补为空字符串，以兼容原生 GLUE 保存
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public JobTaskSaveDTO {
        executorHandler = Objects.requireNonNullElse(executorHandler, Chars.EMPTY);
    }
}
