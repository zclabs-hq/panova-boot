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
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 用户登录请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
@Getter
@Setter
@Schema(title = "用户登录请求", description = "用于提交登录凭据和登录端信息。")
public class SysAuthLoginDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = -8298783799051673090L;

    /**
     * 登录账号；邮箱、手机号验证码登录时填写邮箱或手机号
     */
    @NotBlank(message = "{auth.login.account.required}")
    @Size(max = 128, message = "{auth.login.account.required}")
    @Schema(title = "登录账号", description = "账号密码登录时为账号，验证码登录时为邮箱或手机号；手机号未带国家码时按 +86 处理。", example = "test")
    private String account;

    /**
     * 登录密码摘要，账号密码登录时必填
     */
    @Schema(title = "登录密码", description = "账号密码登录时提交的密码摘要，验证码登录时不填。", example = "e10adc3949ba59abbe56e057f20f883e")
    private String password;

    /**
     * 邮箱或短信验证码，验证码登录时必填
     */
    @Pattern(regexp = "^\\d{6}$", message = "{auth.validation.verify-code.invalid}")
    @Schema(title = "验证码", description = "邮箱或手机号收到的 6 位登录验证码，账号密码登录时不填。", example = "382917")
    private String code;

    /**
     * 登录身份类型，为空按 {@code ACCOUNT} 处理；取值不在枚举内时请求直接被拒绝
     */
    @Schema(title = "登录身份类型", description = "ACCOUNT 为账号密码登录，EMAIL、PHONE 为验证码登录，默认 ACCOUNT。", example = "ACCOUNT")
    private IdentityType identityType;

    /**
     * 登录端类型，与 Sa-Token 的 {@code loginDevice} 对齐
     * 支持 {@code WEB}、{@code MOBILE_APP}、{@code MINI_PROGRAM} 和 {@code PDA_APP}；为空或无法识别时使用 {@code WEB}
     */
    @Schema(title = "登录端类型", description = "登录端类型：WEB / MOBILE_APP / MINI_PROGRAM / PDA_APP，默认 WEB。", example = "WEB")
    private String loginDevice;

    /**
     * 登录安全校验数据：浏览器按 {@code GET /sys/auth/captcha/pow} 返回的参数完成计算后提交的 Base64 字符串，
     * 每次登录都要使用新的校验参数；未开启登录人机验证时可不传
     */
    @Size(max = PowChallengeManager.MAX_PAYLOAD_LENGTH, message = "{auth.validation.pow-payload.invalid}")
    @Schema(title = "登录安全校验数据", description = "浏览器按服务端参数完成计算后得到的 Base64 字符串，每份数据只能提交一次")
    private String powPayload;

    /**
     * 验证码通行令牌：账号或 IP 的登录失败次数达到阈值后必填，由 {@code POST /sys/auth/captcha/behavior/verify} 签发；
     * 只能使用一次，且只对验证时填写的账号有效
     */
    @Size(max = 64, message = "{auth.validation.captcha-token.invalid}")
    @Schema(title = "验证码通行令牌", description = "通过行为验证码后获得的一次性令牌，只对验证时填写的账号有效。")
    private String captchaToken;

    /**
     * 待绑定令牌：扫码的平台账号还没有绑定时由扫码登录返回；携带时登录成功后把该平台账号绑定到本账号
     */
    @Size(max = 64, message = "{auth.validation.bind-token.max-length}")
    @Schema(title = "待绑定令牌", description = "扫码登录返回的 bindToken；携带时登录成功后绑定扫码的平台账号，令牌失效时登录被拒绝。")
    private String bindToken;

    /**
     * 是否记住登录：只对浏览器端生效，平台关闭“记住我”时按未勾选处理；多租户成员选择租户时还要再次提交
     */
    @Schema(title = "记住我", description = "浏览器端是否记住登录，勾选后关闭浏览器再打开仍保持登录，默认不记住。", example = "false")
    private boolean rememberMe;
}
