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

package cn.zclabs.panova.plugins.message.channel.api;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.core.PluginDriver;
import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.plugins.message.channel.api.dto.MessageChannelConfigDTO;
import cn.zclabs.panova.plugins.message.channel.api.dto.MessageChannelFieldDTO;
import cn.zclabs.panova.plugins.message.channel.api.enums.MessageChannelDeliveryMode;
import org.apache.commons.lang3.StringUtils;

import java.util.List;

/**
 * 渠道驱动，一个服务商或协议一种实现；由插件注册为 Spring Bean
 * <p>
 * 驱动声明配置项，并按渠道账号的配置创建发送器；账号配置修改后由注册表重建发送器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
public interface MessageChannelDriver extends PluginDriver {

    /**
     * 驱动标识，保存在渠道账号中，创建后不可修改
     *
     * @return {@link String} 例如 smtp、aliyun-sms
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    @Override
    String provider();

    /**
     * 完整插件标识，提供方标识为空白时返回空串
     *
     * @return {@link String} 如 message-channel-smtp、message-channel-aliyun-sms
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    @Override
    default String pluginId() {
        String provider = provider();
        return StringUtils.isBlank(provider) ? Chars.EMPTY : "message-channel-" + provider;
    }

    /**
     * 驱动支持的渠道类型
     *
     * @return {@link MessageChannel} 消息渠道类型，如邮件、短信或即时通讯渠道
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    MessageChannel channelType();

    /**
     * 配置项描述，前端据此渲染表单，消息中心据此区分密钥字段
     *
     * @return {@link List} 按展示顺序排列的配置项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    List<MessageChannelFieldDTO> fields();

    /**
     * 按配置创建发送器；只校验配置格式并初始化客户端，不访问远端服务
     *
     * @param code   渠道账号编码
     * @param config 已解密的完整配置
     * @return {@link MessageSender} 新的发送器，由调用方负责关闭
     * @throws cn.zclabs.panova.common.exception.BizException 配置缺少必填项或格式不正确
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    MessageSender create(String code, MessageChannelConfigDTO config);

    /**
     * 判断该渠道账号的投递模式；默认为直达个人，支持群机器人的即时通讯驱动按配置返回 {@link MessageChannelDeliveryMode#BOT}
     *
     * @param config 账号的非密钥配置或完整配置
     * @return {@link MessageChannelDeliveryMode} 投递模式
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    default MessageChannelDeliveryMode deliveryMode(MessageChannelConfigDTO config) {
        return MessageChannelDeliveryMode.APP;
    }
}
