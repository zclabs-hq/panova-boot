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

package cn.zclabs.panova.modules.system.application.service;

import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.infrastructure.log.login.LoginLogRecorder;
import cn.zclabs.panova.infrastructure.security.captcha.*;
import cn.zclabs.panova.infrastructure.security.impersonation.ImpersonationAuditHook;
import cn.zclabs.panova.infrastructure.security.login.LoginLockManager;
import cn.zclabs.panova.infrastructure.security.session.RequestPermissionCache;
import cn.zclabs.panova.infrastructure.security.session.SessionContextCache;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.infrastructure.security.session.UserContextProvider;
import cn.zclabs.panova.infrastructure.security.token.CaptchaPassTokenManager;
import cn.zclabs.panova.infrastructure.security.token.OAuthBindTokenManager;
import cn.zclabs.panova.infrastructure.security.token.PreAuthTokenManager;
import cn.zclabs.panova.infrastructure.security.token.RefreshTokenManager;
import cn.zclabs.panova.infrastructure.security.verifycode.VerifyCodeManager;
import cn.zclabs.panova.infrastructure.security.verifycode.VerifyCodePurpose;
import cn.zclabs.panova.infrastructure.web.IpUtils;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.api.enums.LoginDevice;
import cn.zclabs.panova.modules.system.api.enums.LoginSessionRevokeReason;
import cn.zclabs.panova.modules.system.api.enums.RoleCode;
import cn.zclabs.panova.modules.system.application.assembler.SysAuthCaptchaAssembler;
import cn.zclabs.panova.modules.system.application.assembler.SysIdentityAssembler;
import cn.zclabs.panova.modules.system.application.dto.auth.*;
import cn.zclabs.panova.modules.system.controller.vo.auth.*;
import cn.zclabs.panova.modules.system.controller.vo.role.SysRoleVO;
import cn.zclabs.panova.modules.system.domain.entity.SysIdentity;
import cn.zclabs.panova.modules.system.domain.entity.SysLoginSession;
import cn.zclabs.panova.modules.system.domain.entity.SysTenantUser;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.enums.LoginCaptchaType;
import cn.zclabs.panova.modules.system.domain.event.TenantSwitchedEvent;
import cn.zclabs.panova.modules.system.domain.model.LoginSessionRotationResult;
import cn.zclabs.panova.modules.system.domain.model.SysUserDeptSnapshot;
import cn.zclabs.panova.modules.system.domain.model.SysUserOrgSnapshot;
import cn.zclabs.panova.modules.system.domain.model.SysUserPositionSnapshot;
import cn.zclabs.panova.modules.system.domain.repository.*;
import cn.zclabs.panova.modules.system.domain.setting.*;
import cn.zclabs.panova.plugins.oauth.login.api.dto.OAuthUserProfileDTO;
import com.google.common.base.Suppliers;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

/**
 * 负责登录、令牌刷新、租户切换，以及用户和会话上下文重建
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysAuthService implements UserContextProvider {

    /**
     * 可进入的租户达到此数量时需要先选择租户
     *
     * @since 1.0.0 - 2026-03-01
     */
    private static final int TENANT_SELECTION_MIN_OPTIONS = 2;

    /**
     * 距离下一次锁定的剩余次数不超过此值时，密码错误提示里带上剩余次数和将要锁定的时长
     *
     * @since 1.0.0 - 2026-03-01
     */
    private static final int LOCK_WARNING_REMAINING_FAILURES = 2;

    private final SysIdentityRepository sysIdentityRepository;
    private final SysRoleRepository sysRoleRepository;
    private final SysTenantRepository sysTenantRepository;
    private final SysTenantUserRepository sysTenantUserRepository;
    private final SysUserPositionRepository sysUserPositionRepository;
    private final SysUserRepository sysUserRepository;

    private final SysIdentityService sysIdentityService;
    private final SysImpersonationSessionService sysImpersonationSessionService;
    private final SysLoginSessionService sysLoginSessionService;
    private final SysMenuService sysMenuService;
    private final SysOAuthLoginService sysOAuthLoginService;
    private final SysSettingValueService sysSettingValueService;
    private final SysTenantService sysTenantService;
    private final SysUserDeptService sysUserDeptService;
    private final SysUserOrgService sysUserOrgService;
    private final SysUserPreferenceService sysUserPreferenceService;
    private final SysVerifyCodeService sysVerifyCodeService;

    private final ApplicationEventPublisher eventPublisher;
    private final PasswordEncoder passwordEncoder;

    private final BehaviorCaptchaManager behaviorCaptchaManager;
    private final CaptchaPassTokenManager captchaPassTokenManager;
    private final LoginLockManager loginLockManager;
    private final OAuthBindTokenManager oauthBindTokenManager;
    private final PowChallengeManager powChallengeManager;
    private final PreAuthTokenManager preAuthTokenManager;
    private final RefreshTokenManager refreshTokenManager;

    private final SessionContextCache sessionContextCache;
    private final UserContextCache userContextCache;

    private final LoginLogRecorder loginLogRecorder;

    private final SysAuthCaptchaAssembler sysAuthCaptchaAssembler;
    private final SysIdentityAssembler sysIdentityAssembler;

    /**
     * 账号不存在时用来比对的假凭据，首次使用时由同一个编码器生成，用于减少账号不存在时跳过密码比对造成的耗时差异
     *
     * @since 1.0.0 - 2026-03-01
     */
    private final Supplier<String> dummyCredential = Suppliers.memoize(this::encodeDummyCredential);

    /**
     * 生成平台登录策略指定的人机验证参数，供浏览器在输入凭据时提前计算
     *
     * @return {@link SysPowChallengeVO} 安全校验参数；未开启登录人机验证时返回 null，登录时不需要提交 {@code powPayload}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    public SysPowChallengeVO getPowChallenge() {
        LoginCaptchaSetting captchaSetting = sysSettingValueService.getPlatformLoginCaptchaSetting();
        if (!captchaSetting.enabled()) {
            return null;
        }
        PowChallenge challenge = powChallengeManager.createChallenge(captchaSetting.powMaxNumber(), captchaSetting.powTtl());
        return sysAuthCaptchaAssembler.toVO(challenge);
    }

    /**
     * 按平台策略为指定终端随机生成行为验证码，数据保留 2 分钟且仅可使用一次
     * 仅在登录返回 CAPTCHA_REQUIRED 后调用，未开启人机验证时拒绝生成
     *
     * @param mobile 是否为移动端
     * @return {@link SysBehaviorCaptchaVO} 验证码图片和 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    public SysBehaviorCaptchaVO getBehaviorCaptcha(boolean mobile) {
        assertClientIpAllowed(IpUtils.getClientIp());
        LoginCaptchaSetting captchaSetting = sysSettingValueService.getPlatformLoginCaptchaSetting();
        if (!captchaSetting.enabled()) {
            throw BizException.i18n("auth.captcha.disabled");
        }
        List<LoginCaptchaType> captchaTypes = captchaSetting.captchaTypesFor(mobile);
        LoginCaptchaType captchaType = captchaTypes.get(ThreadLocalRandom.current().nextInt(captchaTypes.size()));
        BehaviorCaptcha captcha = behaviorCaptchaManager.generate(captchaType.name());
        return sysAuthCaptchaAssembler.toVO(captcha);
    }

    /**
     * 校验行为验证码的拖动轨迹或点击记录，通过后签发绑定账号的一次性通行令牌
     *
     * @param verifyDTO 验证码 ID、要登录的账号和操作轨迹
     * @return {@link SysCaptchaPassVO} 通行令牌，登录时放在 {@code captchaToken} 中提交
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    public SysCaptchaPassVO verifyBehaviorCaptcha(SysAuthBehaviorCaptchaVerifyDTO verifyDTO) {
        // 1. 名单内的 IP 直接拒绝，其余校验轨迹；无论结果如何验证码都已作废，未通过时前端要重新获取
        assertClientIpAllowed(IpUtils.getClientIp());
        BehaviorCaptchaTrack track = sysAuthCaptchaAssembler.toTrack(verifyDTO.getTrack());
        BehaviorCaptchaVerifyResult result = behaviorCaptchaManager.verify(verifyDTO.getId(), track);
        if (result == BehaviorCaptchaVerifyResult.EXPIRED) {
            throw BizException.i18n("auth.captcha.behavior.expired");
        }
        if (result != BehaviorCaptchaVerifyResult.PASSED) {
            throw BizException.i18n("auth.captcha.behavior.failed");
        }

        // 2. 令牌绑定本次填写的账号，换账号登录时无效
        Duration passTokenTtl = sysSettingValueService.getPlatformLoginCaptchaSetting().passTokenTtl();
        return SysCaptchaPassVO.builder()
            .captchaToken(captchaPassTokenManager.issue(StringUtils.strip(verifyDTO.getAccount()), passTokenTtl))
            .build();
    }

    /**
     * 校验登录凭据并按平台角色、可用租户数量选择工作区
     * 黑名单和锁定请求不校验凭据，身份不可用或凭据错误时计数
     *
     * @param loginDTO 登录请求
     * @return {@link SysAuthTokenVO} 正式令牌；多租户成员返回预登录令牌与租户候选
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public SysAuthTokenVO login(SysAuthLoginDTO loginDTO) {
        // 账号密码登录要求密码，验证码登录要求验证码且该方式已开启；格式问题不计入失败次数
        IdentityType identityType = Objects.requireNonNullElse(loginDTO.getIdentityType(), IdentityType.ACCOUNT);
        assertCredentialPresent(loginDTO, identityType);
        String loginId = identityType == IdentityType.ACCOUNT
            ? StringUtils.strip(loginDTO.getAccount()) : SysIdentityService.normalizeContact(identityType, loginDTO.getAccount());
        String failureSubject = SysIdentityService.buildLoginFailureSubject(identityType, loginId);
        String clientIp = IpUtils.getClientIp();
        try {
            // 1. 名单内的 IP 和锁定期间直接拒绝，避免响应泄露密码是否正确
            // 待绑定令牌失效时不再校验凭据，避免完成登录后绑定失败
            assertClientIpAllowed(clientIp);
            long lockRemainingSeconds = loginLockManager.getLockRemainingSeconds(failureSubject);
            if (lockRemainingSeconds > 0) {
                throw lockedException(lockRemainingSeconds);
            }
            if (StringUtils.isNotBlank(loginDTO.getBindToken()) && !oauthBindTokenManager.exists(loginDTO.getBindToken())) {
                throw BizException.i18n("auth.oauth.bind-token.expired");
            }

            // 2. 开启登录人机验证时检查自动计算结果及验证码通行令牌；这一步还没校验密码，不通过时不计入失败次数
            assertHumanVerified(loginDTO, failureSubject, clientIp);

            // 3. 校验凭据并完成登录，凭据错误时由主流程累计失败次数
            return doLogin(loginDTO, identityType, loginId, failureSubject, clientIp);
        } catch (BizException ex) {
            loginLogRecorder.loginRejected(null, loginId, String.valueOf(ex.getCode()), loginDTO.getLoginDevice());
            throw ex;
        }
    }

    /**
     * 发送已开启的邮箱或短信登录验证码，黑名单和锁定请求拒绝发送
     * 未绑定地址仍计数但不发消息，避免泄露注册状态；开启人机验证时须提交新的计算结果
     *
     * @param sendDTO 登录方式、地址和安全校验数据
     * @return {@link SysVerifyCodeSendVO} 掩码地址、重发等待秒数和有效期
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    public SysVerifyCodeSendVO sendLoginCode(SysAuthLoginCodeSendDTO sendDTO) {
        // 1. 名单内的 IP 直接拒绝，只处理已开启的验证码登录方式，地址统一为存储格式
        assertClientIpAllowed(IpUtils.getClientIp());
        IdentityType identityType = sendDTO.getIdentityType();
        assertCodeLoginEnabled(identityType);
        String target = SysIdentityService.normalizeContact(identityType, sendDTO.getTarget());

        // 2. 锁定期间不再发送，验证码到了也无法登录
        String failureSubject = SysIdentityService.buildLoginFailureSubject(identityType, target);
        long lockRemainingSeconds = loginLockManager.getLockRemainingSeconds(failureSubject);
        if (lockRemainingSeconds > 0) {
            throw lockedException(lockRemainingSeconds);
        }

        // 3. 开启登录人机验证时检查自动计算的结果，阻止脚本批量发送
        if (sysSettingValueService.getPlatformLoginCaptchaSetting().enabled()
            && !powChallengeManager.verify(sendDTO.getPowPayload())) {
            throw BizException.i18n("auth.captcha.pow.invalid");
        }

        // 4. 只给已验证、已启用且满足目标工作区 IP 白名单的身份发消息，其余情况仍签发计数但不发消息，避免枚举已注册账号
        SysIdentity identity = sysIdentityRepository.findVerifiedByTypeAndIdentifier(identityType, target);
        boolean shouldSend = identity != null
            && identity.isEnabled()
            && isUserLoginCodeIpAllowed(identity.getUserId(), IpUtils.getClientIp());
        return sysVerifyCodeService.sendLoginCode(identityType, target, shouldSend);
    }

    /**
     * 客户端 IP 在 IP 黑名单内时拒绝登录相关请求
     *
     * @param clientIp 客户端 IP
     * @throws BizException IP 在黑名单内时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    private void assertClientIpAllowed(String clientIp) {
        IpBlockSetting blockSetting = Objects.requireNonNullElseGet(
            sysSettingValueService.getPlatformIpBlockSetting(), IpBlockSetting::defaultSetting);
        IpBlockSetting.Rule rule = blockSetting.findRule(clientIp);
        if (rule != null) {
            log.warn("IP 在黑名单内，已拒绝登录请求: ip={}, rule={}", clientIp, rule.address());
            throw BizException.i18n(ResultCode.FORBIDDEN, "auth.login.ip-blocked");
        }
    }

    /**
     * 校验客户端 IP 是否满足目标工作区的 IP 白名单策略；平台与租户策略相互隔离
     *
     * @param tenantId 目标工作区租户 ID，平台后台为 {@code null}
     * @param clientIp 客户端 IP
     * @throws BizException 目标工作区开启白名单且客户端 IP 未命中规则时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private void assertWorkspaceIpAllowed(Long tenantId, String clientIp) {
        IpAllowSetting allowSetting = Objects.requireNonNullElseGet(
            sysSettingValueService.getWorkspaceIpAllowSetting(tenantId), IpAllowSetting::defaultSetting);
        if (!allowSetting.isAllowed(clientIp)) {
            log.warn("IP 不在工作区白名单内，已拒绝认证请求: tenantId={}, ip={}", tenantId, clientIp);
            throw BizException.i18n(ResultCode.FORBIDDEN, "auth.login.ip-not-allowed");
        }
    }

    /**
     * 发送登录验证码前判断客户端 IP 是否满足账号归属工作区的 IP 白名单：平台账号校验平台白名单，租户账号至少有一个可用租户放行当前 IP
     *
     * @param userId   用户 ID
     * @param clientIp 客户端 IP
     * @return {@code boolean} 命中白名单或未开启白名单返回 true，否则返回 false 并在调用方跳过发送
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private boolean isUserLoginCodeIpAllowed(Long userId, String clientIp) {
        if (sysRoleRepository.existsEnabledPlatformRoleByUserId(userId)) {
            IpAllowSetting allowSetting = Objects.requireNonNullElseGet(
                sysSettingValueService.getWorkspaceIpAllowSetting(null), IpAllowSetting::defaultSetting);
            if (!allowSetting.isAllowed(clientIp)) {
                log.warn("IP 不在平台白名单内，跳过发送登录验证码: userId={}, ip={}", userId, clientIp);
                return false;
            }
            return true;
        }
        List<SysTenantUser> usableMemberships = usableMemberships(userId).members();
        if (usableMemberships.isEmpty()) {
            return true;
        }
        boolean anyAllowed = usableMemberships.stream()
            .anyMatch(membership -> Objects.requireNonNullElseGet(
                sysSettingValueService.getWorkspaceIpAllowSetting(membership.getTenantId()),
                IpAllowSetting::defaultSetting).isAllowed(clientIp));
        if (!anyAllowed) {
            log.warn("IP 不在账号所属任一租户白名单内，跳过发送登录验证码: userId={}, ip={}", userId, clientIp);
            return false;
        }
        return true;
    }

    /**
     * 检查验证码登录方式已在登录身份策略中开启
     *
     * @param identityType 登录身份类型
     * @throws BizException 不是邮箱或手机号，或该方式未开启时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    private void assertCodeLoginEnabled(IdentityType identityType) {
        LoginIdentitySetting identitySetting = sysSettingValueService.getPlatformLoginIdentitySetting();
        if (!identityType.isContact() || !identitySetting.enabledIdentityTypes().contains(identityType)) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "auth.login.identity-type.disabled");
        }
    }

    /**
     * 检查登录请求带了对应方式的凭据；验证码登录还要确认该方式已开启
     *
     * @param loginDTO     登录请求
     * @param identityType 登录身份类型
     * @throws BizException 缺少密码或验证码、验证码登录未开启时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    private void assertCredentialPresent(SysAuthLoginDTO loginDTO, IdentityType identityType) {
        if (identityType == IdentityType.ACCOUNT) {
            if (StringUtils.isBlank(loginDTO.getPassword())) {
                throw BizException.i18n(ResultCode.PARAM_INVALID, "auth.login.password.required");
            }
            return;
        }
        assertCodeLoginEnabled(identityType);
        if (StringUtils.isBlank(loginDTO.getCode())) {
            throw BizException.i18n(ResultCode.PARAM_INVALID, "auth.login.code.required");
        }
    }

    /**
     * 按平台策略校验登录前的人机验证，关闭时直接通过
     * 达到失败阈值才读取并删除验证码通行令牌，再核对绑定账号
     *
     * @param loginDTO       登录请求
     * @param failureSubject 失败计数使用的登录身份
     * @param clientIp       客户端 IP
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    private void assertHumanVerified(SysAuthLoginDTO loginDTO, String failureSubject, String clientIp) {
        LoginCaptchaSetting captchaSetting = sysSettingValueService.getPlatformLoginCaptchaSetting();
        if (!captchaSetting.enabled()) {
            return;
        }

        // 1. 检查浏览器自动计算的结果；校验参数由登录页事先获取并在浏览器后台计算，每份校验参数只能使用一次
        if (!powChallengeManager.verify(loginDTO.getPowPayload())) {
            throw BizException.i18n("auth.captcha.pow.invalid");
        }

        // 2. 账号和 IP 的失败次数都未达到阈值时，本次不要求行为验证码
        //    并发请求可能同时读到未达阈值，一起跳过验证码，次数受登录接口限流约束，按已知风险处理
        if (loginLockManager.getFailureCount(failureSubject) < captchaSetting.accountCaptchaThreshold()
            && loginLockManager.getIpFailureCount(clientIp) < captchaSetting.ipCaptchaThreshold()) {
            return;
        }

        // 3. 读取并删除行为验证码通行令牌，再核对绑定账号；令牌缺失、已用过、已过期或属于其他账号，都返回 CAPTCHA_REQUIRED，由前端弹出验证码
        if (!captchaPassTokenManager.consume(loginDTO.getCaptchaToken(), StringUtils.strip(loginDTO.getAccount()))) {
            throw BizException.of(ResultCode.CAPTCHA_REQUIRED);
        }
    }

    /**
     * 登录主流程，失败由外层统一记拒绝日志
     *
     * @param loginDTO       登录请求
     * @param identityType   登录身份类型，未传时为 ACCOUNT
     * @param loginId        登录标识，账号去除首尾空白，邮箱和手机号为存储格式
     * @param failureSubject 失败计数使用的登录身份
     * @param clientIp       客户端 IP，凭据错误时累计该 IP 的失败次数
     * @return {@link SysAuthTokenVO} 正式令牌或预登录令牌
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private SysAuthTokenVO doLogin(SysAuthLoginDTO loginDTO, IdentityType identityType,
                                   String loginId, String failureSubject, String clientIp) {
        // 1. 按登录方式校验凭据，仅接受已验证且处于启用状态的身份
        VerifyCodeManager.CheckResult codeResult = null;
        SysIdentity identity;
        if (identityType == IdentityType.ACCOUNT) {
            // 账号不存在时仍用假凭据执行密码哈希比对，抹平耗时差异以防账号探测
            SysIdentity found = sysIdentityRepository.findVerifiedByTypeAndIdentifier(IdentityType.ACCOUNT, loginId);
            boolean matched = passwordEncoder.matches(StringUtils.strip(loginDTO.getPassword()),
                found == null ? dummyCredential.get() : found.getCredential());
            identity = matched && found != null && found.isEnabled() ? found : null;
        } else {
            // 手机或邮箱验证码登录，先核销一次性验证码，通过后再校验身份已验证且启用
            codeResult = sysVerifyCodeService.verify(VerifyCodePurpose.LOGIN, identityType, loginId, null,
                StringUtils.strip(loginDTO.getCode()));
            SysIdentity found = codeResult == VerifyCodeManager.CheckResult.PASSED
                ? sysIdentityRepository.findVerifiedByTypeAndIdentifier(identityType, loginId) : null;
            identity = found != null && found.isEnabled() ? found : null;
        }

        // 2. 凭据未通过时累计 IP 与账号失败次数，并按锁定、预警和防枚举策略返回错误
        if (identity == null) {
            // IP 失败次数仅用于触发行为验证码，按验证码策略窗口独立计数，不锁定 IP
            loginLockManager.recordIpFailure(clientIp, sysSettingValueService.getPlatformLoginCaptchaSetting().ipFailureWindow());

            // 账号连续失败达到上限整数倍时触发锁定且时长逐次翻倍，不存在的账号同样计数以防暴露存在性
            LoginLockSetting lockSetting = sysSettingValueService.getPlatformLoginLockSetting();
            LoginLockManager.FailureStatus status = loginLockManager.recordFailure(failureSubject,
                lockSetting.failureWindow(), lockSetting.maxFailures(), lockSetting.lockDuration(), lockSetting.maxLockDuration());

            // 已触发锁定时直接提示剩余等待时长，临近锁定时提示剩余次数与下次锁定时长
            if (status.locked()) {
                throw lockedException(status.lockSeconds());
            }
            if (status.remainingFailures() <= LOCK_WARNING_REMAINING_FAILURES) {
                throw lockWarningException(status, codeResult != null);
            }

            // 未达预警阈值时，密码登录返回通用失败
            if (codeResult == null) {
                throw BizException.of(ResultCode.LOGIN_FAILED);
            }
            // 验证码通过但无可用身份时折算为验证码不匹配，避免暴露地址是否注册
            throw SysVerifyCodeService.rejection(codeResult == VerifyCodeManager.CheckResult.PASSED
                ? VerifyCodeManager.CheckResult.MISMATCH : codeResult);
        }

        // 3. 凭据通过后复查锁定状态，防止密码比对或验证码校验期间并发请求已触发锁定
        long postCheckLockSeconds = loginLockManager.getLockRemainingSeconds(failureSubject);
        if (postCheckLockSeconds > 0) {
            throw lockedException(postCheckLockSeconds);
        }

        // 4. 清除账号连续失败记录，并确认归属用户存在且处于启用状态
        loginLockManager.clearFailures(failureSubject);
        SysUser user = Optional.ofNullable(sysUserRepository.findById(identity.getUserId()))
            .orElseThrow(() -> BizException.of(ResultCode.LOGIN_FAILED));
        user.assertEnabled();

        // 5. 若携带扫码登录签发的待绑定令牌，将第三方平台账号绑定至当前已验证用户
        bindPendingOAuth(user, loginDTO.getBindToken());

        // 6. 按用户角色与可用租户决定直接进入工作区、进入租户选择页或拒绝登录
        return enterWorkspace(user, loginDTO.getLoginDevice(), loginDTO.isRememberMe());
    }

    /**
     * 扫码登录；平台账号已绑定时与密码登录共用租户判断和建立登录，未绑定时返回待绑定令牌
     * <p>
     * 授权码和 state 都只能使用一次，不计入登录失败次数；停用的身份或用户按登录失败处理
     *
     * @param identityType 扫码平台身份类型
     * @param loginDTO     授权码、state 和登录端信息
     * @return {@link SysAuthTokenVO} 正式令牌、预登录令牌或待绑定令牌
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    public SysAuthTokenVO oauthLogin(IdentityType identityType, SysAuthOAuthLoginDTO loginDTO) {
        Long userId = null;
        String account = null;
        try {
            // 1. 名单内的 IP 直接拒绝，其余核对 state 后用授权码换取平台账号
            assertClientIpAllowed(IpUtils.getClientIp());
            OAuthUserProfileDTO profile = sysOAuthLoginService.exchangeLogin(
                identityType, loginDTO.getCode(), loginDTO.getState(), loginDTO.getLoginDevice());

            // 2. 平台账号还没有绑定时签发待绑定令牌，由用户登录已有账号完成绑定
            SysIdentity identity = sysIdentityRepository.findVerifiedByTypeAndIdentifier(identityType, profile.subject());
            if (identity == null) {
                String bindToken = oauthBindTokenManager.issue(
                    sysIdentityAssembler.toPendingBinding(profile, identityType.oauthProvider()));
                log.info("扫码账号尚未绑定，已签发待绑定令牌, provider={}", identityType.oauthProvider());
                return SysAuthTokenVO.builder()
                    .requireBinding(true)
                    .bindToken(bindToken)
                    .bindIdentityType(identityType)
                    .bindDisplayName(profile.displayName())
                    .build();
            }

            // 3. 已绑定时确认身份和用户都可用，再进入工作区
            if (!identity.isEnabled()) {
                throw BizException.of(ResultCode.LOGIN_FAILED);
            }
            SysUser user = Optional.ofNullable(sysUserRepository.findById(identity.getUserId()))
                .orElseThrow(() -> BizException.of(ResultCode.LOGIN_FAILED));
            userId = user.getId();
            account = user.getAccount();
            user.assertEnabled();
            return enterWorkspace(user, loginDTO.getLoginDevice(), loginDTO.isRememberMe());
        } catch (BizException ex) {
            loginLogRecorder.loginRejected(userId, account, String.valueOf(ex.getCode()), loginDTO.getLoginDevice());
            throw ex;
        }
    }

    /**
     * 读取并删除待绑定令牌，把扫码的平台账号绑定到刚通过凭据校验的用户
     *
     * @param user      已通过凭据校验且启用的用户
     * @param bindToken 待绑定令牌，为空时不处理
     * @throws BizException 令牌已失效或平台账号已绑定其他用户
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    private void bindPendingOAuth(SysUser user, String bindToken) {
        if (StringUtils.isBlank(bindToken)) {
            return;
        }
        OAuthBindTokenManager.PendingBinding binding = oauthBindTokenManager.consume(bindToken)
            .orElseThrow(() -> BizException.i18n("auth.oauth.bind-token.expired"));
        IdentityType identityType = IdentityType.ofOAuthProvider(binding.provider());
        sysIdentityService.bindOAuth(user.getId(), identityType,
            binding.subject(), binding.displayName(), binding.extra());
        log.info("登录时绑定扫码账号, userId={}, provider={}", user.getId(), binding.provider());
    }

    /**
     * 凭据通过后进入工作区；平台角色进入平台工作区，其他用户按可进入的租户数量直接登录、先选租户或拒绝登录
     *
     * @param user              已通过凭据校验且启用的用户
     * @param loginDevice       登录端类型，为空或无法识别时使用 WEB
     * @param rememberRequested 浏览器端是否勾选了记住我
     * @return {@link SysAuthTokenVO} 正式令牌，或多租户成员的预登录令牌与租户候选
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private SysAuthTokenVO enterWorkspace(SysUser user, String loginDevice, boolean rememberRequested) {
        // 1. 有启用的特权平台角色时优先进入平台，否则按可用租户数量决定登录方式
        boolean platformUser = sysRoleRepository.existsEnabledPlatformRoleByUserId(user.getId());
        UserContext.Session session;
        if (platformUser) {
            session = UserContext.Session.platform();
        } else {
            // 仅保留成员启用且租户启用、未归档、未到期的成员关系，无可进入租户时拒绝登录，不改用平台身份
            UsableMemberships usable = usableMemberships(user.getId());
            if (usable.members().isEmpty()) {
                log.warn("用户没有可进入的租户工作区，登录被拒绝: userId={}, account={}", user.getId(), user.getAccount());
                throw BizException.of(ResultCode.NO_TENANT_ACCESS);
            }
            if (usable.members().size() >= TENANT_SELECTION_MIN_OPTIONS) {
                return buildTenantSelection(user, buildTenantOptions(usable, null));
            }
            session = toTenantSession(usable.members().getFirst());
        }

        // 1.1 先校验目标工作区 IP 白名单，平台与各租户策略互不影响
        assertWorkspaceIpAllowed(session.tenantId(), IpUtils.getClientIp());

        // 2. 建立登录状态并缓存用户信息，登记登录记录并更新最近登录信息；是否记住登录只看浏览器端和平台策略
        LoginDevice device = LoginDevice.ofOrDefault(loginDevice);
        boolean rememberMe = sysLoginSessionService.shouldRememberLogin(device, rememberRequested);
        SysAuthTokenVO tokenVO = establishLogin(user, session, device, rememberMe);
        log.info("用户登录成功, userId={}, account={}, contextType={}, tenantId={}, device={}, rememberMe={}",
            user.getId(), user.getAccount(), session.contextType(), session.tenantId(), device, rememberMe);
        return tokenVO;
    }

    /**
     * 多租户用户使用一次性 {@code preAuthToken} 选择租户，并签发正式令牌
     * 预登录令牌无效或用户不存在时按拒绝记日志，账号为空
     *
     * @param selectDTO 选择租户请求（preAuthToken + tenantId）
     * @return {@link SysAuthTokenVO} 正式令牌
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public SysAuthTokenVO completeTenantLogin(SysAuthSelectTenantDTO selectDTO) {
        // 1. 读取并删除一次性预登录令牌，再据此找到用户，防止并发请求用同一令牌重复登录
        Long userId = preAuthTokenManager.consume(selectDTO.getPreAuthToken())
            .orElseThrow(() -> {
                BizException ex = BizException.i18n("auth.login.expired");
                loginLogRecorder.loginRejected(null, null, String.valueOf(ex.getCode()), selectDTO.getLoginDevice());
                return ex;
            });
        SysUser user = Optional.ofNullable(sysUserRepository.findById(userId))
            .orElseThrow(() -> {
                BizException ex = BizException.of(ResultCode.LOGIN_FAILED);
                loginLogRecorder.loginRejected(null, null, String.valueOf(ex.getCode()), selectDTO.getLoginDevice());
                return ex;
            });

        // 2. 确认用户仍可进入所选租户后签发正式令牌，失败时按已查到的账号记日志
        try {
            return doCompleteTenantLogin(selectDTO, user);
        } catch (BizException ex) {
            loginLogRecorder.loginRejected(user.getId(), user.getAccount(), String.valueOf(ex.getCode()), selectDTO.getLoginDevice());
            throw ex;
        }
    }

    /**
     * 断言用户启用后校验目标租户成员关系，并签发正式令牌
     *
     * @param selectDTO 选择租户请求
     * @param user      已读取并删除预登录令牌后查出的用户
     * @return {@link SysAuthTokenVO} 正式令牌
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private SysAuthTokenVO doCompleteTenantLogin(SysAuthSelectTenantDTO selectDTO, SysUser user) {
        // 1. 确认账号仍启用
        user.assertEnabled();

        // 2. 确认用户属于目标租户且租户可用，先拦截平台 IP 黑名单再校验目标租户 IP 白名单
        SysTenantUser membership = requireUsableMembership(selectDTO.getTenantId(), user.getId());
        String clientIp = IpUtils.getClientIp();
        assertClientIpAllowed(clientIp);
        assertWorkspaceIpAllowed(membership.getTenantId(), clientIp);
        UserContext.Session session = toTenantSession(membership);

        // 3. 签发正式令牌并保存登录记录，是否记住登录沿用登录第一步的选择
        LoginDevice device = LoginDevice.ofOrDefault(selectDTO.getLoginDevice());
        boolean rememberMe = sysLoginSessionService.shouldRememberLogin(device, selectDTO.isRememberMe());
        SysAuthTokenVO tokenVO = establishLogin(user, session, device, rememberMe);
        log.info("用户选择租户登录成功, userId={}, tenantId={}, device={}, rememberMe={}",
            user.getId(), session.tenantId(), device, rememberMe);
        return tokenVO;
    }

    /**
     * 切换当前会话的租户，平台身份不可调用
     * 更新登录记录前失败时恢复原请求身份，并尝试恢复会话缓存、清除目标租户的用户缓存和新刷新令牌
     * 登录记录切换成功后保留新租户，日志或事件处理失败也维持已切换状态
     *
     * @param switchDTO 切换租户请求（目标 tenantId）
     * @return {@link SysAuthTokenVO} 复用访问令牌，并返回绑定新租户的刷新令牌
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public SysAuthTokenVO switchTenant(SysAuthSwitchTenantDTO switchDTO) {
        Long userId = StpUtil.getLoginIdAsLong();
        String tokenValue = StpUtil.getTokenValue();

        // 1. 确认当前登录用户有正常的租户会话；平台会话和代入会话不能切换租户
        UserContext previousUser = UserContextHolder.peek();
        if (previousUser == null || previousUser.session() == null || !Objects.equals(previousUser.userId(), userId)) {
            throw BizException.i18n("auth.login.switch-tenant.relogin");
        }
        UserContext.Session current = previousUser.session();
        if (!current.isTenant()) {
            log.warn("平台会话尝试切换租户，已拒绝: userId={}", userId);
            throw BizException.i18n("auth.login.switch-tenant.unnecessary");
        }

        // 切换租户需要普通登录记录，代入会话单独登记
        if (ImpersonationAuditHook.DEVICE_TYPE_IMPERSONATION.equals(current.deviceType())) {
            log.warn("代入会话尝试切换租户，已拒绝: userId={}, targetTenantId={}", userId, switchDTO.getTenantId());
            throw BizException.i18n("auth.login.switch-tenant.impersonation-forbidden");
        }

        // 2. 确认用户属于目标租户且租户可用，先拦截平台 IP 黑名单再校验目标租户 IP 白名单
        SysTenantUser membership = requireUsableMembership(switchDTO.getTenantId(), userId);
        Long fromTenantId = current.tenantId();
        Long targetTenantId = membership.getTenantId();
        String clientIp = IpUtils.getClientIp();
        assertClientIpAllowed(clientIp);
        assertWorkspaceIpAllowed(targetTenantId, clientIp);

        // 3. 保留访问令牌，暂时按目标租户加载用户与权限，并记住失败时要恢复的旧线程身份
        //    先切换当前线程上下文并确认用户仍启用，随后写入目标会话与权限缓存
        String deviceType = Objects.requireNonNullElseGet(current.deviceType(), StpUtil::getLoginDeviceType);
        UserContext.Session target = toTenantSession(membership).withDeviceType(deviceType);
        String refreshToken = null;
        boolean sessionSaved = false;
        boolean loginSessionRotated = false;
        try {
            UserContextHolder.set(previousUser.withSession(target));
            SysUser user = Optional.ofNullable(sysUserRepository.findById(userId))
                .orElseThrow(() -> BizException.i18n("auth.login.switch-tenant.relogin"));
            user.assertEnabled();

            // 预热目标租户的用户和权限缓存，并在 Redis 中更新当前访问令牌的归属会话
            UserContext targetUser = userContextCache.loadAndSave(targetTenantId, () -> buildUserContext(user));
            List<String> targetPermissions = cachePermissions(userId, targetTenantId, targetUser.roleCodes());
            sessionContextCache.save(tokenValue, target);
            sessionSaved = true;

            // 按当前登录记录恢复设备与记住登录标记，确保新刷新令牌的有效期与续期策略一致
            SysLoginSession currentLoginSession = sysLoginSessionService.getActiveByAccessToken(tokenValue);
            LoginDevice device = LoginDevice.ofOrDefault(Optional.ofNullable(currentLoginSession)
                .map(SysLoginSession::getLoginDevice)
                .orElse(deviceType));
            boolean rememberMe = currentLoginSession != null && currentLoginSession.isRemembered();
            Duration duration = sysLoginSessionService.refreshTtl(device, rememberMe);
            refreshToken = refreshTokenManager.issue(userId, targetTenantId, device.name(), duration);

            // 4. 登录记录确认切换成功后，才替换本请求的用户、会话和权限
            sysLoginSessionService.rotateOnSwitchTenant(tokenValue, refreshToken, targetTenantId, membership.getId());
            loginSessionRotated = true;

            UserContextHolder.set(targetUser.withSession(target));
            RequestPermissionCache requestCache = RequestPermissionCache.current();
            if (requestCache != null && Objects.equals(requestCache.getTokenValue(), tokenValue)) {
                requestCache.switchWorkspace(targetTenantId, targetPermissions);
            }

            // 5. 记录与发布切换结果；此后若失败，不再把已切换的请求改回旧租户
            loginLogRecorder.tenantSwitched(LoginLogRecorder.Session.builder()
                .sessionId(currentLoginSession == null ? null : currentLoginSession.getId())
                .userId(userId)
                .account(user.getAccount())
                .tenantId(targetTenantId)
                .loginDevice(device.name())
                .build(), fromTenantId);

            eventPublisher.publishEvent(new TenantSwitchedEvent(tokenValue));
            log.info("用户切换租户成功, userId={}, fromTenantId={}, toTenantId={}", userId, fromTenantId, targetTenantId);
            return buildTokenVO(refreshToken, target.contextType());
        } catch (RuntimeException ex) {
            // 数据库登录记录已完成切换时保留新租户状态，不回滚为旧租户
            if (loginSessionRotated) {
                throw ex;
            }

            // 登录记录尚未切换时尝试恢复原会话缓存，恢复失败再直接清除以待下次请求按记录重建
            try {
                if (sessionSaved) {
                    sessionContextCache.save(tokenValue, current);
                }
            } catch (RuntimeException cleanupFailure) {
                ex.addSuppressed(cleanupFailure);
                try {
                    sessionContextCache.evict(tokenValue);
                } catch (RuntimeException evictionFailure) {
                    ex.addSuppressed(evictionFailure);
                }
            }

            // 清理本次预加载的目标租户用户缓存，避免脏数据留存
            try {
                userContextCache.evict(userId, targetTenantId);
            } catch (RuntimeException cleanupFailure) {
                ex.addSuppressed(cleanupFailure);
            }

            // 作废尚未绑定会话的本次新签发刷新令牌，并在 finally 中恢复线程身份
            try {
                if (refreshToken != null) {
                    refreshTokenManager.revoke(refreshToken);
                }
            } catch (RuntimeException cleanupFailure) {
                ex.addSuppressed(cleanupFailure);
            } finally {
                // 清理失败也恢复线程身份，原异常仍由调用方处理
                UserContextHolder.set(previousUser);
            }
            throw ex;
        }
    }

    /**
     * 使用刷新令牌签发新的访问令牌，同时更换刷新令牌，当前租户保持不变
     *
     * @param refreshDTO 包含旧刷新令牌的请求
     * @return {@link SysAuthTokenVO} 新签发的访问令牌和刷新令牌
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    public SysAuthTokenVO refreshToken(SysAuthRefreshDTO refreshDTO) {
        String oldRefreshToken = refreshDTO.getRefreshToken();

        // 1. 先检查 Redis 中的有效令牌，找不到时排查是否属于已轮换旧令牌的重放攻击
        Optional<RefreshTokenManager.RefreshRecord> recordOpt = refreshTokenManager.validate(oldRefreshToken);
        if (recordOpt.isEmpty()) {
            // 若检测到已轮换旧令牌被重放，则按异常会话触发安全吊销
            if (sysLoginSessionService.detectAndHandleReplay(oldRefreshToken)) {
                throw BizException.i18n("auth.login.abnormal");
            }
            loginLogRecorder.refreshRejected(null, null, String.valueOf(ResultCode.REFRESH_TOKEN_INVALID.getCode()));
            throw BizException.of(ResultCode.REFRESH_TOKEN_INVALID);
        }
        RefreshTokenManager.RefreshRecord record = recordOpt.get();

        // 2. 先查旧令牌对应的活跃会话，并核对用户、租户、设备与账号状态
        //    并发刷新时后到请求查不到活跃会话，统一返回刷新失效码，供前端等待先到标签页写入新凭证
        SysLoginSession loginSession = sysLoginSessionService.getActiveByRefreshToken(oldRefreshToken);
        if (loginSession == null || !loginSession.isActive()) {
            throw BizException.i18n(ResultCode.REFRESH_TOKEN_INVALID, "system.login-session.expired");
        }

        // 校验 Redis 令牌元数据与数据库登录记录的用户、租户和设备类型完全一致
        if (!Objects.equals(loginSession.getUserId(), record.userId())
            || !Objects.equals(loginSession.getTenantId(), record.tenantId())
            || !record.deviceType().equals(loginSession.getLoginDevice())) {
            loginLogRecorder.refreshRejected(record.userId(), null, String.valueOf(ResultCode.REFRESH_TOKEN_INVALID.getCode()));
            throw BizException.of(ResultCode.REFRESH_TOKEN_INVALID);
        }

        // 刷新前确认账号仍可用，平台用户还要保留至少一个启用的特权角色
        SysUser user = Optional.ofNullable(sysUserRepository.findById(record.userId()))
            .orElseThrow(() -> {
                loginLogRecorder.refreshRejected(record.userId(), null, String.valueOf(ResultCode.REFRESH_TOKEN_INVALID.getCode()));
                return BizException.of(ResultCode.REFRESH_TOKEN_INVALID);
            });
        try {
            user.assertEnabled();
            if (record.isPlatform() && !sysRoleRepository.existsEnabledPlatformRoleByUserId(user.getId())) {
                throw BizException.of(ResultCode.REFRESH_TOKEN_INVALID);
            }
        } catch (BizException ex) {
            loginLogRecorder.refreshRejected(record.userId(), null, String.valueOf(ex.getCode()));
            throw ex;
        }

        // 3. 保留原工作区，租户会话还要复核成员关系和租户状态
        UserContext.Session session = record.isPlatform() ? UserContext.Session.platform()
            : toTenantSession(requireUsableMembership(record.tenantId(), user.getId()));
        String clientIp = IpUtils.getClientIp();
        assertClientIpAllowed(clientIp);
        assertWorkspaceIpAllowed(session.tenantId(), clientIp);
        LoginDevice device = LoginDevice.ofOrDefault(record.deviceType());
        Duration refreshTokenTtl = sysLoginSessionService.refreshTtl(device, loginSession.isRemembered());

        // 4. 先作废旧刷新令牌再签发新令牌，完整缓存只续期而不重写旧内容
        refreshTokenManager.revoke(oldRefreshToken);
        SysAuthTokenVO tokenVO = establishLoginForRotation(user, session, device, refreshTokenTtl);

        // 5. 用旧哈希和 ACTIVE 状态条件更新同一条会话；冲突时只撤销本次签发的令牌
        try {
            LoginSessionRotationResult rotation = sysLoginSessionService.rotateOnRefresh(
                loginSession, oldRefreshToken, tokenVO.getAccessToken(), tokenVO.getRefreshToken(), refreshTokenTtl);
            loginLogRecorder.refreshed(LoginLogRecorder.Session.builder()
                .sessionId(rotation.sessionId())
                .userId(user.getId())
                .account(user.getAccount())
                .tenantId(session.tenantId())
                .loginDevice(device.name())
                .build(), rotation.expiredAt());
        } catch (RuntimeException ex) {
            // 仅撤销本次轮换新签发的访问与刷新令牌，不影响已胜出的并发刷新会话
            revokeIssuedRotation(user.getId(), session.tenantId(), tokenVO.getAccessToken(), tokenVO.getRefreshToken());
            throw ex;
        }
        log.info("用户刷新令牌成功, userId={}, tenantId={}", user.getId(), session.tenantId());
        return tokenVO;
    }

    /**
     * 退出当前登录，清除用户和会话缓存；请求中带有刷新令牌时一并作废
     *
     * @param logoutDTO 退出登录请求对象，允许为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    public void logout(SysAuthLogoutDTO logoutDTO) {
        Long loginId = null;

        // 1. 清除当前用户和会话缓存，并结束对应的登录记录
        if (StpUtil.isLogin()) {
            loginId = StpUtil.getLoginIdAsLong();
            String tokenValue = StpUtil.getTokenValue();
            Long tenantId = sessionContextCache.get(tokenValue).map(UserContext.Session::tenantId).orElse(null);
            SysLoginSession session = sysLoginSessionService.getActiveByAccessToken(tokenValue);
            userContextCache.evict(loginId, tenantId);
            sessionContextCache.evict(tokenValue);
            // 代入状态下先结束代入记录，普通登录则吊销登录记录
            if (!sysImpersonationSessionService.endByAccessTokenIfImpersonation(tokenValue)) {
                sysLoginSessionService.revokeByAccessToken(tokenValue, LoginSessionRevokeReason.LOGOUT);
                UserContext userContext = UserContextHolder.peek();
                loginLogRecorder.loggedOut(LoginLogRecorder.Session.builder()
                    .sessionId(session == null ? null : session.getId())
                    .loginDevice(session == null ? null : session.getLoginDevice())
                    .userId(loginId)
                    .account(userContext == null ? null : userContext.account())
                    .tenantId(tenantId)
                    .build());
            }
        }

        // 2. 若请求携带刷新令牌，一并作废
        Optional.ofNullable(logoutDTO).map(SysAuthLogoutDTO::getRefreshToken)
            .filter(token -> !token.isBlank())
            .ifPresent(refreshTokenManager::revoke);

        // 3. 退出当前登录会话
        StpUtil.logout();
        log.info("用户退出登录, userId={}", loginId);
    }

    /**
     * 登录拦截器未从缓存读到用户时，按指定工作区从数据库加载用户信息
     * 结果不包含会话，由登录拦截器负责写入缓存
     *
     * @param userId   用户 ID
     * @param tenantId 工作区租户 ID，平台为 {@code null}
     * @return {@link UserContext} 不含会话的用户上下文
     * @throws BizException 用户不存在、已停用或已失去平台登录资格时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @Override
    public UserContext loadUserContext(Long userId, Long tenantId) {
        SysUser user = Optional.ofNullable(sysUserRepository.findById(userId))
            .orElseThrow(() -> BizException.of(ResultCode.ACCESS_TOKEN_INVALID));
        user.assertEnabled();

        // 解绑角色后，缓存中的平台会话可能仍然有效
        if (tenantId == null && !sysRoleRepository.existsEnabledPlatformRoleByUserId(userId)) {
            throw BizException.of(ResultCode.ACCESS_TOKEN_INVALID);
        }

        // 角色、组织和岗位查询受租户隔离限制，在目标工作区内读取
        UserContext userContext = UserContextHolder.callInWorkspace(tenantId, () -> buildUserContext(user));
        log.debug("用户上下文从数据库重建, userId={}, tenantId={}", userId, tenantId);
        return userContext;
    }

    /**
     * 在任务工作区复查发起人及业务权限，使用登录流程相同的角色、组织和部门数据
     *
     * @param userId     发起人
     * @param permission 业务权限码
     * @return {@link TaskInitiator} 当前身份和已授权的按钮权限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    public TaskInitiator getTaskInitiator(Long userId, String permission) {
        // 1. 确认账号可用，且发起人仍能进入原工作区
        Long tenantId = UserContextHolder.tenantId();
        SysUser user = sysUserRepository.findById(userId);
        if (user == null || user.isDisabled()
            || (tenantId == null && !sysRoleRepository.existsEnabledPlatformRoleByUserId(userId))) {
            throw BizException.i18n("task.initiator.invalid");
        }
        if (tenantId != null) {
            try {
                requireUsableMembership(tenantId, userId);
            } catch (BizException ex) {
                throw BizException.i18n("task.initiator.invalid");
            }
        }

        // 2. 重新加载角色和归属，复核任务需要的业务权限
        UserContext context = buildUserContext(user);
        var permissions = RoleCode.isPlatformAdmin(context.roleCodes(), tenantId)
            ? List.of(Chars.ASTERISK) : collectPermissions(userId, tenantId, context.roleCodes());
        if (!StpUtil.getStpLogic().hasElement(permissions, permission)) {
            throw BizException.i18n("task.initiator.invalid");
        }
        return new TaskInitiator(context, permissions);
    }

    /**
     * 已复查的用户身份与工作区按钮权限
     *
     * @param user        任务发起人
     * @param permissions 当前工作区内有效的按钮权限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    public record TaskInitiator(UserContext user, List<String> permissions) {
    }

    /**
     * 根据访问令牌从进行中的代入记录或活跃登录记录重建会话，由调用方负责缓存
     * 普通租户登录还须校验记录所属的成员关系存在且已启用
     *
     * @param userId     Sa-Token 登录账号 ID
     * @param tokenValue 当前请求的访问令牌明文
     * @return {@link UserContext.Session} 重建后的会话上下文
     * @throws BizException 未查到进行中的代入或活跃登录，或普通租户登录的成员关系缺失、停用时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @Override
    public UserContext.Session loadSession(Long userId, String tokenValue) {
        // 1. 代入令牌的目标租户只从代入记录读取
        UserContext.Session impersonation = sysImpersonationSessionService.rebuildSessionIfImpersonation(tokenValue);
        if (impersonation != null) {
            return impersonation;
        }

        // 2. 普通登录按登录记录恢复，记录不存在或已吊销时直接拒绝
        SysLoginSession loginSession = Optional.ofNullable(sysLoginSessionService.getActiveByAccessToken(tokenValue))
            .orElseThrow(() -> {
                log.warn("会话重建失败：登录态有效但没有活跃会话记录: userId={}", userId);
                return BizException.of(ResultCode.ACCESS_TOKEN_INVALID);
            });

        // 3. 恢复平台会话前确认用户仍有资格进入平台
        if (loginSession.isPlatform()) {
            if (!sysRoleRepository.existsEnabledPlatformRoleByUserId(userId)) {
                throw BizException.of(ResultCode.ACCESS_TOKEN_INVALID);
            }
            return UserContext.Session.platform();
        }

        // 4. 租户登录按记录中的租户加载成员关系，成员关系停用或不存在时直接拒绝
        SysTenantUser membership = Optional.ofNullable(
                sysTenantUserRepository.findByTenantIdAndUserId(loginSession.getTenantId(), userId))
            .filter(SysTenantUser::isEnabled)
            .orElseThrow(() -> {
                log.warn("会话重建失败：会话所属租户的成员关系已失效: userId={}, tenantId={}", userId, loginSession.getTenantId());
                return BizException.of(ResultCode.ACCESS_TOKEN_INVALID);
            });
        return toTenantSession(membership);
    }

    /**
     * 签发登录令牌、写入用户缓存并登记 ACTIVE 会话
     * 任一步失败都撤销新令牌并清理本次写入的缓存
     *
     * @param user       登录用户
     * @param target     目标会话信息，签发时补上登录端作为设备类型
     * @param device     登录端类型
     * @param rememberMe 是否记住登录，已按登录端和平台策略确定
     * @return {@link SysAuthTokenVO} 正式令牌
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private SysAuthTokenVO establishLogin(SysUser user, UserContext.Session target, LoginDevice device, boolean rememberMe) {
        Long userId = user.getId();
        UserContext.Session session = target.withDeviceType(device.name());
        Long tenantId = session.tenantId();
        Duration refreshTokenTtl = sysLoginSessionService.refreshTtl(device, rememberMe);

        // 1. 先以系统用户进入目标会话，后续角色、菜单和权限查询才会限制在这个租户
        UserContextHolder.set(UserContext.ofSystem().withSession(session));

        // 2. 建立 Sa-Token 登录状态并签发访问令牌
        loginWithDevice(userId, device);
        String accessToken = StpUtil.getTokenValue();
        String refreshToken = null;
        SysAuthTokenVO.PreviousLogin previousLogin;
        try {
            // 3. 按本次工作区重建用户上下文和按钮权限
            UserContext userContext = userContextCache.loadAndSave(tenantId, () -> buildUserContext(user));
            cachePermissions(userId, tenantId, userContext.roleCodes());

            // 4. 按访问令牌缓存会话信息，后续请求可直接取得当前租户身份
            sessionContextCache.save(accessToken, session);

            // 5. 签发绑定当前租户的刷新令牌，刷新后仍然进入这个租户
            refreshToken = refreshTokenManager.issue(userId, tenantId, device.name(), refreshTokenTtl);

            // 6. 保存本次登录，取得写入前的上次登录信息供前端提示
            previousLogin = sysLoginSessionService.recordLogin(SysLoginSessionRecordDTO.builder()
                .userId(userId)
                .sessionContext(session)
                .accessTokenValue(accessToken)
                .refreshTokenValue(refreshToken)
                .device(device)
                .rememberMe(rememberMe)
                .build());
        } catch (RuntimeException ex) {
            revokeIssuedLogin(userId, tenantId, accessToken, refreshToken);
            throw ex;
        }

        SysAuthTokenVO tokenVO = buildTokenVO(refreshToken, session.contextType());
        tokenVO.setPreviousLogin(previousLogin);
        return tokenVO;
    }

    /**
     * 刷新时签发新访问令牌，续期或重建用户缓存，随后条件更新原会话
     * 失败时只撤销新令牌，保留其他会话共用的用户缓存
     *
     * @param user            已校验状态的登录用户
     * @param target          保持原工作区的会话；租户成员关系已重新校验
     * @param device          沿用原会话的登录端
     * @param refreshTokenTtl 新刷新令牌的有效期，已按登录端和是否记住登录确定
     * @return {@link SysAuthTokenVO} 新访问令牌和刷新令牌
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private SysAuthTokenVO establishLoginForRotation(SysUser user, UserContext.Session target,
                                                     LoginDevice device, Duration refreshTokenTtl) {
        Long userId = user.getId();
        UserContext.Session session = target.withDeviceType(device.name());
        Long tenantId = session.tenantId();

        // 1. 先以系统用户进入目标会话，后续角色、菜单和权限查询才会限制在这个租户
        UserContextHolder.set(UserContext.ofSystem().withSession(session));

        // 2. 建立 Sa-Token 登录状态并签发访问令牌
        loginWithDevice(userId, device);
        String accessToken = StpUtil.getTokenValue();
        String refreshToken = null;
        try {
            // 3. 用户上下文和权限两个缓存字段都有效时只为现有缓存续期；任一缺失或被并发删除则完整重建
            userContextCache.refreshOrRebuild(userId, tenantId, () -> buildUserContext(user),
                rebuilt -> collectPermissions(userId, tenantId, rebuilt.roleCodes()));

            // 4. 按新访问令牌缓存会话信息
            sessionContextCache.save(accessToken, session);

            // 5. 签发绑定原租户的新刷新令牌
            refreshToken = refreshTokenManager.issue(userId, tenantId, device.name(), refreshTokenTtl);
            return buildTokenVO(refreshToken, session.contextType());
        } catch (RuntimeException ex) {
            revokeIssuedRotation(userId, tenantId, accessToken, refreshToken);
            throw ex;
        }
    }

    /**
     * 刷新失败只清理本次新签发的令牌和访问令牌会话缓存，保留其他会话共用的用户 Hash
     * 每项清理独立执行，原始异常由调用方继续抛出
     *
     * @param userId       用户 ID，仅用于故障日志
     * @param tenantId     当前租户 ID，仅用于故障日志
     * @param accessToken  新访问令牌；尚未签发时为空
     * @param refreshToken 新刷新令牌；尚未签发时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private void revokeIssuedRotation(Long userId, Long tenantId, String accessToken, String refreshToken) {
        revokeIssuedTokens("刷新补偿", userId, tenantId, accessToken, refreshToken);
    }

    /**
     * 撤销本次登录已签发的访问令牌、刷新令牌，并清掉这次写入的用户和会话缓存
     * 任一步失败只记日志，避免补偿异常盖住原来的失败原因
     *
     * @param userId       用户 ID
     * @param tenantId     本次登录的租户 ID；平台身份为 {@code null}
     * @param accessToken  已签发的访问令牌；尚未签发时为空
     * @param refreshToken 已签发的刷新令牌；尚未签发时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private void revokeIssuedLogin(Long userId, Long tenantId, String accessToken, String refreshToken) {
        // 1. 撤销本次签发的访问令牌、会话缓存和刷新令牌
        revokeIssuedTokens("登录补偿", userId, tenantId, accessToken, refreshToken);

        // 2. 清除本次工作区的用户缓存，清理失败只记日志，保留原登录异常
        try {
            userContextCache.evict(userId, tenantId);
        } catch (RuntimeException ex) {
            log.error("登录补偿清除用户缓存失败, userId={}, tenantId={}", userId, tenantId, ex);
        }
    }

    /**
     * 补偿撤销本次签发的访问令牌和刷新令牌，并清理会话缓存；单项失败只记日志，不掩盖原始异常
     *
     * @param scene        补偿场景名称，用于故障日志区分登录或刷新
     * @param userId       用户 ID，仅用于故障日志
     * @param tenantId     当前租户 ID，平台后台为空
     * @param accessToken  访问令牌，尚未签发时为空
     * @param refreshToken 刷新令牌，尚未签发时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private void revokeIssuedTokens(String scene, Long userId, Long tenantId, String accessToken, String refreshToken) {
        if (StringUtils.isNotBlank(accessToken)) {
            try {
                StpUtil.logoutByTokenValue(accessToken);
            } catch (RuntimeException ex) {
                log.error("{}撤销访问令牌失败, userId={}, tenantId={}", scene, userId, tenantId, ex);
            }
            try {
                sessionContextCache.evict(accessToken);
            } catch (RuntimeException ex) {
                log.error("{}清除会话缓存失败, userId={}, tenantId={}", scene, userId, tenantId, ex);
            }
        }
        if (StringUtils.isNotBlank(refreshToken)) {
            try {
                refreshTokenManager.revoke(refreshToken);
            } catch (RuntimeException ex) {
                log.error("{}作废刷新令牌失败, userId={}, tenantId={}", scene, userId, tenantId, ex);
            }
        }
    }

    /**
     * 使用项目设备类型创建 Sa-Token 登录态，并关闭框架内置的账号总登录数限制；登录数量由平台登录会话策略按设备统一管理
     *
     * @param userId 用户 ID
     * @param device 登录端类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private void loginWithDevice(Long userId, LoginDevice device) {
        SaLoginParameter loginParameter = new SaLoginParameter()
            .setDeviceType(device.name())
            .setMaxLoginCount(LoginSessionSetting.UNLIMITED);
        StpUtil.login(userId, loginParameter);
    }

    /**
     * 构造多租户成员的租户选择响应（预登录令牌 + 租户候选），不写入正式登录态
     *
     * @param user    登录用户
     * @param options 本次查询确认可用的租户选项
     * @return {@link SysAuthTokenVO} 仅含 preAuthToken 与 tenantOptions
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private SysAuthTokenVO buildTenantSelection(SysUser user, List<SysAuthTokenVO.TenantOption> options) {
        String preAuthToken = preAuthTokenManager.issue(user.getId());
        log.info("多租户成员登录待选择租户, userId={}, tenantCount={}", user.getId(), options.size());
        return SysAuthTokenVO.builder()
            .requireTenantSelection(true)
            .preAuthToken(preAuthToken)
            .tenantOptions(options)
            .build();
    }

    /**
     * 查询当前登录用户可进入的租户列表，供工作区内切换租户使用
     *
     * @return {@link List} {@link SysAuthTokenVO.TenantOption} 列表；每项携带是否当前所在租户的标记，平台会话、代入会话或非租户成员返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public List<SysAuthTokenVO.TenantOption> listTenantOptions() {
        // 1. 平台会话没有可切换的租户，代入令牌是一次性的租户视角，也不提供切换选项
        UserContext.Session session = sessionContextCache.get(StpUtil.getTokenValue()).orElse(null);
        boolean impersonating = ImpersonationAuditHook.DEVICE_TYPE_IMPERSONATION
            .equals(StpUtil.getLoginDeviceType());
        if (session == null || session.isPlatform() || impersonating) {
            return List.of();
        }

        // 2. 取用户的活跃成员关系，组装时会剔除已停用、归档或到期的租户
        Long userId = StpUtil.getLoginIdAsLong();
        return buildTenantOptions(usableMemberships(userId), session.tenantId());
    }

    /**
     * 把成员关系批量组装成租户选择项，只保留当前可进入（启用且未到期）的租户
     *
     * @param usable          可进入的租户成员关系及其名称
     * @param currentTenantId 当前会话所在租户；为 null 时不输出 current 标记（登录候选场景）
     * @return {@link List} {@link SysAuthTokenVO.TenantOption} 列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private List<SysAuthTokenVO.TenantOption> buildTenantOptions(UsableMemberships usable, Long currentTenantId) {
        // 登录候选不输出 current，工作区切换才比较是否当前租户
        boolean markCurrentTenant = currentTenantId != null;
        return usable.members().stream()
            .map(m ->
                SysAuthTokenVO.TenantOption.builder()
                    .tenantId(m.getTenantId())
                    .tenantName(usable.names().get(m.getTenantId()))
                    .current(markCurrentTenant ? Objects.equals(m.getTenantId(), currentTenantId) : null)
                    .build())
            .toList();
    }

    /**
     * 查询活跃且租户启用、未归档、未到期的成员关系，供登录分流
     *
     * @param userId 用户 ID
     * @return {@link UsableMemberships} 本次读取的有效关系和租户名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private UsableMemberships usableMemberships(Long userId) {
        List<SysTenantUser> memberships = sysTenantUserRepository.findActiveByUserId(userId);
        List<Long> tenantIds = memberships.stream().map(SysTenantUser::getTenantId).toList();
        Map<Long, String> names = sysTenantRepository.findUsableNameMapByIds(tenantIds);
        return new UsableMemberships(memberships.stream()
            .filter(member -> names.containsKey(member.getTenantId())).toList(), names);
    }

    /**
     * 同一次登录分流和候选列表共用的查询结果，选择租户时重新校验资格
     *
     * @param members 按原顺序排列的成员关系
     * @param names   可进入的租户名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private record UsableMemberships(List<SysTenantUser> members, Map<Long, String> names) {
    }

    /**
     * 校验成员关系所属租户处于可进入状态
     *
     * @param membership 成员关系（须已是启用成员）
     * @return {@link SysTenantUser} 原成员关系
     * @throws BizException 租户非启用态时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private SysTenantUser assertMembershipUsable(SysTenantUser membership) {
        sysTenantService.getActiveTenantOrThrow(membership.getTenantId());
        return membership;
    }

    /**
     * 校验用户在目标租户的成员关系存在且可用（成员启用 + 租户启用）
     *
     * @param tenantId 目标租户 ID
     * @param userId   用户 ID
     * @return {@link SysTenantUser} 可用的成员关系
     * @throws BizException 非该租户成员、成员被停用或租户非启用态时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private SysTenantUser requireUsableMembership(Long tenantId, Long userId) {
        SysTenantUser membership = Optional.ofNullable(
                sysTenantUserRepository.findByTenantIdAndUserId(tenantId, userId))
            .filter(SysTenantUser::isEnabled)
            .orElseThrow(() -> {
                log.warn("租户成员校验失败: userId={}, tenantId={}", userId, tenantId);
                return BizException.i18n("auth.login.tenant-member.invalid");
            });
        return assertMembershipUsable(membership);
    }

    /**
     * 根据租户成员关系创建会话信息
     *
     * @param membership 成员关系
     * @return {@link UserContext.Session} 租户会话信息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private UserContext.Session toTenantSession(SysTenantUser membership) {
        return UserContext.Session.tenant(
            membership.getTenantId(), membership.getId(),
            membership.getCurrentOrgId(), membership.getCurrentDeptId(), membership.getCurrentPositionId());
    }

    /**
     * 构造登录身份被锁定的提示，时长单位见 {@link #lockShownInHours}
     *
     * @param lockSeconds 剩余锁定秒数
     * @return {@link BizException} 锁定提示
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    private static BizException lockedException(long lockSeconds) {
        if (lockShownInHours(lockSeconds)) {
            return BizException.i18n("auth.login.locked-hours", lockDurationAmount(lockSeconds));
        }
        return BizException.i18n("auth.login.locked", lockDurationAmount(lockSeconds));
    }

    /**
     * 生成带剩余次数和锁定时长的凭据错误提示
     * 密码登录使用 LOGIN_FAILED，验证码登录使用 CAPTCHA_INVALID
     *
     * @param status    本次失败后的锁定状态
     * @param codeLogin 是否为验证码登录
     * @return {@link BizException} 凭据错误提示
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    private static BizException lockWarningException(LoginLockManager.FailureStatus status, boolean codeLogin) {
        long amount = lockDurationAmount(status.lockSeconds());
        ResultCode resultCode = codeLogin ? ResultCode.CAPTCHA_INVALID : ResultCode.LOGIN_FAILED;
        String messageKey = codeLogin ? "auth.login.code-failed.lock-warning" : "auth.login.failed.lock-warning";
        if (lockShownInHours(status.lockSeconds())) {
            return BizException.i18n(resultCode, messageKey + "-hours", status.remainingFailures(), amount);
        }
        return BizException.i18n(resultCode, messageKey, status.remainingFailures(), amount);
    }

    /**
     * 锁定时长向上取整到分钟后不足 1 小时按分钟提示，满 1 小时按小时提示，避免出现“1440 分钟”这样的提示
     *
     * @param lockSeconds 锁定秒数
     * @return {@code boolean} true 表示按小时提示
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    private static boolean lockShownInHours(long lockSeconds) {
        return Math.ceilDiv(lockSeconds, Duration.ofMinutes(1).toSeconds()) >= Duration.ofHours(1).toMinutes();
    }

    /**
     * 把锁定秒数换算成提示里的数值，按 {@link #lockShownInHours} 选定的单位向上取整
     *
     * @param lockSeconds 锁定秒数
     * @return {@code long} 分钟数或小时数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    private static long lockDurationAmount(long lockSeconds) {
        Duration unit = lockShownInHours(lockSeconds) ? Duration.ofHours(1) : Duration.ofMinutes(1);
        return Math.ceilDiv(lockSeconds, unit.toSeconds());
    }

    /**
     * 编码一个随机串作为假凭据，只在首次需要时调用一次
     *
     * @return {@link String} 当前编码器生成的凭据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private String encodeDummyCredential() {
        return passwordEncoder.encode(UuidUtils.uuid());
    }

    /**
     * 生成令牌响应
     *
     * @param refreshToken 刷新令牌
     * @param contextType  当前登录身份类型（平台 / 租户），供前端显示对应页面
     * @return {@link SysAuthTokenVO} 令牌响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private SysAuthTokenVO buildTokenVO(String refreshToken, WorkspaceType contextType) {
        return SysAuthTokenVO.builder()
            .accessToken(StpUtil.getTokenValue())
            .refreshToken(refreshToken)
            .contextType(contextType == null ? null : contextType.getCode())
            .build();
    }

    /**
     * 生成登录用户信息（角色、组织、岗位）；相关查询受 MyBatis 租户隔离限制，
     * 调用前须在 {@code UserContextHolder} 中绑定目标工作区的会话，以只读当前租户数据
     *
     * @param user 用户实体
     * @return {@link UserContext} 用户上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private UserContext buildUserContext(SysUser user) {
        Long userId = user.getId();

        // 1. 读取用户已启用的角色，提取角色 ID 和角色编码；停用角色不进入登录上下文
        List<SysRoleVO> roles = sysRoleRepository.findEnabledByUserId(userId);
        List<Long> roleIds = roles.stream().map(SysRoleVO::getId).toList();
        List<String> roleCodes = roles.stream().map(SysRoleVO::getCode).toList();

        // 2. 读取用户的组织、部门和岗位信息，提取 ID 和名称
        SysUserOrgSnapshot orgSnapshot = sysUserOrgService.getOrgSnapshot(userId);
        SysUserDeptSnapshot deptSnapshot = sysUserDeptService.getDeptSnapshot(userId);
        SysUserPositionSnapshot positionSnapshot = sysUserPositionRepository.findPositionSnapshot(userId);

        // 3. 组装用户上下文，时区与当前用户上下文接口返回的偏好时区使用同一套合并规则
        return UserContext.builder()
            .userId(userId)
            .account(user.getAccount())
            .realName(user.getRealName())
            .nickname(user.getNickname())
            .avatar(user.getAvatar())
            .roleIds(roleIds)
            .roleCodes(roleCodes)
            .orgIds(orgSnapshot.orgIds())
            .primaryOrgId(orgSnapshot.primaryOrgId())
            .primaryOrgName(orgSnapshot.primaryOrgName())
            .deptIds(deptSnapshot.deptIds())
            .primaryDeptId(deptSnapshot.primaryDeptId())
            .primaryDeptName(deptSnapshot.primaryDeptName())
            .principalDeptIds(deptSnapshot.principalDeptIds())
            .positionIds(positionSnapshot.positionIds())
            .primaryPositionIdByDept(positionSnapshot.primaryPositionIdByDept())
            .primaryPositionNameByDept(positionSnapshot.primaryPositionNameByDept())
            .timeZone(sysUserPreferenceService.getEffectiveTimeZone(user))
            .passwordChangeRequired(user.isPasswordChangeRequired())
            .build();
    }

    /**
     * 使用已加载角色查询工作区菜单并缓存去重后的按钮权限
     *
     * @param userId    用户 ID
     * @param tenantId  当前租户 ID；平台身份为 {@code null}
     * @param roleCodes 同一流程中已经加载的角色编码
     * @return {@link List} 本次计算并缓存的按钮权限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private List<String> cachePermissions(Long userId, Long tenantId, List<String> roleCodes) {
        List<String> permissions = collectPermissions(userId, tenantId, roleCodes);
        userContextCache.savePermissions(userId, tenantId, permissions);
        return permissions;
    }

    /**
     * 用本次已加载的角色读取菜单权限；刷新时重建缓存需先计算权限列表，再按同一缓存有效期保存
     *
     * @param userId    用户 ID
     * @param tenantId  当前租户 ID；平台身份为 null
     * @param roleCodes 本次已读取的角色编码
     * @return {@link List} 本次计算的按钮权限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private List<String> collectPermissions(Long userId, Long tenantId, List<String> roleCodes) {
        // 租户管理员只使用本租户已开通菜单，规则与后续鉴权读取一致
        return sysMenuService.listGrantedPermissions(userId, roleCodes, tenantId);
    }
}
