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

/**
 * 一条接收人规则没有产生结果的原因，消息中心据此记录跳过说明
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
public enum ReceiverRuleSkip {

    /**
     * 引用的角色、岗位、部门或组织已失效
     */
    REFERENCE_INVALID,

    /**
     * 规则依赖的人员基准没有传入
     */
    BASE_EMPTY,

    /**
     * 角色、岗位限定了范围，但缺少范围参照
     */
    RANGE_MISSING,

    /**
     * 规则类型不按内部用户计算
     */
    UNSUPPORTED
}
