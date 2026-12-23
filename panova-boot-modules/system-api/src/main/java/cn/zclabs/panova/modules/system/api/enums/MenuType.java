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
 * 菜单类型枚举：0-目录(M) 1-菜单(C) 2-按钮(F)
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
@ContractEnum(dict = true)
public enum MenuType {

    /**
     * 目录（type = 0）
     */
    DIRECTORY(0),

    /**
     * 菜单（type = 1）
     */
    MENU(1),

    /**
     * 按钮（type = 2）
     */
    BUTTON(2);

    /**
     * 菜单节点类型的存储值
     */
    private final int code;

    /**
     * 初始化枚举值
     *
     * @param code 持久化值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    MenuType(int code) {
        this.code = code;
    }

    /**
     * 判断给定值是否匹配当前类型
     *
     * @param type 菜单类型值
     * @return {@code boolean} true 表示匹配
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public boolean matches(Integer type) {
        return Objects.equals(this.code, type);
    }
}
