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

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * SMTP 插件的部署配置
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "panova.plugins.message-channel-smtp")
public class SmtpMessageChannelProperties {

    /**
     * SMTP 地址放行清单，支持主机名、单个 IP 或 CIDR 网段
     * 清单默认为空，命中默认拒绝网段的地址须匹配放行项才通过校验
     */
    private List<String> allowedPrivateHosts = List.of();
}
