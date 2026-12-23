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
 * 设置中心代码级分类，用于导航与字段访问配置分区
 * <p>
 * 分类名称由前端展示字典按分类编码解析，代码只保留稳定编码
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Getter
@ContractEnum
public enum SettingGroupType {

    /**
     * 外观与品牌
     */
    APPEARANCE("appearance"),

    /**
     * 安全策略
     */
    SECURITY("security"),

    /**
     * 功能策略
     */
    FEATURE("feature");

    /**
     * 设置分组的稳定编码
     */
    private final String code;

    /**
     * 初始化枚举值
     *
     * @param code 业务编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    SettingGroupType(String code) {
        this.code = code;
    }

}
