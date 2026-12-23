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
 * 即时通讯消息的内容格式
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
public enum MessageContentFormat {

    /**
     * 纯文本
     */
    TEXT,

    /**
     * Markdown 文本
     */
    MARKDOWN,

    /**
     * 交互式或结构化卡片
     */
    CARD
}
