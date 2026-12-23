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

package cn.zclabs.panova.modules.system.controller.vo.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;

/**
 * 平台代入发起成功响应对象：返回专用代入 access token 与顶部条幅归属信息
 * 不返回 refresh token，代入会话不允许刷新续期，过期后须重新发起
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-21
 */
@Getter
@Setter
@Builder
@Schema(title = "平台代入发起结果", description = "接口返回的平台代入发起。")
public class SysImpersonationTokenVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 3492871045982104783L;

    /**
     * 代入会话主键（供前端订阅 / 自助退出时回传）
     */
    @Schema(title = "代入会话主键", description = "用于追踪本次代入操作的会话唯一标识。")
    private Long sessionId;

    /**
     * 专用代入 access token；前端在代入期间用此值替换 Authorization 头
     */
    @Schema(title = "代入访问令牌", description = "专用代入 access token；前端在代入期间用此值替换 Authorization 头。")
    private String accessToken;

    /**
     * Sa-Token 配置的请求头字段名（如 {@code Authorization}），方便前端切换
     */
    @Schema(title = "认证请求头", description = "后端读取 Sa-Token 时使用的 HTTP 请求头名称。")
    private String tokenName;

    /**
     * 代入 token 的预计过期时间
     */
    @Schema(title = "代入令牌过期时间", description = "代入会话使用的访问令牌预计失效时间。")
    private Instant expiredAt;

    /**
     * 发起人真实姓名（顶部条幅展示用）
     */
    @Schema(title = "发起人真实姓名", description = "发起代入操作的管理员真实姓名。")
    private String actorRealName;

    /**
     * 目标真实姓名（顶部条幅展示用）
     */
    @Schema(title = "目标真实姓名", description = "被代入用户在系统中登记的真实姓名。")
    private String targetRealName;

    /**
     * 目标登录账号（顶部条幅展示用，便于确认代入的具体账号）
     */
    @Schema(title = "目标登录账号", description = "被代入用户使用的登录账号。")
    private String targetAccount;

    /**
     * 目标租户名称（顶部条幅展示用）
     */
    @Schema(title = "目标租户名称", description = "用于展示和识别目标租户的名称。")
    private String targetTenantName;

    /**
     * 代入理由
     */
    @Schema(title = "代入理由", description = "发起代入操作时填写的原因，供审计查看。")
    private String reason;
}
