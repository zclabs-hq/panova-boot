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

package cn.zclabs.panova.modules.system.api.enums;

/**
 * 系统监控中依赖服务的健康状态，按枚举名序列化给前端
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
public enum MonitorDependencyStatus {

    /**
     * 正常
     */
    UP,

    /**
     * 异常或不可达
     */
    DOWN,

    /**
     * 未启用或未配置
     */
    DISABLED,

    /**
     * 无法判断，如探测失败或当前环境不支持
     */
    UNKNOWN
}
