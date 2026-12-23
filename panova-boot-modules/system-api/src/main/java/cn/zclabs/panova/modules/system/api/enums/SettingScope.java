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
import org.apache.commons.lang3.ObjectUtils;

import java.util.Arrays;
import java.util.Objects;

/**
 * 设置取值归属：0-平台 1-租户，对应 {@code sys_setting_value.scope_type}
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Getter
@ContractEnum
public enum SettingScope {

    /**
     * 平台取值：scope_type=0, scope_id=0
     */
    PLATFORM(0),

    /**
     * 租户取值：scope_type=1, scope_id=tenant_id
     */
    TENANT(1);

    /**
     * 设置作用范围的存储值
     */
    private final int code;

    /**
     * 初始化枚举值
     *
     * @param code 持久化值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    SettingScope(int code) {
        this.code = code;
    }

    /**
     * 根据值获取枚举实例
     *
     * @param code 数值
     * @return {@link SettingScope} 枚举实例；不存在返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public static SettingScope of(Integer code) {
        if (ObjectUtils.isEmpty(code)) {
            return null;
        }
        return Arrays.stream(values()).filter(s -> s.code == code).findFirst().orElse(null);
    }

    /**
     * 判断给定值是否匹配
     *
     * @param scope 归属数值
     * @return {@code boolean} true 表示匹配
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public boolean matches(Integer scope) {
        return Objects.equals(this.code, scope);
    }
}
