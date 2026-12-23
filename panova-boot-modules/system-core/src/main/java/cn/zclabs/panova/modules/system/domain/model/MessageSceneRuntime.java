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

import java.util.List;
import java.util.Optional;

/**
 * 发送、提醒和投递时使用的场景状态；只包含启用状态和渠道，不含配置页需要的规则与选项
 *
 * @param enabled  场景是否实际启用；平台停用时租户也视为停用
 * @param channels 已开启的渠道及其发送状态，顺序与配置一致
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
public record MessageSceneRuntime(boolean enabled, List<MessageSceneChannelState> channels) {

    /**
     * 渠道列表复制为不可变列表
     *
     * @param enabled  场景是否实际启用
     * @param channels 已开启的渠道
     */
    public MessageSceneRuntime {
        channels = List.copyOf(channels);
    }

    /**
     * 当前能发送的渠道：场景已启用，渠道已开启，绑定的账号也可用；顺序与已开启的渠道一致
     *
     * @return {@link List} 渠道；场景停用时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public List<MessageChannel> usableChannels() {
        if (!enabled) {
            return List.of();
        }
        return channels.stream().filter(MessageSceneChannelState::available).map(MessageSceneChannelState::channel)
            .toList();
    }

    /**
     * 查找场景中开启的某个渠道
     *
     * @param channel 渠道
     * @return {@link Optional} 渠道状态；场景没有开启该渠道时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public Optional<MessageSceneChannelState> findChannel(MessageChannel channel) {
        return channels.stream().filter(state -> state.channel() == channel).findFirst();
    }
}
