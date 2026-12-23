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

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Builder;

/**
 * 通用回收站策略：配置可恢复记录的保留天数，0 表示永久保留不自动物理清理
 *
 * @param retentionDays 回收站保留天数（0 表示永久保留，最大 3650 天）
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Builder
public record RecycleBinSetting(
    @Min(value = 0, message = "{system.setting.recycle-bin.validation.retention-days.range}")
    @Max(value = 3650, message = "{system.setting.recycle-bin.validation.retention-days.range}")
    int retentionDays
) {

    /**
     * 设置注册键
     */
    public static final String SETTING_KEY = "system.recycle_bin_policy";

    /**
     * 提供默认回收站策略，默认保留 30 天
     *
     * @return {@link RecycleBinSetting} 默认回收站策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public static RecycleBinSetting defaultSetting() {
        return RecycleBinSetting.builder()
            .retentionDays(30)
            .build();
    }
}
