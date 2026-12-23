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

package cn.zclabs.panova.modules.system.domain.valueobject;


import cn.zclabs.panova.common.enums.MessageChannel;

import java.io.Serial;
import java.io.Serializable;

/**
 * 场景开启的一个渠道及绑定的账号
 *
 * @param channel     渠道
 * @param channelCode 渠道账号编码；站内信为空，邮件为空时发送前取该类型的默认账号，短信必填
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
public record MessageSceneChannel(MessageChannel channel, String channelCode) implements Serializable {

    @Serial
    private static final long serialVersionUID = 6202943125413927998L;
}
