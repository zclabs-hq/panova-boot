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

package cn.zclabs.panova.infrastructure.properties;

import cn.zclabs.panova.infrastructure.log.LogProperties;
import cn.zclabs.panova.infrastructure.security.SecurityProperties;
import cn.zclabs.panova.infrastructure.web.filter.TraceProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 统一注册多个组件共用的安全、链路追踪和日志配置，专用属性由各配置类自行注册
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
@Configuration
@EnableConfigurationProperties({
    SecurityProperties.class,
    TraceProperties.class,
    LogProperties.class})
public class PanovaPropertiesConfiguration {
}
