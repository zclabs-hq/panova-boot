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
 * 邮箱、手机号在个人中心和用户管理中显示的状态，由登录身份和用户联系方式推导，不单独保存
 * <p>
 * 有已验证的身份记录为已验证；没有身份记录但用户资料里有值为未验证，通常是管理员录入、等待用户验证；两处都没有为未绑定
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-07
 */
@ContractEnum(dict = true)
public enum IdentityStatus {

    /**
     * 已验证，可以用于登录
     */
    VERIFIED,

    /**
     * 未验证，只是联系方式，不能用于登录
     */
    UNVERIFIED,

    /**
     * 未绑定
     */
    UNBOUND
}
