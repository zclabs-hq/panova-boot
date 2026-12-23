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
 * 当前进行中代入会话响应对象：供代入用户刷新页面后恢复顶部提示条，仅返回提示条展示所需的归属信息；
 * 不同于平台审计 {@link SysImpersonationSessionVO}，此处不返回发起人 IP、归属地、User-Agent 等审计明细，
 * 避免向被代入的租户会话暴露平台侧细节
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-21
 */
@Getter
@Setter
@Builder
@Schema(title = "当前进行中的代入会话", description = "当前仍处于生效状态的代入会话；没有时为空。")
public class SysImpersonationCurrentVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 6120384756019283746L;

    /**
     * 代入会话主键
     */
    @Schema(title = "代入会话主键", description = "用于追踪本次代入操作的会话唯一标识。")
    private Long sessionId;

    /**
     * 发起人用户ID
     */
    @Schema(title = "发起人用户 ID", description = "用于标识发起人用户的唯一编号。")
    private Long actorUserId;

    /**
     * 发起人真实姓名（顶部提示条展示用）
     */
    @Schema(title = "发起人真实姓名", description = "发起代入操作的管理员真实姓名。")
    private String actorRealName;

    /**
     * 目标用户ID
     */
    @Schema(title = "目标用户 ID", description = "用于标识目标用户的唯一编号。")
    private Long targetUserId;

    /**
     * 目标登录账号（顶部提示条展示用）
     */
    @Schema(title = "目标登录账号", description = "被代入用户使用的登录账号。")
    private String targetAccount;

    /**
     * 目标真实姓名（顶部提示条展示用）
     */
    @Schema(title = "目标真实姓名", description = "被代入用户在系统中登记的真实姓名。")
    private String targetRealName;

    /**
     * 目标租户ID
     */
    @Schema(title = "目标租户 ID", description = "用于标识目标租户的唯一编号。")
    private Long targetTenantId;

    /**
     * 目标租户名称（顶部提示条展示用）
     */
    @Schema(title = "目标租户名称", description = "用于展示和识别目标租户的名称。")
    private String targetTenantName;

    /**
     * 代入理由
     */
    @Schema(title = "代入理由", description = "发起代入操作时填写的原因，供审计查看。")
    private String reason;

    /**
     * 代入令牌预计过期时间，按开始时间叠加令牌有效期推导，作为提示条倒计时来源
     */
    @Schema(title = "代入令牌预计过期时间", description = "当前代入令牌预计失效的时间。")
    private Instant expiredAt;
}
