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

package cn.zclabs.panova.plugins.log.storage.api.enums;

import cn.zclabs.panova.common.enums.ContractEnum;

/**
 * 数据变更种类，对应 log_data_change.change_kind；由数据库触发器写入，取值与 TG_OP 一致
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@ContractEnum(dict = true)
public enum LogChangeKind {

    /**
     * 新增
     */
    INSERT,

    /**
     * 修改
     */
    UPDATE,

    /**
     * 删除
     */
    DELETE
}
