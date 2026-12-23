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

package cn.zclabs.panova.plugins.message.channel.smtp;

import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.plugins.message.channel.api.MessageChannelDriver;
import cn.zclabs.panova.plugins.message.channel.api.MessageSender;
import cn.zclabs.panova.plugins.message.channel.api.dto.MessageChannelConfigDTO;
import cn.zclabs.panova.plugins.message.channel.api.dto.MessageChannelFieldDTO;
import cn.zclabs.panova.plugins.message.channel.api.enums.MessageChannelFieldType;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;

import java.util.List;

/**
 * SMTP 邮件驱动，每封邮件单独建立连接发送
 * 服务器地址按默认拒绝网段和部署配置中的放行清单校验
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
public class SmtpMessageChannelDriver implements MessageChannelDriver {

    /**
     * 驱动标识
     */
    public static final String PROVIDER = "smtp";

    /**
     * SMTP 服务器地址
     */
    static final String HOST = "host";

    /**
     * SMTP 端口
     */
    static final String PORT = "port";

    /**
     * 连接加密方式
     */
    static final String SECURITY = "security";

    /**
     * 登录账号，匿名服务器可留空
     */
    static final String USERNAME = "username";

    /**
     * 登录密码或授权码
     */
    static final String PASSWORD = "password";

    /**
     * 发件人邮箱
     */
    static final String FROM_ADDRESS = "fromAddress";

    /**
     * 发件人名称
     */
    static final String FROM_NAME = "fromName";

    /**
     * 连接超时秒数
     */
    static final String CONNECT_TIMEOUT = "connectTimeoutSeconds";

    /**
     * 读写超时秒数
     */
    static final String READ_TIMEOUT = "readTimeoutSeconds";

    /**
     * 隐式 TLS，一般使用 465 端口
     */
    static final String SECURITY_SSL = "SSL";

    /**
     * 明文连接后升级为 TLS，一般使用 587 端口；服务器不支持时拒绝发送
     */
    static final String SECURITY_STARTTLS = "STARTTLS";

    /**
     * 不加密，只用于内网测试服务器
     */
    static final String SECURITY_NONE = "NONE";

    /**
     * 加密方式可选值
     */
    static final List<String> SECURITY_OPTIONS = List.of(SECURITY_SSL, SECURITY_STARTTLS, SECURITY_NONE);

    /**
     * 配置项，按表单展示顺序排列
     */
    private static final List<MessageChannelFieldDTO> FIELDS = List.of(
        MessageChannelFieldDTO.of(HOST, MessageChannelFieldType.TEXT, true, null),
        MessageChannelFieldDTO.of(PORT, MessageChannelFieldType.NUMBER, true, "465"),
        MessageChannelFieldDTO.select(SECURITY, SECURITY_SSL, SECURITY_OPTIONS),
        MessageChannelFieldDTO.of(USERNAME, MessageChannelFieldType.TEXT, false, null),
        MessageChannelFieldDTO.secret(PASSWORD, false),
        MessageChannelFieldDTO.of(FROM_ADDRESS, MessageChannelFieldType.TEXT, true, null),
        MessageChannelFieldDTO.of(FROM_NAME, MessageChannelFieldType.TEXT, false, null),
        MessageChannelFieldDTO.of(CONNECT_TIMEOUT, MessageChannelFieldType.NUMBER, false, "10"),
        MessageChannelFieldDTO.of(READ_TIMEOUT, MessageChannelFieldType.NUMBER, false, "30")
    );

    /**
     * 保存、测试和投递共用的 SMTP 地址校验器
     */
    private final SmtpHostGuard hostGuard;

    /**
     * 创建 SMTP 驱动并加载部署配置中的放行清单
     *
     * @param properties SMTP 插件配置
     */
    public SmtpMessageChannelDriver(SmtpMessageChannelProperties properties) {
        this.hostGuard = new SmtpHostGuard(properties.getAllowedPrivateHosts());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    @Override
    public String provider() {
        return PROVIDER;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    @Override
    public MessageChannel channelType() {
        return MessageChannel.EMAIL;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    @Override
    public List<MessageChannelFieldDTO> fields() {
        return FIELDS;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    @Override
    public MessageSender create(String code, MessageChannelConfigDTO config) {
        return new SmtpMessageSender(config(config), hostGuard);
    }

    /**
     * 逐项校验配置，错误提示指明具体配置键且不带入配置原文
     *
     * @param config 已解密的配置
     * @return {@link SmtpMessageChannelConfig} 已校验的连接配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    SmtpMessageChannelConfig config(MessageChannelConfigDTO config) {
        // 1. 校验发件人地址，格式错误只返回对应配置键
        String fromAddress = config.required(FROM_ADDRESS);
        try {
            new InternetAddress(fromAddress, true);
        } catch (AddressException ex) {
            throw MessageChannelConfigDTO.invalid(FROM_ADDRESS);
        }

        // 2. 填写登录账号时必须同时提供密码，匿名连接不要求凭据
        String username = config.text(USERNAME);
        String password = config.text(PASSWORD);
        if (username != null && password == null) {
            throw MessageChannelConfigDTO.missing(PASSWORD);
        }

        // 3. 按默认拒绝网段和部署放行清单校验服务器地址
        String host = config.required(HOST);
        hostGuard.checkHost(host);

        // 4. 读取连接参数并检查端口、加密方式和超时范围
        return SmtpMessageChannelConfig.builder()
            .host(host)
            .port(config.integer(PORT, 465, 1, 65535))
            .security(config.option(SECURITY, SECURITY_SSL, SECURITY_OPTIONS))
            .username(username)
            .password(password)
            .fromAddress(fromAddress)
            .fromName(config.text(FROM_NAME))
            .connectTimeoutSeconds(config.integer(CONNECT_TIMEOUT, 10, 1, 120))
            .readTimeoutSeconds(config.integer(READ_TIMEOUT, 30, 1, 600))
            .build();
    }
}
