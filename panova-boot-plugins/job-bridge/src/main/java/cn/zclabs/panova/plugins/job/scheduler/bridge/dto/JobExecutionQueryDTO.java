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

import cn.zclabs.panova.common.core.PageQuery;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 执行记录分页筛选条件，分页参数沿用项目 PageQuery
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
@Getter
@Setter
public class JobExecutionQueryDTO extends PageQuery {

    /**
     * 序列化版本
     */
    @Serial
    private static final long serialVersionUID = 7729451726940639574L;

    /**
     * 历史执行器分组 ID
     */
    private Integer jobGroup;

    /**
     * 任务 ID
     */
    private Integer jobId;

    /**
     * 执行记录状态
     */
    private Integer logStatus;

    /**
     * 上海时间范围
     */
    private String filterTime;
}
