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

package cn.zclabs.panova.modules.system.controller.vo.setting;

import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;

/**
 * 登录失败锁定策略结果：返回连续失败次数的保留时长、触发锁定的次数、第一次锁定时长和锁定时长上限
 *
 * @param failureWindowMinutes 连续失败次数的保留时长（分钟）
 * @param maxFailures          每连续失败多少次锁定一次
 * @param lockMinutes          第一次锁定的时长（分钟）
 * @param maxLockMinutes       锁定时长上限（分钟）
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-14
 */
@Schema(title = "登录失败锁定策略结果", description = "接口返回的登录失败锁定策略。")
public record SysLoginLockSettingVO(
    int failureWindowMinutes,
    int maxFailures,
    int lockMinutes,
    int maxLockMinutes) implements Serializable {

    @Serial
    private static final long serialVersionUID = 3184529671026453918L;

}
