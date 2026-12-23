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

package cn.zclabs.panova.modules.system.domain.event;

import cn.zclabs.panova.common.event.BaseDomainEvent;
import lombok.Getter;

/**
 * 当前登录租户切换事件
 * <p>
 * 用户在同一次登录中切换租户成功后发布；监听方按令牌只处理这一次登录，如关闭旧租户的站内信推送连接
 * 该事件只用于从一个租户切换到另一个租户，不能用于平台身份与租户身份之间切换
 * <p>
 * {@code switch-tenant} 接口在切换成功后发布此事件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Getter
public class TenantSwitchedEvent extends BaseDomainEvent {

    /**
     * 当前登录令牌，用于只处理这一次登录，不影响该用户的其他登录
     */
    private final String tokenValue;

    /**
     * 创建当前登录租户切换事件
     *
     * @param tokenValue 当前 token 值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public TenantSwitchedEvent(String tokenValue) {
        super();
        this.tokenValue = tokenValue;
    }
}
