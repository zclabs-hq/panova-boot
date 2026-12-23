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
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 刷新令牌请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-21
 */
@Getter
@Setter
@Schema(title = "刷新令牌请求", description = "用于使用刷新令牌换取新的访问令牌。")
public class SysAuthRefreshDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = -6500356424239222201L;

    /**
     * 刷新令牌
     */
    @NotBlank(message = "{auth.validation.refresh-token.required}")
    @Schema(title = "刷新令牌", description = "用于换取新访问令牌的刷新令牌。", example = "abc123def456")
    private String refreshToken;
}
