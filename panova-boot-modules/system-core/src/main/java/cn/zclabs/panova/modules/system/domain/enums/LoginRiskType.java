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

package cn.zclabs.panova.modules.system.domain.enums;

/**
 * 异常登录预警命中的风险类型，消息里按接收人语言翻译为 {@link #KEY_PREFIX} 下的文案
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
public enum LoginRiskType {

    /**
     * 在近期没有登录过的城市登录
     */
    NEW_REGION,

    /**
     * 使用近期没有用过的设备登录
     */
    NEW_DEVICE,

    /**
     * 城市和设备都是近期没有出现过的
     */
    NEW_REGION_AND_DEVICE;

    /**
     * 风险类型名称的 i18n 键前缀
     */
    public static final String KEY_PREFIX = "security.login.unusual.risk-type";

    /**
     * 按命中情况得到风险类型
     *
     * @param newRegion 是否命中新城市
     * @param newDevice 是否命中新设备
     * @return {@link LoginRiskType} 风险类型；两者都未命中时不应调用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public static LoginRiskType of(boolean newRegion, boolean newDevice) {
        if (newRegion && newDevice) {
            return NEW_REGION_AND_DEVICE;
        }
        return newRegion ? NEW_REGION : NEW_DEVICE;
    }
}
