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

package cn.zclabs.panova.modules.system.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.infrastructure.ratelimit.RateLimit;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.application.dto.auth.*;
import cn.zclabs.panova.modules.system.application.service.SysAuthService;
import cn.zclabs.panova.modules.system.application.service.SysOAuthLoginService;
import cn.zclabs.panova.modules.system.controller.vo.auth.*;
import cn.zclabs.panova.modules.system.controller.vo.oauth.SysOAuthAuthorizeVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 系统认证控制器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "系统认证")
@RequestMapping("/sys/auth")
public class SysAuthController {

    private final SysAuthService sysAuthService;
    private final SysOAuthLoginService sysOAuthLoginService;

    /**
     * 用户登录
     *
     * @param loginDTO 登录请求
     * @return {@link R} token 信息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @PostMapping("/login")
    @RateLimit(key = "'auth:login:account:' + #loginDTO.account.strip()", secondaryKey = "'auth:login:ip:' + #clientIp",
        max = 10, secondaryMax = 60, message = "auth.login.rate-limit")
    @Operation(summary = "登录系统", description = "校验登录凭据后进入平台或唯一可用租户；加入多个租户时返回可选租户，待用户确认后完成登录")
    public R<SysAuthTokenVO> login(@Valid @RequestBody SysAuthLoginDTO loginDTO) {
        return R.ok(sysAuthService.login(loginDTO));
    }

    /**
     * 获取扫码登录的授权参数
     *
     * @param identityType 扫码平台身份类型
     * @param loginDevice  登录端类型
     * @return {@link R} 授权页地址和一次性 state
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    @GetMapping("/oauth/{identityType}/authorize")
    @RateLimit(key = "'auth:oauth-authorize:ip:' + #clientIp", max = 20, message = "auth.login.rate-limit")
    @Operation(summary = "获取扫码登录参数", description = "签发 5 分钟内有效的一次性 state，返回平台授权页地址和剩余有效秒数；平台未启用时拒绝")
    public R<SysOAuthAuthorizeVO> authorizeOAuthLogin(@PathVariable IdentityType identityType,
                                                      @RequestParam(required = false) String loginDevice) {
        return R.ok(sysOAuthLoginService.authorizeLogin(identityType, loginDevice));
    }

    /**
     * 扫码登录
     *
     * @param identityType 扫码平台身份类型
     * @param loginDTO     授权码、state 和登录端信息
     * @return {@link R} 正式令牌、预登录令牌或待绑定令牌
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    @PostMapping("/oauth/{identityType}/login")
    @RateLimit(key = "'auth:oauth-login:ip:' + #clientIp", max = 20, message = "auth.login.rate-limit")
    @Operation(summary = "扫码登录", description = "核对 state 后用授权码换取平台账号；已绑定时与密码登录一样进入工作区，未绑定时返回待绑定令牌，由用户登录已有账号完成绑定")
    public R<SysAuthTokenVO> oauthLogin(@PathVariable IdentityType identityType,
                                        @Valid @RequestBody SysAuthOAuthLoginDTO loginDTO) {
        return R.ok(sysAuthService.oauthLogin(identityType, loginDTO));
    }

    /**
     * 发送登录验证码
     *
     * @param sendDTO 登录方式、邮箱或手机号和安全校验数据
     * @return {@link R} 掩码地址、重发等待秒数和有效期
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    @PostMapping("/login/code/send")
    @RateLimit(key = "'auth:login-code:ip:' + #clientIp",
        secondaryKey = "'auth:login-code:target:' + #sendDTO.target.strip().toLowerCase()",
        max = 30, secondaryMax = 3, message = "auth.login.rate-limit")
    @Operation(summary = "发送登录验证码", description = "向已验证的邮箱或手机号发送登录验证码；地址未绑定时同样返回成功但不发送，开启登录人机验证时需要提交新的安全校验数据")
    public R<SysVerifyCodeSendVO> sendLoginCode(@Valid @RequestBody SysAuthLoginCodeSendDTO sendDTO) {
        return R.ok(sysAuthService.sendLoginCode(sendDTO));
    }

    /**
     * 生成登录前安全校验参数
     *
     * @return {@link R} 安全校验参数；未开启登录人机验证时不返回数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    @GetMapping("/captcha/pow")
    @RateLimit(key = "'auth:captcha-pow:ip:' + #clientIp", max = 30)
    @Operation(summary = "获取登录前安全校验参数", description = "浏览器按参数自动计算，登录时提交结果；每份参数只能用于一次登录，未开启登录人机验证时不返回数据")
    public R<SysPowChallengeVO> getPowChallenge() {
        return R.ok(sysAuthService.getPowChallenge());
    }

    /**
     * 获取登录行为验证码
     *
     * @param mobile 是否为移动端；按设置中该终端启用的类型出题
     * @return {@link R} 验证码图片和 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    @GetMapping("/captcha/behavior")
    @RateLimit(key = "'auth:captcha-behavior:ip:' + #clientIp", max = 20)
    @Operation(summary = "获取登录行为验证码", description = "登录失败次数达到阈值后需要先完成行为验证码；类型从该终端启用的类型中随机选取，验证码 2 分钟内有效，只能提交一次")
    public R<SysBehaviorCaptchaVO> getBehaviorCaptcha(
        @Parameter(description = "是否为移动端，移动端和 PC 端分别按设置中启用的类型出题")
        @RequestParam(defaultValue = "false") boolean mobile) {
        return R.ok(sysAuthService.getBehaviorCaptcha(mobile));
    }

    /**
     * 提交行为验证码的拖动轨迹或点击记录，通过后签发验证码通行令牌
     *
     * @param verifyDTO 验证码 ID、要登录的账号和操作轨迹
     * @return {@link R} 一次性通行令牌
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    @PostMapping("/captcha/behavior/verify")
    @RateLimit(key = "'auth:captcha-behavior-verify:ip:' + #clientIp",
        secondaryKey = "'auth:captcha-behavior-verify:account:' + #verifyDTO.account.strip()", max = 20, secondaryMax = 10)
    @Operation(summary = "提交行为验证码", description = "校验拖动轨迹或点击顺序，通过后返回只对该账号有效的一次性通行令牌，登录时随账号密码一起提交")
    public R<SysCaptchaPassVO> verifyBehaviorCaptcha(@Valid @RequestBody SysAuthBehaviorCaptchaVerifyDTO verifyDTO) {
        return R.ok(sysAuthService.verifyBehaviorCaptcha(verifyDTO));
    }

    /**
     * 使用刷新令牌换取新的访问令牌
     *
     * @param refreshDTO 刷新请求（携带 刷新令牌）
     * @return {@link R} 刷新后的 token 信息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @PostMapping("/refresh-token")
    @RateLimit(key = "'auth:refresh-token:ip:' + #clientIp", max = 120)
    @Operation(summary = "刷新登录凭证", description = "在保持当前登录身份不变的前提下更新登录凭证，原刷新凭证随即失效")
    public R<SysAuthTokenVO> refreshToken(@Valid @RequestBody SysAuthRefreshDTO refreshDTO) {
        return R.ok(sysAuthService.refreshToken(refreshDTO));
    }

    /**
     * 选择租户（多租户成员首次登录二次确认）
     *
     * @param selectDTO 选择租户请求（preAuthToken + tenantId）
     * @return {@link R} 正式 token 信息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @PostMapping("/select-tenant")
    @RateLimit(key = "'auth:select-tenant:ip:' + #clientIp", max = 30)
    @Operation(summary = "选择登录租户", description = "多租户用户确认要进入的租户后完成登录，并建立对应租户的工作会话")
    public R<SysAuthTokenVO> completeTenantLogin(@Valid @RequestBody SysAuthSelectTenantDTO selectDTO) {
        return R.ok(sysAuthService.completeTenantLogin(selectDTO));
    }

    /**
     * 在当前登录会话中切换到另一个租户
     *
     * @param switchDTO 切换租户请求（目标 tenantId）
     * @return {@link R} 复用访问令牌，并重新签发刷新令牌
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @PostMapping("/switch-tenant")
    @SaCheckLogin
    @Operation(summary = "切换当前租户", description = "将当前租户会话切换到另一个已加入且可用的租户，并刷新该租户下的用户权限")
    public R<SysAuthTokenVO> switchTenant(@Valid @RequestBody SysAuthSwitchTenantDTO switchDTO) {
        return R.ok(sysAuthService.switchTenant(switchDTO));
    }

    /**
     * 查询当前用户可进入的租户列表
     *
     * @return {@link R} 租户选择项列表，含当前所在租户标记
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @GetMapping("/tenant-options")
    @SaCheckLogin
    @Operation(summary = "查询可切换租户", description = "返回当前用户已加入且可用的租户，并标识当前所在租户")
    public R<List<SysAuthTokenVO.TenantOption>> listTenantOptions() {
        return R.ok(sysAuthService.listTenantOptions());
    }

    /**
     * 退出登录
     *
     * @param logoutDTO 退出登录请求（可选 refreshToken）
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @PostMapping("/logout")
    @SaCheckLogin
    @Operation(summary = "退出当前登录", description = "结束当前登录会话，并同步清理关联的登录凭证与会话缓存")
    public R<Void> logout(@RequestBody(required = false) SysAuthLogoutDTO logoutDTO) {
        sysAuthService.logout(logoutDTO);
        return R.ok();
    }
}
