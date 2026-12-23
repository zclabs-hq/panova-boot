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

package cn.zclabs.panova.modules.system.controller.vo.message;

import cn.zclabs.panova.common.enums.MessageChannel;
import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;

/**
 * 场景开启的渠道
 *
 * @param channel     渠道
 * @param channelCode 绑定的账号编码，未绑定时为空
 * @param available   当前是否可用；平台已关闭该渠道或账号停用、删除时为 false
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Schema(title = "场景开启的渠道")
public record SysMessageSceneChannelVO(
    @Schema(title = "渠道", example = "EMAIL") MessageChannel channel,
    @Schema(title = "账号编码", example = "smtp-main") String channelCode,
    @Schema(title = "是否可用") boolean available) implements Serializable {

    @Serial
    private static final long serialVersionUID = 6604211873390245517L;

}
