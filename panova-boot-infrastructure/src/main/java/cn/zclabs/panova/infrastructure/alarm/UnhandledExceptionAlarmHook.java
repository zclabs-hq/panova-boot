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

package cn.zclabs.panova.infrastructure.alarm;

/**
 * 未处理异常的告警回调，由 system-core 的 {@code SysAlarmHook} 实现
 * 只在全局异常处理排除业务异常、准备返回 500 时调用；没有实现时不告警
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-30
 */
public interface UnhandledExceptionAlarmHook {

    /**
     * 接收一次未处理异常；实现应异步执行并自行处理失败，不能影响原请求的响应
     *
     * @param alarm 告警内容，已在请求线程中取值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-30
     */
    void alarm(UnhandledExceptionAlarm alarm);
}
