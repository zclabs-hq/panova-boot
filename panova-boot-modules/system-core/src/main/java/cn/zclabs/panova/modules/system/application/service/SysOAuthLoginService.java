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

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.security.token.OAuthPurpose;
import cn.zclabs.panova.infrastructure.security.token.OAuthStateManager;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.api.enums.LoginDevice;
import cn.zclabs.panova.modules.system.controller.vo.oauth.SysOAuthAuthorizeVO;
import cn.zclabs.panova.modules.system.domain.setting.LoginIdentitySetting;
import cn.zclabs.panova.modules.system.domain.setting.OAuthLoginSetting;
import cn.zclabs.panova.modules.system.infrastructure.oauth.OAuthLoginRegistry;
import cn.zclabs.panova.plugins.oauth.login.api.OAuthLoginClient;
import cn.zclabs.panova.plugins.oauth.login.api.OAuthLoginException;
import cn.zclabs.panova.plugins.oauth.login.api.dto.OAuthAuthorizationDTO;
import cn.zclabs.panova.plugins.oauth.login.api.dto.OAuthUserProfileDTO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;

/**
 * 扫码登录和绑定共用的授权参数与授权码换取；平台配置是登录身份策略的字段，在系统设置中维护
 * <p>
 * 授权码换取不区分登录和绑定，只按签发 state 时记录的用途和发起人核对
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-29
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysOAuthLoginService {

    private final SysSettingValueService sysSettingValueService;

    private final OAuthLoginRegistry oauthLoginRegistry;

    private final OAuthStateManager oauthStateManager;

    /**
     * 登录页显示的扫码平台：设置中已开启且插件已启用
     *
     * @param loginDevice 登录端类型
     * @return {@link List} 按身份类型顺序排列的扫码平台
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    public List<IdentityType> listEnabledIdentityTypes(String loginDevice) {
        LoginDevice device = LoginDevice.ofOrDefault(loginDevice);
        LoginIdentitySetting setting = sysSettingValueService.getPlatformLoginIdentitySetting();
        return IdentityType.oauthTypes().stream()
            .filter(identityType -> identityType != IdentityType.WECHAT
                || device == LoginDevice.WEB || device == LoginDevice.MOBILE_APP || device == LoginDevice.MINI_PROGRAM)
            .filter(identityType -> isAvailable(identityType, setting.oauthLogin(identityType, device)))
            .toList();
    }

    /**
     * 为扫码登录签发一次性 state，生成平台授权页地址
     *
     * @param identityType 扫码平台身份类型
     * @param loginDevice  登录端类型
     * @return {@link SysOAuthAuthorizeVO} 授权参数
     * @throws BizException 平台未开启或配置不可用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    public SysOAuthAuthorizeVO authorizeLogin(IdentityType identityType, String loginDevice) {
        return authorize(identityType, OAuthPurpose.LOGIN, null, null, normalizeDevice(identityType, loginDevice));
    }

    /**
     * 为当前用户绑定平台账号签发一次性 state，state 与用户和登录会话绑定
     *
     * @param identityType 扫码平台身份类型
     * @param userId       发起绑定的用户 ID
     * @param sessionId    发起绑定的登录会话 ID
     * @param loginDevice  登录端类型
     * @return {@link SysOAuthAuthorizeVO} 授权参数
     * @throws BizException 平台未开启或配置不可用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    public SysOAuthAuthorizeVO authorizeBind(IdentityType identityType, Long userId, Long sessionId,
                                             String loginDevice) {
        return authorize(identityType, OAuthPurpose.BIND, userId, sessionId, normalizeDevice(identityType, loginDevice));
    }

    /**
     * 用平台回调带回的授权码换取扫码登录的平台账号
     *
     * @param identityType 扫码平台身份类型
     * @param code         授权码
     * @param state        平台回调带回的 state
     * @param loginDevice  登录端类型
     * @return {@link OAuthUserProfileDTO} 平台账号，标识已按身份规则规范化
     * @throws BizException state 无效、平台未开启或换取失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    public OAuthUserProfileDTO exchangeLogin(IdentityType identityType, String code, String state, String loginDevice) {
        SysIdentityService.assertOAuthType(identityType);
        LoginDevice device = normalizeDevice(identityType, loginDevice);
        requireState(state, new OAuthStateManager.IssuedState(identityType.oauthProvider(), OAuthPurpose.LOGIN,
            null, null, device.name()));
        return exchange(identityType, code, device);
    }

    /**
     * 用平台回调带回的授权码换取要绑定的平台账号，state 须由同一用户和登录会话签发
     *
     * @param identityType 扫码平台身份类型
     * @param code         授权码
     * @param state        平台回调带回的 state
     * @param userId       当前用户 ID
     * @param sessionId    当前登录会话 ID
     * @return {@link OAuthUserProfileDTO} 平台账号，标识已按身份规则规范化
     * @throws BizException state 无效、平台未开启或换取失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    public OAuthUserProfileDTO exchangeBind(IdentityType identityType, String code, String state, Long userId,
                                            Long sessionId) {
        // 1. 一次性消费 state，读取签发时记录的登录端
        SysIdentityService.assertOAuthType(identityType);
        OAuthStateManager.IssuedState issued = oauthStateManager.consume(state)
            .orElseThrow(() -> BizException.i18n("auth.oauth.state.invalid"));
        LoginDevice device = normalizeDevice(identityType, issued.loginDevice());

        // 2. 核对平台、绑定用途和发起绑定的用户及会话，再换取平台身份
        if (!matchesState(issued, new OAuthStateManager.IssuedState(identityType.oauthProvider(), OAuthPurpose.BIND,
            userId, sessionId, device.name()))) {
            throw BizException.i18n("auth.oauth.state.invalid");
        }
        return exchange(identityType, code, device);
    }

    /**
     * 签发一次性 state，生成平台授权页地址
     *
     * @param identityType 扫码平台身份类型
     * @param purpose      用途
     * @param userId       发起绑定的用户 ID，登录时为空
     * @param sessionId    发起绑定的登录会话 ID，登录时为空
     * @param device       登录端类型
     * @return {@link SysOAuthAuthorizeVO} 授权参数
     * @throws BizException 平台未开启或配置不可用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    private SysOAuthAuthorizeVO authorize(IdentityType identityType, OAuthPurpose purpose, Long userId, Long sessionId,
                                          LoginDevice device) {
        // 1. 校验平台及当前端的配置，取得对应客户端
        SysIdentityService.assertOAuthType(identityType);
        OAuthLoginSetting setting = requireEnabled(identityType, device);
        OAuthLoginClient client = enabledClient(identityType, setting, device);

        // 2. 签发记录用途和发起上下文的 state，生成该端的授权参数
        String state = oauthStateManager.issue(identityType.oauthProvider(), purpose, userId, sessionId, device.name());
        OAuthAuthorizationDTO authorization = client.authorize(state, setting.redirectUri());
        return SysOAuthAuthorizeVO.builder()
            .identityType(identityType)
            .state(state)
            .authorizeUrl(authorization.authorizeUrl())
            .loginDevice(device)
            .appId(authorization.appId())
            .scope(authorization.scope())
            .expiresInSeconds(OAuthStateManager.TTL.toSeconds())
            .build();
    }

    /**
     * 使用已核对的端类型换取平台身份
     *
     * @param identityType 身份类型
     * @param code         授权码
     * @param device       登录端类型
     * @return {@link OAuthUserProfileDTO} 规范化的平台身份
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    private OAuthUserProfileDTO exchange(IdentityType identityType, String code, LoginDevice device) {
        // 1. state 已核对，重新读取对应端的应用配置；授权期间平台被关闭时拒绝换码
        SysIdentityService.assertOAuthType(identityType);
        String provider = identityType.oauthProvider();
        OAuthLoginSetting setting = requireEnabled(identityType, device);
        OAuthLoginClient client = enabledClient(identityType, setting, device);

        // 2. 用授权码换取平台账号，平台返回的错误只记日志，不返回给用户
        OAuthUserProfileDTO profile;
        try {
            profile = client.exchange(code, setting.redirectUri());
        } catch (OAuthLoginException ex) {
            log.warn("扫码授权码换取平台账号失败, provider={}, loginDevice={}, reason={}",
                provider, device, ex.getMessage());
            throw BizException.i18n("auth.oauth.exchange.failed", SysIdentityService.typeName(identityType));
        }

        // 3. 平台标识按身份规则规范化，超过身份标识长度时同样视为换取失败
        String subject = identityType.normalize(profile.subject());
        if (subject == null) {
            log.warn("扫码平台账号标识不符合身份规则, provider={}, loginDevice={}", provider, device);
            throw BizException.i18n("auth.oauth.exchange.failed", SysIdentityService.typeName(identityType));
        }
        return new OAuthUserProfileDTO(subject, profile.displayName(), profile.extra());
    }

    /**
     * 取得已开启的平台配置
     *
     * @param identityType 扫码平台身份类型
     * @param device       登录端类型
     * @return {@link OAuthLoginSetting} 平台配置
     * @throws BizException 未开启或插件未启用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    private OAuthLoginSetting requireEnabled(IdentityType identityType, LoginDevice device) {
        OAuthLoginSetting setting = sysSettingValueService.getPlatformLoginIdentitySetting().oauthLogin(identityType, device);
        if (!isAvailable(identityType, setting)) {
            throw BizException.i18n("auth.oauth.unavailable", SysIdentityService.typeName(identityType));
        }
        return setting;
    }

    /**
     * 平台在设置中已开启且插件已启用，登录页列表和扫码流程使用同一条件判断
     *
     * @param identityType 扫码平台身份类型
     * @param setting      平台配置，未配置时为空
     * @return {@code boolean} 可以扫码登录时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    private boolean isAvailable(IdentityType identityType, OAuthLoginSetting setting) {
        return setting != null && setting.enabled() && oauthLoginRegistry.findDriver(identityType) != null;
    }

    /**
     * 取得已开启平台的客户端；配置不可用属于管理员要处理的问题，用户只看到平台暂不可用
     *
     * @param identityType 扫码平台身份类型
     * @param setting      已开启的平台配置
     * @param device       登录端类型
     * @return {@link OAuthLoginClient} 客户端
     * @throws BizException 密钥无法解密或配置不完整
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    private OAuthLoginClient enabledClient(IdentityType identityType, OAuthLoginSetting setting, LoginDevice device) {
        try {
            return oauthLoginRegistry.client(identityType, setting, device);
        } catch (BizException ex) {
            log.warn("扫码登录平台配置不可用, provider={}, reason={}", identityType.oauthProvider(), ex.getMessageKey());
            throw BizException.i18n("auth.oauth.unavailable", SysIdentityService.typeName(identityType));
        }
    }

    /**
     * 微信只接受网站、移动应用和小程序，未传时使用网站；其他平台保留原有默认规则
     *
     * @param identityType 身份类型
     * @param loginDevice  请求端类型
     * @return {@link LoginDevice} 规范化的端类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    private LoginDevice normalizeDevice(IdentityType identityType, String loginDevice) {
        if (identityType != IdentityType.WECHAT) {
            return LoginDevice.ofOrDefault(loginDevice);
        }
        LoginDevice device = loginDevice == null ? LoginDevice.WEB : LoginDevice.of(loginDevice);
        if (device != LoginDevice.WEB && device != LoginDevice.MOBILE_APP && device != LoginDevice.MINI_PROGRAM) {
            throw BizException.i18n("auth.oauth.device.invalid");
        }
        return device;
    }

    /**
     * 一次性消费并核对 state，失败时同样作废
     *
     * @param state    回调 state
     * @param expected 签发时应记录的上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    private void requireState(String state, OAuthStateManager.IssuedState expected) {
        if (oauthStateManager.consume(state).filter(issued -> matchesState(issued, expected)).isEmpty()) {
            throw BizException.i18n("auth.oauth.state.invalid");
        }
    }

    /**
     * 微信按端选择不同应用，须核对端类型；既有平台保留旧调用和不含端类型的 state
     *
     * @param issued   签发时记录的上下文
     * @param expected 本次请求要求的上下文
     * @return {@code boolean} 平台、用途、发起人及微信端类型均匹配时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    private boolean matchesState(OAuthStateManager.IssuedState issued, OAuthStateManager.IssuedState expected) {
        return Objects.equals(issued.provider(), expected.provider()) && issued.purpose() == expected.purpose()
            && Objects.equals(issued.userId(), expected.userId())
            && Objects.equals(issued.sessionId(), expected.sessionId())
            && (!Objects.equals(IdentityType.WECHAT.oauthProvider(), expected.provider())
            || Objects.equals(issued.loginDevice(), expected.loginDevice()));
    }

}
