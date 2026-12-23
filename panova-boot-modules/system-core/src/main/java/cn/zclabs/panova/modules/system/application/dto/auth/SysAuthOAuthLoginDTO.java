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
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 扫码登录请求：平台回调前端后，前端核对 state 再提交授权码
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-28
 */
@Getter
@Setter
@Schema(title = "扫码登录请求", description = "提交平台回调带回的授权码和 state。")
public class SysAuthOAuthLoginDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = -8162256395870408864L;

    /**
     * 平台回调带回的授权码
     */
    @NotBlank(message = "{auth.validation.oauth-code.required}")
    @Size(max = 512, message = "{auth.validation.oauth-code.max-length}")
    @Schema(title = "授权码", description = "平台回调地址中的 code，只能使用一次。")
    private String code;

    /**
     * 平台回调带回的 state
     */
    @NotBlank(message = "{auth.validation.oauth-code.required}")
    @Size(max = 64, message = "{auth.validation.oauth-code.max-length}")
    @Schema(title = "state", description = "获取授权参数时签发的 state，须与回调地址中的一致。")
    private String state;

    /**
     * 登录端类型；微信未传时使用 WEB，只接受网站、App 和小程序，其他平台沿用原有默认规则
     */
    @Schema(title = "登录端类型", description = "微信支持 WEB / MOBILE_APP / MINI_PROGRAM，未传时默认 WEB；其他平台沿用原有端类型。", example = "WEB")
    private String loginDevice;

    /**
     * 是否记住登录；规则与 {@code /sys/auth/login} 一致
     */
    @Schema(title = "记住我", description = "浏览器端是否记住登录，平台关闭“记住我”时按未勾选处理，默认不记住。", example = "false")
    private boolean rememberMe;
}
