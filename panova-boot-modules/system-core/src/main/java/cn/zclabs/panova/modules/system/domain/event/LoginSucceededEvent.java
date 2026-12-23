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

package cn.zclabs.panova.modules.system.domain.event;

import cn.zclabs.panova.modules.system.api.enums.LoginDevice;

import java.time.Instant;

/**
 * 登录会话持久化并提交后发布的领域事件，用于异步执行异地与新设备登录风险检测
 *
 * @param sessionId    本次新建登录会话 ID
 * @param userId       登录用户 ID
 * @param tenantId     本次进入的工作区租户 ID，平台后台为 {@code null}
 * @param loginDevice  登录端类型
 * @param clientIp     客户端真实 IP
 * @param clientRegion 离线归属地文本
 * @param userAgent    客户端 User-Agent 原文
 * @param loginTime    登录成功时刻
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
public record LoginSucceededEvent(
    Long sessionId,
    Long userId,
    Long tenantId,
    LoginDevice loginDevice,
    String clientIp,
    String clientRegion,
    String userAgent,
    Instant loginTime) {
}
