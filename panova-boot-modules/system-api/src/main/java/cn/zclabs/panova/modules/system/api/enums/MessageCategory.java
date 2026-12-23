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

package cn.zclabs.panova.modules.system.api.enums;

import cn.zclabs.panova.common.enums.ContractEnum;

/**
 * 消息场景分类，固定枚举，展示名称走 i18n
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@ContractEnum(dict = true)
public enum MessageCategory {

    /**
     * 业务通知，默认发送
     */
    BUSINESS,

    /**
     * 系统通知，例如任务失败、系统维护
     */
    SYSTEM,

    /**
     * 安全通知，例如异地登录、密码修改；不允许关闭，平台和租户都不能停用或清空渠道
     */
    SECURITY,

    /**
     * 营销通知，必须支持退订；接收偏好功能实现前不允许注册该分类的场景
     */
    MARKETING;

    /**
     * 是否允许停用该分类的场景
     *
     * @return {@code boolean} SECURITY 返回 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public boolean canDisable() {
        return this != SECURITY;
    }
}
