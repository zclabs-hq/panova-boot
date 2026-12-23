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

package cn.zclabs.panova.modules.system.application.dto.user;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 按登录账号向已有用户提交加入当前租户的邀请
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@Schema(title = "租户邀请请求", description = "按登录账号发出邀请，对方接受后加入当前租户。")
public class SysUserJoinDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 4127703365261946213L;

    /**
     * 受邀人的登录账号
     */
    @NotBlank(message = "{system.user.validation.account.required}")
    @Schema(title = "登录账号", description = "受邀人的登录账号。", example = "ZhangSan")
    private String account;
}
