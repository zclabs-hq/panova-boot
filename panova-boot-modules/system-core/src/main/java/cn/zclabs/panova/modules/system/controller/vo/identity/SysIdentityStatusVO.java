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

package cn.zclabs.panova.modules.system.controller.vo.identity;

import cn.zclabs.panova.modules.system.api.enums.IdentityStatus;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;

/**
 * 登录方式状态
 *
 * @param identityType        登录方式
 * @param status              状态
 * @param maskedValue         掩码后的地址；账号方式为登录账号原文，扫码平台为平台昵称，未绑定时为空
 * @param verifiedAt          完成验证的时间，未验证时为空
 * @param credentialUpdatedAt 密码最近修改时间，只有账号方式返回
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-07
 */
@Builder
@Schema(title = "登录方式状态", description = "账号、邮箱、手机号和扫码平台账号各自的验证状态和掩码后的地址。")
public record SysIdentityStatusVO(
    @Schema(title = "登录方式", example = "EMAIL") IdentityType identityType,
    @Schema(title = "状态", description = "VERIFIED 已验证，UNVERIFIED 未验证，UNBOUND 未绑定。", example = "VERIFIED")
    IdentityStatus status,
    @Schema(title = "掩码地址", description = "掩码后的邮箱或手机号；账号方式为登录账号，扫码平台为平台昵称。", example = "z****@example.com")
    String maskedValue,
    @Schema(title = "验证时间") Instant verifiedAt,
    @Schema(title = "密码修改时间", description = "只有账号方式返回。") Instant credentialUpdatedAt) implements Serializable {

    @Serial
    private static final long serialVersionUID = -4720186955318260417L;
}
