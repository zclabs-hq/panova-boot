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
import lombok.Getter;

import java.util.Objects;

/**
 * 租户邀请状态：PENDING 等待被邀请人处理，其余为终态
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
@Getter
@ContractEnum(dict = true)
public enum TenantInvitationStatus {

    /**
     * 待处理：邀请已发出，等待被邀请人接受或拒绝
     */
    PENDING(0),

    /**
     * 已接受：被邀请人已同意，成员关系已建立
     */
    ACCEPTED(1),

    /**
     * 已拒绝：被邀请人主动拒绝
     */
    REJECTED(2),

    /**
     * 已撤销：邀请方在处理前撤销
     */
    CANCELED(3),

    /**
     * 已过期：超过有效期仍未处理
     */
    EXPIRED(4);

    /**
     * 邀请状态的存储值
     */
    private final int code;

    /**
     * 登记邀请状态的整数协议值
     *
     * @param code 持久化值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    TenantInvitationStatus(int code) {
        this.code = code;
    }

    /**
     * 判断给定值是否匹配当前状态
     *
     * @param status 状态值
     * @return {@code boolean} true 表示匹配
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    public boolean matches(Integer status) {
        return Objects.equals(this.code, status);
    }
}
