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

package cn.zclabs.panova.common.enums;

import lombok.Getter;

import java.util.Objects;

/**
 * 通用启用/禁用状态枚举：0-禁用 1-启用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
@Getter
@ContractEnum(dict = true)
public enum CommonStatus {

    /**
     * 禁用（status = 0）
     */
    DISABLED(0),

    /**
     * 启用（status = 1）
     */
    ENABLED(1);

    /**
     * 数据库中的启用状态值，0 为禁用，1 为启用
     */
    private final int code;

    /**
     * 登记启用状态的整数协议值
     *
     * @param code 启用状态的整数协议值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    CommonStatus(int code) {
        this.code = code;
    }

    /**
     * 判断给定值是否匹配当前状态
     *
     * @param status 状态值
     * @return {@code boolean} true 表示匹配
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public boolean matches(Integer status) {
        return Objects.equals(this.code, status);
    }

    /**
     * 返回相反的状态；停用或启用节点时据此找出需要一并处理的下级
     *
     * @return {@link CommonStatus} 启用返回停用，停用返回启用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public CommonStatus opposite() {
        return this == ENABLED ? DISABLED : ENABLED;
    }

    /**
     * 判断状态值是否为启用或禁用
     *
     * @param status 状态值
     * @return {@code boolean} 值为 0 或 1 时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static boolean isValid(Integer status) {
        return DISABLED.matches(status) || ENABLED.matches(status);
    }

    /**
     * 判断状态值是否超出启用、禁用范围
     *
     * @param status 状态值
     * @return {@code boolean} 空值或非 0/1 时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static boolean isInvalid(Integer status) {
        return !isValid(status);
    }
}
