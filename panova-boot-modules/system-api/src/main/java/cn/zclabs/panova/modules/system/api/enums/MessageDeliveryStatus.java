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

import java.util.List;

/**
 * 投递状态
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@ContractEnum(dict = true)
public enum MessageDeliveryStatus {

    /**
     * 内容已准备，等待发送
     */
    PENDING,

    /**
     * 正在调用渠道
     */
    SENDING,

    /**
     * 站内信已写入收件箱；邮件、短信表示渠道已受理
     */
    SUCCEEDED,

    /**
     * 准备失败，或发送 3 次仍失败
     */
    FAILED,

    /**
     * 已取消
     */
    CANCELED,

    /**
     * 缺少地址等原因未发送
     */
    SKIPPED;

    /**
     * 需要人工关注的状态：失败和未发送，投递明细“只看异常”按此筛选
     */
    public static final List<MessageDeliveryStatus> ABNORMAL = List.of(FAILED, SKIPPED);
}
