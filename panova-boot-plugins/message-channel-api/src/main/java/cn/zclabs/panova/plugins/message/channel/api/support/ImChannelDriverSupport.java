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

package cn.zclabs.panova.plugins.message.channel.api.support;

import cn.zclabs.panova.plugins.message.channel.api.dto.MessageChannelConfigDTO;
import cn.zclabs.panova.plugins.message.channel.api.dto.MessageChannelFieldDTO;
import cn.zclabs.panova.plugins.message.channel.api.enums.MessageChannelDeliveryMode;
import cn.zclabs.panova.plugins.message.channel.api.enums.MessageChannelFieldType;

import java.util.List;

/**
 * 即时通讯渠道驱动共用配置键、表单字段及超时参数解析工具
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
public final class ImChannelDriverSupport {

    /**
     * 投递模式配置键
     */
    public static final String MODE = "mode";

    /**
     * 群机器人 Webhook 地址配置键
     */
    public static final String WEBHOOK_URL = "webhookUrl";

    /**
     * 密钥或加签密钥配置键
     */
    public static final String SECRET = "secret";

    /**
     * 连接超时秒数配置键
     */
    public static final String CONNECT_TIMEOUT = "connectTimeoutSeconds";

    /**
     * 读取超时秒数配置键
     */
    public static final String READ_TIMEOUT = "readTimeoutSeconds";

    /**
     * 默认连接超时秒数
     */
    public static final int DEFAULT_CONNECT_TIMEOUT = 3;

    /**
     * 允许的最小连接超时秒数
     */
    public static final int MIN_CONNECT_TIMEOUT = 1;

    /**
     * 允许的最大连接超时秒数
     */
    public static final int MAX_CONNECT_TIMEOUT = 30;

    /**
     * 默认读取超时秒数
     */
    public static final int DEFAULT_READ_TIMEOUT = 5;

    /**
     * 允许的最小读取超时秒数
     */
    public static final int MIN_READ_TIMEOUT = 1;

    /**
     * 允许的最大读取超时秒数
     */
    public static final int MAX_READ_TIMEOUT = 60;

    /**
     * 可选投递模式列表
     */
    public static final List<String> MODE_OPTIONS = List.of(
        MessageChannelDeliveryMode.APP.name(), MessageChannelDeliveryMode.BOT.name());

    private ImChannelDriverSupport() {
    }

    /**
     * 构建投递模式选择字段
     *
     * @return {@link MessageChannelFieldDTO} 投递模式字段描述
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static MessageChannelFieldDTO modeField() {
        return MessageChannelFieldDTO.select(MODE, MessageChannelDeliveryMode.APP.name(), MODE_OPTIONS);
    }

    /**
     * 构建连接超时秒数配置字段
     *
     * @return {@link MessageChannelFieldDTO} 连接超时字段描述
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static MessageChannelFieldDTO connectTimeoutField() {
        return MessageChannelFieldDTO.of(CONNECT_TIMEOUT, MessageChannelFieldType.NUMBER, false,
            String.valueOf(DEFAULT_CONNECT_TIMEOUT));
    }

    /**
     * 构建读取超时秒数配置字段
     *
     * @return {@link MessageChannelFieldDTO} 读取超时字段描述
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static MessageChannelFieldDTO readTimeoutField() {
        return MessageChannelFieldDTO.of(READ_TIMEOUT, MessageChannelFieldType.NUMBER, false,
            String.valueOf(DEFAULT_READ_TIMEOUT));
    }

    /**
     * 从渠道配置读取投递模式，未配置或无法识别时默认按应用模式处理
     *
     * @param config 账号配置，允许为空
     * @return {@link MessageChannelDeliveryMode} 投递模式
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static MessageChannelDeliveryMode deliveryMode(MessageChannelConfigDTO config) {
        String value = config == null ? null : config.text(MODE);
        return MessageChannelDeliveryMode.BOT.name().equalsIgnoreCase(value)
            ? MessageChannelDeliveryMode.BOT : MessageChannelDeliveryMode.APP;
    }

    /**
     * 校验并读取严格可选的投递模式配置
     *
     * @param config 账号配置
     * @return {@link MessageChannelDeliveryMode} 投递模式
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static MessageChannelDeliveryMode parseMode(MessageChannelConfigDTO config) {
        String modeValue = config.option(MODE, MessageChannelDeliveryMode.APP.name(), MODE_OPTIONS);
        return MessageChannelDeliveryMode.valueOf(modeValue);
    }

    /**
     * 校验并读取连接超时秒数配置
     *
     * @param config 账号配置
     * @return {@code int} 合法连接超时秒数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static int parseConnectTimeout(MessageChannelConfigDTO config) {
        return config.integer(CONNECT_TIMEOUT, DEFAULT_CONNECT_TIMEOUT, MIN_CONNECT_TIMEOUT, MAX_CONNECT_TIMEOUT);
    }

    /**
     * 校验并读取读取超时秒数配置
     *
     * @param config 账号配置
     * @return {@code int} 合法读取超时秒数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static int parseReadTimeout(MessageChannelConfigDTO config) {
        return config.integer(READ_TIMEOUT, DEFAULT_READ_TIMEOUT, MIN_READ_TIMEOUT, MAX_READ_TIMEOUT);
    }
}
