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

package cn.zclabs.panova.plugins.message.channel.api.enums;

import cn.zclabs.panova.common.enums.ContractEnum;

/**
 * 渠道配置项的取值类型，决定前端输入控件和服务端解析方式
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
@ContractEnum
public enum MessageChannelFieldType {

    /**
     * 文本
     */
    TEXT,

    /**
     * 整数
     */
    NUMBER,

    /**
     * true 或 false
     */
    BOOLEAN,

    /**
     * 从驱动声明的选项中选择一个
     */
    SELECT
}
