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
 * 登录会话安全策略结果：按登录端分别返回同端最大在线数与免登录保持时长（分钟）
 *
 * @param webMaxSessions              浏览器端同端最大在线数；-1 表示不限制
 * @param webRetentionMinutes         浏览器端勾选“记住我”后的免登录保持时长（分钟）
 * @param webSessionMinutes           浏览器端未勾选“记住我”时的会话时长（分钟）
 * @param mobileAppMaxSessions        移动端 App 同端最大在线数；-1 表示不限制
 * @param mobileAppRetentionMinutes   移动端 App 免登录保持时长（分钟）
 * @param miniProgramMaxSessions      小程序端同端最大在线数；-1 表示不限制
 * @param miniProgramRetentionMinutes 小程序端免登录保持时长（分钟）
 * @param pdaAppMaxSessions           PDA 端同端最大在线数；-1 表示不限制
 * @param pdaAppRetentionMinutes      PDA 端免登录保持时长（分钟）
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-21
 */
@Schema(title = "登录会话安全策略结果", description = "登录会话安全策略结果（按登录端分别配置）。")
public record SysLoginSessionSettingVO(
    int webMaxSessions,
    int webRetentionMinutes,
    int webSessionMinutes,
    int mobileAppMaxSessions,
    int mobileAppRetentionMinutes,
    int miniProgramMaxSessions,
    int miniProgramRetentionMinutes,
    int pdaAppMaxSessions,
    int pdaAppRetentionMinutes) implements Serializable {

    @Serial
    private static final long serialVersionUID = -3578439374596710407L;

}
