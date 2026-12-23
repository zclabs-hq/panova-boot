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

package cn.zclabs.panova.infrastructure.security;

/**
 * 工作区 IP 白名单请求校验回调，由业务模块提供实现并在登录拦截器恢复工作区上下文后执行
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
public interface WorkspaceIpAllowHook {

    /**
     * 校验当前已登录请求的客户端 IP 是否满足目标工作区的全请求 IP 白名单策略
     *
     * @param tenantId 目标工作区租户 ID，平台后台为 {@code null}
     * @param clientIp 客户端真实 IP
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    void assertRequestAllowed(Long tenantId, String clientIp);
}
