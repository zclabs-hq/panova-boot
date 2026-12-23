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

package cn.zclabs.panova.common.enums;

/**
 * 按级查询直属上级的结果类型，供逐级审批区分“找到”“已到顶”“汇报关系有循环”
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
public enum LeaderState {

    /**
     * 找到这一级的上级
     */
    FOUND,

    /**
     * 再往上没有上级
     */
    TOP,

    /**
     * 这一级的上级都已在更低的层级出现过，汇报关系在这一级闭合；更高的层级按已到顶处理
     */
    CYCLE
}
