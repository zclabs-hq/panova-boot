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
 * 组织类型枚举：1-集团/母公司 2-子公司 3-分公司
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@ContractEnum(dict = true)
public enum OrgType {

    /**
     * 集团/母公司（type = 1）
     */
    GROUP(1),

    /**
     * 子公司（type = 2）
     */
    SUBSIDIARY(2),

    /**
     * 分公司（type = 3）
     */
    BRANCH(3);

    /**
     * 组织类型的存储值
     */
    private final int code;

    /**
     * 初始化枚举值
     *
     * @param code 持久化值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    OrgType(int code) {
        this.code = code;
    }

    /**
     * 根据类型值获取枚举实例
     *
     * @param code 类型值
     * @return {@link OrgType} 枚举实例；不存在返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public static OrgType of(Integer code) {
        if (code == null) {
            return null;
        }
        return Arrays.stream(values()).filter(type -> type.code == code).findFirst().orElse(null);
    }

    /**
     * 判断给定值是否匹配当前类型
     *
     * @param type 组织类型值
     * @return {@code boolean} true 表示匹配
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public boolean matches(Integer type) {
        return Objects.equals(this.code, type);
    }

    /**
     * 判断当前类型作为父级时，给定子类型是否符合层级约束（子类型 = 父类型 + 1）
     *
     * @param childType 子组织类型值
     * @return {@code boolean} true 表示子类型合法
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public boolean isValidParentFor(Integer childType) {
        return Objects.equals(this.code + 1, childType);
    }
}
