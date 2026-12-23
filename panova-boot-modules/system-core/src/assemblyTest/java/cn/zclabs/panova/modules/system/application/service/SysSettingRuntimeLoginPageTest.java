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

import cn.zclabs.panova.modules.system.controller.vo.setting.SysSettingCopyrightVO;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysSettingLoginPageVO;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.domain.setting.LoginIdentitySetting;
import cn.zclabs.panova.modules.system.domain.setting.OAuthLoginSetting;
import cn.zclabs.panova.modules.system.infrastructure.capability.CapabilityRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 登录页配置接口返回平台版权、已开启的登录身份类型和“记住我”开关，账号始终可用，扫码平台排在最后
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
class SysSettingRuntimeLoginPageTest {

    /** 平台版权展示结果 */
    private static final SysSettingCopyrightVO COPYRIGHT = new SysSettingCopyrightVO(true, "© {year} Panova");

    @Test
    void defaultPolicyOnlyReturnsAccountAndAllowsRememberMe() {
        SysSettingLoginPageVO page = loginPage(LoginIdentitySetting.defaultSetting());

        assertEquals(COPYRIGHT, page.copyright());
        assertEquals(List.of(IdentityType.ACCOUNT), page.identityTypes());
        assertTrue(page.rememberMeEnabled());
    }

    @Test
    void enabledCodeLoginsFollowAccount() {
        SysSettingLoginPageVO page = loginPage(policy(true, true, false));

        assertEquals(List.of(IdentityType.ACCOUNT, IdentityType.EMAIL, IdentityType.PHONE), page.identityTypes());
        assertFalse(page.rememberMeEnabled());
    }

    @Test
    void enabledScanPlatformsFollowFormMethods() {
        SysSettingLoginPageVO page = loginPage(policy(false, true, true),
            List.of(IdentityType.FEISHU, IdentityType.DINGTALK));

        assertEquals(List.of(IdentityType.ACCOUNT, IdentityType.PHONE, IdentityType.FEISHU, IdentityType.DINGTALK),
            page.identityTypes());
    }

    private static SysSettingLoginPageVO loginPage(LoginIdentitySetting loginIdentity) {
        return loginPage(loginIdentity, List.of());
    }

    private static SysSettingLoginPageVO loginPage(LoginIdentitySetting loginIdentity, List<IdentityType> oauthTypes) {
        SysSettingValueService settings = mock(SysSettingValueService.class);
        when(settings.getPlatformCopyright()).thenReturn(COPYRIGHT);
        when(settings.getPlatformLoginIdentitySetting()).thenReturn(loginIdentity);
        SysOAuthLoginService sysOAuthLoginService = mock(SysOAuthLoginService.class);
        when(sysOAuthLoginService.listEnabledIdentityTypes(null)).thenReturn(oauthTypes);
        return new SysSettingRuntimeService(mock(CapabilityRegistry.class), sysOAuthLoginService, settings)
            .getLoginPage(null);
    }

    private static LoginIdentitySetting policy(boolean email, boolean phone, boolean rememberMe) {
        return new LoginIdentitySetting(email, phone, rememberMe, OAuthLoginSetting.defaultSetting(),
            OAuthLoginSetting.defaultSetting(), OAuthLoginSetting.defaultSetting(), null, true);
    }
}
