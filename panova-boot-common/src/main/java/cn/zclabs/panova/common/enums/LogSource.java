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

package cn.zclabs.panova.common.enums;

/**
 * 日志的执行来源，由入口写入 {@link cn.zclabs.panova.common.context.OriginContext}
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@ContractEnum(dict = true)
public enum LogSource {

    /**
     * 管理后台的请求
     */
    WEB,

    /**
     * 开放接口的调用，由开放应用的令牌端点和统一入口设置
     */
    API,

    /**
     * 定时任务
     */
    JOB,

    /**
     * 既不在请求中也不在任务中，入口没有设置来源时取此值
     */
    SYSTEM,

    /**
     * 绕过应用直接改库，只由数据变更触发器写入
     */
    DATABASE
}
