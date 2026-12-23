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

package cn.zclabs.panova.modules.system.application.dto.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 平台代入发起请求对象：目标租户/目标用户/代入理由均必填，缺任一项即拒绝，理由原样保存到代入记录
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-21
 */
@Getter
@Setter
@Schema(title = "平台代入发起请求", description = "用于由平台管理员发起用户代入操作。")
public class SysImpersonationStartDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = -6593739035854766876L;

    /**
     * 目标租户ID
     */
    @Schema(title = "目标租户 ID", description = "用于标识目标租户的唯一编号。", requiredMode = Schema.RequiredMode.REQUIRED, example = "1888888888888888888")
    @NotNull(message = "{auth.validation.target-tenant.required}")
    @Positive(message = "{auth.validation.target-tenant.required}")
    private Long targetTenantId;

    /**
     * 目标用户ID
     */
    @Schema(title = "目标用户 ID", description = "用于标识目标用户的唯一编号。", requiredMode = Schema.RequiredMode.REQUIRED, example = "1777777777777777777")
    @NotNull(message = "{auth.validation.target-user.required}")
    @Positive(message = "{auth.validation.target-user.required}")
    private Long targetUserId;

    /**
     * 代入理由（必填，1~256 字符）
     */
    @Schema(title = "代入理由", description = "发起平台代入操作时填写的原因，便于后续审计。", requiredMode = Schema.RequiredMode.REQUIRED, example = "排查租户工单 TICKET-12345")
    @NotBlank(message = "{auth.validation.reason.required}")
    @Size(max = 256, message = "{auth.validation.reason.max-length}")
    private String reason;
}
