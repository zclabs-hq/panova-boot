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
 * 管理员重置用户密码请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-14
 */
@Getter
@Setter
@Schema(title = "管理员重置用户密码请求", description = "用于管理员为指定用户设置新密码。")
public class SysUserPasswordResetDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = -6436264964469378397L;

    /**
     * 新密码（前端 SHA-256 哈希值）
     */
    @NotBlank(message = "{system.user.validation.new-password.required}")
    @Schema(title = "新密码", description = "新密码（前端 SHA-256 哈希）。", example = "a665a45920422f9d417e4867efdc4fb8a04a1f3fff1fa07e998e86f7f7a27ae3")
    private String newPassword;
}
