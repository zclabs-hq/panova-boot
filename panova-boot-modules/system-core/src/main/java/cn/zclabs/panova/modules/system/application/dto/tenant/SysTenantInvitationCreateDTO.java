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

package cn.zclabs.panova.modules.system.application.dto.tenant;

import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 按选定的登录方式提交租户邀请，避免混淆纯数字账号和手机号
 *
 * @param identityType 登录账号、手机号或邮箱
 * @param identifier   对方的登录标识
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
@Schema(title = "发出租户邀请请求", description = "按登录账号、已验证的手机号或邮箱邀请已有用户。")
public record SysTenantInvitationCreateDTO(
    @NotNull(message = "{system.tenant-invitation.validation.lookup-type.required}")
    @Schema(title = "查找方式", allowableValues = {"ACCOUNT", "PHONE", "EMAIL"}, example = "ACCOUNT")
    IdentityType identityType,
    @NotBlank(message = "{common.validation.value.required}")
    @Size(max = 128, message = "{common.validation.text.too-long}")
    @Schema(title = "受邀人登录标识", description = "手机号可带国际区号，未带区号的大陆手机号按 +86 处理。", example = "ZhangSan")
    String identifier) {
}
