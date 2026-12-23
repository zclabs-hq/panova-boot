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

import cn.zclabs.panova.infrastructure.security.captcha.PowChallengeManager;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 发送登录验证码请求
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
@Getter
@Setter
@Schema(title = "发送登录验证码请求", description = "向已验证的邮箱或手机号发送登录验证码。")
public class SysAuthLoginCodeSendDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = -1725880463091642037L;

    /**
     * 邮箱或手机号
     */
    @NotNull(message = "{system.identity.validation.target.required}")
    @Schema(title = "登录方式", description = "EMAIL 或 PHONE。", example = "EMAIL")
    private IdentityType identityType;

    /**
     * 接收验证码的地址
     */
    @NotBlank(message = "{system.identity.validation.target.required}")
    @Size(max = 128, message = "{system.identity.validation.target.required}")
    @Schema(title = "邮箱或手机号", description = "已验证的邮箱或手机号，手机号未带国家码时按 +86 处理。", example = "zhangsan@example.com")
    private String target;

    /**
     * 登录安全校验数据，开启登录人机验证时必填，每份只能使用一次
     */
    @Size(max = PowChallengeManager.MAX_PAYLOAD_LENGTH, message = "{auth.validation.pow-payload.invalid}")
    @Schema(title = "登录安全校验数据", description = "浏览器按 GET /sys/auth/captcha/pow 返回的参数完成计算后得到的 Base64 字符串，每份只能提交一次。")
    private String powPayload;
}
