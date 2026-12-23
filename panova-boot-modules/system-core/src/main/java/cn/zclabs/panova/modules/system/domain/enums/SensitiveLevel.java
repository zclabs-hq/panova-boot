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

package cn.zclabs.panova.modules.system.domain.enums;

import lombok.Getter;

/**
 * 设置项敏感等级：0-普通 1-安全相关
 * <p>
 * 安全相关配置在读取失败、缺失或非法时必须按拒绝处理；普通配置可按默认值或空配置处理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
public enum SensitiveLevel {

    /**
     * 普通：缺失/非法时回退默认值
     */
    NORMAL(0),

    /**
     * 安全相关：配置缺失或内容不合法时直接拒绝当前操作
     */
    SECURITY(1);

    /**
     * 敏感等级的存储值
     */
    private final int code;

    /**
     * 初始化枚举值
     *
     * @param code 持久化值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    SensitiveLevel(int code) {
        this.code = code;
    }
}
