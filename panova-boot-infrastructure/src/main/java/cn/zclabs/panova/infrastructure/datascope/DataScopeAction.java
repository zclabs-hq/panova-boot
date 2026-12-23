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

package cn.zclabs.panova.infrastructure.datascope;

import cn.zclabs.panova.common.enums.ContractEnum;

/**
 * 选择当前用户在数据资源上的 READ 或 WRITE 授权规则
 * <p>
 * 普通查询及写入语句中的读取部分使用 READ，UPDATE、DELETE 的目标表使用 WRITE
 * 写入前归属校验和提交前复查也使用 WRITE，复查计数虽然是 SELECT，仍须按写权限判断
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@ContractEnum
public enum DataScopeAction {

    /**
     * 读取规则，用于普通查询、JOIN、子查询以及 INSERT SELECT 的读取部分
     */
    READ,

    /**
     * 写入规则，用于更新、删除目标表，以及归属预校验和写入后的复查
     */
    WRITE
}
