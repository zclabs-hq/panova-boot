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

/**
 * 消息渠道账号的投递模式，用于区分直达个人成员还是发送到群机器人
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
public enum MessageChannelDeliveryMode {

    /**
     * 企业应用消息，按内部用户已绑定的平台身份直达个人
     */
    APP,

    /**
     * 群机器人 Webhook，向配置的群聊发送汇总消息
     */
    BOT
}
