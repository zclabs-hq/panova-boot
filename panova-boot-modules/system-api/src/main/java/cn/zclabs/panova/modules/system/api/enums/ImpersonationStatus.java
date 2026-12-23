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
 * 代入会话状态，仅允许从 ACTIVE 进入一种结束状态
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-21
 */
@Getter
@ContractEnum(dict = true)
public enum ImpersonationStatus {

    /**
     * 已退出：管理员主动调用退出接口后的状态，退出原因记为 {@code LOGOUT}
     */
    ENDED(0, "LOGOUT"),

    /**
     * 进行中：发起代入后的默认状态，每次请求都会更新当前代入记录；进行中不写退出原因
     */
    ACTIVE(1, null),

    /**
     * 已过期：代入令牌超过有效期后，由定时任务或下次发起代入时写入，退出原因记为 {@code EXPIRED}
     */
    EXPIRED(2, "EXPIRED"),

    /**
     * 已强制结束：平台管理员在审计页强制结束进行中的代入后写入，退出原因记为 {@code FORCE_REVOKED}
     */
    FORCE_REVOKED(3, "FORCE_REVOKED");

    /**
     * 持久化的状态数值
     */
    private final int code;

    /**
     * 终结原因，随状态一并写入 {@code end_reason} 列；{@link #ACTIVE} 没有终结原因，取值为 {@code null}
     */
    private final String endReason;

    /**
     * 初始化枚举值
     *
     * @param code      持久化值
     * @param endReason 终结原因
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    ImpersonationStatus(int code, String endReason) {
        this.code = code;
        this.endReason = endReason;
    }

    /**
     * 判断给定值是否匹配当前状态
     *
     * @param status 状态值
     * @return {@code boolean} true 表示匹配
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    public boolean matches(Integer status) {
        return Objects.equals(this.code, status);
    }
}
