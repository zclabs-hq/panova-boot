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

package cn.zclabs.panova.modules.system.domain.model;

import cn.zclabs.panova.common.enums.MessageChannel;

/**
 * 场景中一个已开启渠道在当前工作区的发送状态
 *
 * @param channel     渠道
 * @param channelCode 绑定的账号编码，未指定时为空
 * @param available   能否发送：平台仍开放该渠道，且绑定的账号存在并启用
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
public record MessageSceneChannelState(MessageChannel channel, String channelCode, boolean available) {
}
