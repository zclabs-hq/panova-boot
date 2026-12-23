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

package cn.zclabs.panova.modules.system.domain.setting;

import cn.zclabs.panova.modules.system.api.enums.LoginDevice;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 会话有效期只在浏览器端区分是否记住登录，未记住时不超过记住登录的时长
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-22
 */
class LoginSessionSettingTest {

    @Test
    void webSessionUsesRetentionOnlyWhenRemembered() {
        LoginSessionSetting setting = LoginSessionSetting.defaultSetting();

        assertEquals(Duration.ofMinutes(10080), setting.sessionTtl(LoginDevice.WEB, true));
        assertEquals(Duration.ofMinutes(1440), setting.sessionTtl(LoginDevice.WEB, false));
    }

    @Test
    void otherDevicesIgnoreRememberMe() {
        LoginSessionSetting setting = LoginSessionSetting.defaultSetting();

        assertEquals(setting.retentionTtl(LoginDevice.MOBILE_APP), setting.sessionTtl(LoginDevice.MOBILE_APP, false));
        assertEquals(setting.retentionTtl(LoginDevice.PDA_APP), setting.sessionTtl(LoginDevice.PDA_APP, false));
    }

    @Test
    void unrememberedWebSessionNeverOutlivesRememberedOne() {
        LoginSessionSetting setting = new LoginSessionSetting(5, 120, 1440, 1, 43200, 1, 43200, 1, 10080);

        assertEquals(Duration.ofMinutes(120), setting.sessionTtl(LoginDevice.WEB, false));
        assertEquals(Duration.ofMinutes(43200), setting.maxRetentionTtl());
    }
}
