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

import java.util.Set;

/**
 * 消息状态
 * <p>
 * 未到发送时间为 SCHEDULED，到点或立即发送为 PENDING；后台领取后为 PREPARING，
 * 准备完成后有投递在发送时为 PROCESSING，全部结束后按各投递结果汇总
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@ContractEnum(dict = true)
public enum MessageStatus {

    /**
     * 等待计划发送时间，可以取消
     */
    SCHEDULED,

    /**
     * 等待后台准备
     */
    PENDING,

    /**
     * 正在展开接收人、渲染内容
     */
    PREPARING,

    /**
     * 已准备，仍有投递在发送
     */
    PROCESSING,

    /**
     * 全部投递成功，或成功与跳过并存
     */
    COMPLETED,

    /**
     * 部分投递失败
     */
    PARTIAL_FAILED,

    /**
     * 整条消息准备失败，或全部投递失败
     */
    FAILED,

    /**
     * 到点前被取消
     */
    CANCELED;

    /**
     * 还没开始准备、可以取消的状态
     */
    public static final Set<MessageStatus> CANCELABLE = Set.of(SCHEDULED, PENDING);
}
