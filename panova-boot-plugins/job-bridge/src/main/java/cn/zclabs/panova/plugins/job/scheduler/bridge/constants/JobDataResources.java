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

package cn.zclabs.panova.plugins.job.scheduler.bridge.constants;

/**
 * 任务调度的数据资源编码，供角色 READ / WRITE 规则使用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public final class JobDataResources {

    /**
     * 执行器配置
     */
    public static final String EXECUTOR = "job.executor";

    /**
     * 任务配置与代码
     */
    public static final String TASK = "job.task";

    /**
     * 历史执行记录
     */
    public static final String EXECUTION = "job.execution";

    private JobDataResources() {
    }
}
