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
 * 角色授权用户来源枚举：1-手动分配 2-岗位继承
 * <p>
 * 用于角色授权用户列表的数据字典定义，接口仅返回 code，由前端按字典渲染文案以支持国际化
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
@ContractEnum(dict = true)
public enum RoleUserSourceType {

    /**
     * 手动分配（sourceType = 1）：通过 sys_user_role 直接绑定
     */
    MANUAL(1),

    /**
     * 岗位继承（sourceType = 2）：通过 sys_user_position + sys_position_role 间接获得
     */
    POSITION(2);

    /**
     * 用户角色来源的存储值
     */
    private final int code;

    /**
     * 初始化枚举值
     *
     * @param code 持久化值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    RoleUserSourceType(int code) {
        this.code = code;
    }

    /**
     * 根据类型值获取枚举实例
     *
     * @param code 类型值
     * @return {@link RoleUserSourceType} 枚举实例；不存在返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public static RoleUserSourceType of(Integer code) {
        if (code == null) {
            return null;
        }
        return Arrays.stream(values()).filter(type -> type.code == code).findFirst().orElse(null);
    }

    /**
     * 判断给定值是否匹配当前类型
     *
     * @param type 来源类型值
     * @return {@code boolean} true 表示匹配
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public boolean matches(Integer type) {
        return Objects.equals(this.code, type);
    }
}
