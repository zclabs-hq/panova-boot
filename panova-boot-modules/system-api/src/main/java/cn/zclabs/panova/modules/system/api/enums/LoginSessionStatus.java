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
 * 登录会话生命周期状态
 * <p>
 * 登录后为 {@link #ACTIVE}；进入 {@link #REVOKED} 或 {@link #EXPIRED} 任一结束状态后，都不能重新变为 {@link #ACTIVE}
 * 检测到刷新令牌被重复使用时同样写入 {@link #REVOKED}，原因记为 {@link LoginSessionRevokeReason#REUSE_DETECTED}
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-21
 */
@Getter
@ContractEnum(dict = true)
public enum LoginSessionStatus {

    /**
     * 已吊销：用户主动退出、管理员撤销、同端达到上限并顶替、检测到刷新令牌复用时进入此状态
     * 切换租户仍保持 {@link #ACTIVE}；重新登录不会每次都吊销，只在该端会话数触顶并顶替旧会话时写入
     */
    REVOKED(0),

    /**
     * 活跃：登录后的默认状态，访问令牌和刷新令牌都可使用
     */
    ACTIVE(1),

    /**
     * 已过期：刷新令牌到期且没有续期
     */
    EXPIRED(2);

    /**
     * 登录会话状态的存储值
     */
    private final int code;

    /**
     * 初始化枚举值
     *
     * @param code 持久化值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    LoginSessionStatus(int code) {
        this.code = code;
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
