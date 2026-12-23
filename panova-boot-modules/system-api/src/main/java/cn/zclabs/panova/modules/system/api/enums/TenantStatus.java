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

import java.util.Arrays;
import java.util.Objects;

/**
 * 租户生命周期枚举：1-启用 0-禁用 2-归档
 * <p>
 * DISABLED 禁止登录、切换进入租户并拒绝新增写入；ARCHIVED 仅保留审计和历史查询
 * 归档租户的关联数据清理与归档策略尚未定稿，当前版本不做数据处置
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Getter
@ContractEnum(dict = true)
public enum TenantStatus {

    /**
     * 禁用：禁止登录/切换进入租户并拒绝新增写入
     */
    DISABLED(0),

    /**
     * 启用：可登录、可切换进入、可写入
     */
    ACTIVE(1),

    /**
     * 归档：仅保留审计和历史查询，禁止任何业务写入
     */
    ARCHIVED(2);

    /**
     * 租户状态的存储值
     */
    private final int code;

    /**
     * 初始化枚举值
     *
     * @param code 持久化值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    TenantStatus(int code) {
        this.code = code;
    }

    /**
     * 根据状态值获取枚举实例
     *
     * @param code 状态值
     * @return {@link TenantStatus} 枚举实例；不存在返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public static TenantStatus of(Integer code) {
        if (code == null) {
            return null;
        }
        return Arrays.stream(values()).filter(s -> s.code == code).findFirst().orElse(null);
    }

    /**
     * 判断给定值是否匹配当前状态
     *
     * @param status 状态值
     * @return {@code boolean} true 表示匹配
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public boolean matches(Integer status) {
        return Objects.equals(this.code, status);
    }
}
