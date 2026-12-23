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

/**
 * 用户性别，数据库与接口保存整数值
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@ContractEnum(dict = true)
public enum UserGender {

    /**
     * 未知
     */
    UNKNOWN(0),

    /**
     * 男
     */
    MALE(1),

    /**
     * 女
     */
    FEMALE(2);

    /**
     * 保存的整数值
     */
    private final int code;

    /**
     * 登记性别取值
     *
     * @param code 保存的整数值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    UserGender(int code) {
        this.code = code;
    }
}
