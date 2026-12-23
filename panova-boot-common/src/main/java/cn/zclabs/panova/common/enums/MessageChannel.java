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
 * 消息送达渠道；站内信直接写本库；邮件、短信及企业 IM 渠道由 {@code message-channel-*} 插件按账号发送
 * <p>
 * 新增渠道时需要同时调整本枚举、相关表的 CHECK 约束，并提供对应插件
 * 渠道插件用 {@code MessageChannelDriver#channelType()} 声明自己的渠道
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
@ContractEnum(dict = true)
public enum MessageChannel {

    /**
     * 站内信，只发给内部用户
     */
    IN_APP,

    /**
     * 邮件，发给用户邮箱或外部邮箱
     */
    EMAIL,

    /**
     * 短信，发给用户手机号或外部手机号
     */
    SMS,

    /**
     * 企业微信，支持群机器人和企业自建应用消息
     */
    WECOM,

    /**
     * 飞书，支持群机器人和企业自建应用消息
     */
    FEISHU,

    /**
     * 钉钉，支持群机器人和企业内部应用工作通知
     */
    DINGTALK;

    /**
     * 是否需要渠道账号；站内信不需要
     *
     * @return {@code boolean} true 表示发送前须绑定 {@code sys_message_channel} 账号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    public boolean requiresAccount() {
        return this != IN_APP;
    }

    /**
     * 是否可以发给外部联系人或固定外部地址；外部联系人只能接收邮件和短信
     *
     * @return {@code boolean} true 表示可以投递到外部地址
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    public boolean supportsExternalAddress() {
        return this == EMAIL || this == SMS;
    }

    /**
     * 是否为即时通讯消息渠道（企业微信、飞书、钉钉）
     *
     * @return {@code boolean} true 表示即时通讯渠道
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public boolean isInstantMessaging() {
        return this == WECOM || this == FEISHU || this == DINGTALK;
    }
}
