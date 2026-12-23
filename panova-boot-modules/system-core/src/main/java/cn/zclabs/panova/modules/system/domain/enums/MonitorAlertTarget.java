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

package cn.zclabs.panova.modules.system.domain.enums;

/**
 * 监控告警的检查项，枚举名同时作为 Redis 告警状态的字段名与消息变量值
 * <p>
 * 消息里按接收人语言把枚举名翻译为 {@link #TARGET_KEY_PREFIX} 或 {@link #REASON_KEY_PREFIX} 下的文案
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
public enum MonitorAlertTarget {

    /**
     * 实例健康检查
     */
    INSTANCE_HEALTH,

    /**
     * 实例心跳
     */
    INSTANCE_OFFLINE,

    /**
     * CPU 使用率
     */
    CPU,

    /**
     * JVM 堆内存使用率
     */
    HEAP,

    /**
     * 数据库连接池使用率
     */
    DB_POOL,

    /**
     * 磁盘使用率
     */
    DISK,

    /**
     * 单周期 HTTP 5xx 错误率
     */
    ERROR_RATE;

    /**
     * 指标与恢复项名称的 i18n 键前缀
     */
    public static final String TARGET_KEY_PREFIX = "system.monitor.alert.target";

    /**
     * 实例异常原因的 i18n 键前缀，只用到 {@link #INSTANCE_HEALTH} 与 {@link #INSTANCE_OFFLINE}
     */
    public static final String REASON_KEY_PREFIX = "system.monitor.alert.reason";
}
