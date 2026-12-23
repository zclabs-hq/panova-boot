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

import cn.zclabs.panova.plugins.message.channel.api.MessageChannelDriver;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * 仅在 SMTP 插件启用时注册驱动；发送器在渠道账号引用该驱动时才创建
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "panova.plugins.message-channel-smtp", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(SmtpMessageChannelProperties.class)
public class SmtpMessageChannelAutoConfiguration {

    /**
     * SMTP 邮件驱动
     *
     * @param properties 插件配置
     * @return {@link MessageChannelDriver} SMTP 驱动
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    @Bean
    MessageChannelDriver smtpMessageChannelDriver(SmtpMessageChannelProperties properties) {
        return new SmtpMessageChannelDriver(properties);
    }
}
