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

package cn.zclabs.panova.infrastructure.web.mvc;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * 允许的跨域来源，默认为空
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-10
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "panova.web.cors")
public class CorsProperties {

    /**
     * 前端跨源直连后端时填写允许的来源模式，例如 {@code http://localhost:3200}
     * 前后端同源部署或使用 Vite 代理转发时留空
     *
     * @since 1.0.0 - 2026-01-10
     */
    private List<String> allowedOrigins = List.of();
}
