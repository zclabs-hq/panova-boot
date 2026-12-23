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

/**
 * 导入内容的范围，决定从哪里发起导入、提交时是否带单据 ID
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-19
 */
@ContractEnum
public enum ImportScope {

    /**
     * 列表，不针对某一张单据，从列表工具栏发起，例如导入一批订单
     */
    LIST,

    /**
     * 单据，针对某一张单据，从单据行操作或详情发起，提交时带单据 ID
     */
    RECORD
}
