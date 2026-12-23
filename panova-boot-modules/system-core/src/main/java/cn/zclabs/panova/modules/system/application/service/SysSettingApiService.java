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

import cn.zclabs.panova.modules.system.api.setting.SysSettingApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 系统设置的跨模块入口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-19
 */
@Service
@RequiredArgsConstructor
public class SysSettingApiService implements SysSettingApi {

    private final SysSettingValueService settingValues;

    @Override
    public <T extends Record> T getPlatformSetting(String key, Class<T> type) {
        return settingValues.getPlatformSetting(key, type);
    }
}
