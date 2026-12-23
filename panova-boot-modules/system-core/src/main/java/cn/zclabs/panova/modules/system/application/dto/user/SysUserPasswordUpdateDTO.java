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
 * 用户密码修改请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-14
 */
@Getter
@Setter
@Schema(title = "用户密码修改请求", description = "用于用户校验旧密码后设置新密码。")
public class SysUserPasswordUpdateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 8646674805172108293L;

    /**
     * 旧密码（前端 SHA-256 哈希值）
     */
    @NotBlank(message = "{system.user.validation.old-password.required}")
    @Schema(title = "旧密码", description = "旧密码（前端 SHA-256 哈希）。", example = "e10adc3949ba59abbe56e057f20f883e")
    private String oldPassword;

    /**
     * 新密码（前端 SHA-256 哈希值）
     */
    @NotBlank(message = "{system.user.validation.new-password.required}")
    @Schema(title = "新密码", description = "新密码（前端 SHA-256 哈希）。", example = "21218cca77804d2ba1922c33e0151105")
    private String newPassword;

    /**
     * 确认新密码（前端 SHA-256 哈希值）
     */
    @NotBlank(message = "{system.user.validation.confirm-password.required}")
    @Schema(title = "确认新密码", description = "确认新密码（前端 SHA-256 哈希）。", example = "21218cca77804d2ba1922c33e0151105")
    private String confirmPassword;
}
