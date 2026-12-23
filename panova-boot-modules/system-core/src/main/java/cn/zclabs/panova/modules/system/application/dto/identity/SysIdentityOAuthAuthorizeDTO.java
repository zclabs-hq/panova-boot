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

package cn.zclabs.panova.modules.system.application.dto.identity;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 获取绑定扫码平台账号的授权参数
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-28
 */
@Getter
@Setter
@Schema(title = "扫码绑定授权请求", description = "验证身份后获取绑定扫码平台账号的二维码参数。")
public class SysIdentityOAuthAuthorizeDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = -7085782218230323775L;

    /**
     * 验证身份后签发的令牌
     */
    @NotBlank(message = "{auth.validation.step-up-token.required}")
    @Size(max = 64, message = "{auth.validation.step-up-token.required}")
    @Schema(title = "身份验证令牌", description = "验证身份后签发的令牌，10 分钟内有效。")
    private String stepUpToken;

    /**
     * 登录端类型，未传时按 WEB 处理
     */
    @Schema(title = "登录端类型", example = "WEB")
    private String loginDevice;
}
