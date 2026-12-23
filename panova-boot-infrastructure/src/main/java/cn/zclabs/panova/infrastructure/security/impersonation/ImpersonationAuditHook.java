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

package cn.zclabs.panova.infrastructure.security.impersonation;

import cn.zclabs.panova.common.context.OriginContext;

import java.util.Optional;

/**
 * 记录平台管理员代入租户用户后的请求，由 system-core 的 {@code SysImpersonationSessionService} 实现
 * 登录拦截器建立身份后，仅对代入设备调用此接口；调用发生在接口注解鉴权之前
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-21
 */
public interface ImpersonationAuditHook {

    /**
     * Sa-Token 终端设备类型：平台代入 token
     */
    String DEVICE_TYPE_IMPERSONATION = "IMPERSONATION";

    /**
     * 查找当前访问令牌对应的有效代入记录，更新最近审计时间和请求审计日志，并返回真实操作人
     * 实现应自行处理审计异常，避免中断业务请求；登录拦截器不再捕获此接口抛出的异常
     *
     * @param accessTokenValue 已通过登录态校验的访问令牌明文；不表示接口权限已通过
     * @param requestPath      当前请求路径，用于审计日志
     * @return {@link Optional} 进行中代入的真实操作人；没有进行中的代入或查询失败时为空，日志随之记在被代入用户名下
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    Optional<OriginContext.Impersonator> audit(String accessTokenValue, String requestPath);
}
