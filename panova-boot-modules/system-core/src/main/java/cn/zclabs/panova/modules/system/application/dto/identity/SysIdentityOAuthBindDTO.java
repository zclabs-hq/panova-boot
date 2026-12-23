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
 * 提交扫码结果，完成扫码平台账号的绑定或换绑
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-28
 */
@Getter
@Setter
@Schema(title = "扫码绑定请求", description = "提交平台回调带回的授权码和 state，完成绑定。")
public class SysIdentityOAuthBindDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = -4077296671856569036L;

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
    @Schema(title = "state", description = "获取授权参数时签发的 state，只对发起绑定的用户和登录会话有效。")
    private String state;
}
