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

package cn.zclabs.panova.plugins.file.storage.api.enums;

import cn.zclabs.panova.common.enums.ContractEnum;

/**
 * 存储配置项的取值类型，决定前端输入控件和服务端解析方式
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-01
 */
@ContractEnum
public enum FileStorageFieldType {

    /**
     * 文本
     */
    TEXT,

    /**
     * http 或 https 地址
     */
    URL,

    /**
     * true 或 false
     */
    BOOLEAN
}
