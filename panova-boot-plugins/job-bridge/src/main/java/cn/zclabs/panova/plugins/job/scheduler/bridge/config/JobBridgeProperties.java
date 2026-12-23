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

package cn.zclabs.panova.plugins.job.scheduler.bridge.config;

import cn.zclabs.panova.common.constants.Chars;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;
import org.apache.commons.lang3.StringUtils;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.net.URI;

/**
 * 任务调度桥接插件配置属性，控制插件开关、独立调度端地址、内网共享密钥和调用超时
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "panova.plugins.job-bridge")
public class JobBridgeProperties {

    /**
     * 是否启用任务调度桥接插件
     */
    private boolean enabled = false;

    /**
     * 独立调度服务 {@code panova-job-server} 基地址
     */
    private String serverUrl = "http://localhost:8090";

    /**
     * 与 {@code panova-job-server} 共享的内网鉴权密钥
     */
    private String internalToken = Chars.EMPTY;

    /**
     * 代理请求超时秒数
     */
    @Min(1)
    @Max(60)
    private int timeoutSeconds = 10;

    /**
     * 启用插件时校验 {@code serverUrl} 为合法 HTTP 或 HTTPS 地址，且不含用户信息、查询串或片段
     *
     * @return {@code boolean} 未启用或地址合法时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    @SuppressWarnings("unused")
    @AssertTrue(message = "panova.plugins.job-bridge.server-url 必须是完整的 HTTP(S) 地址")
    public boolean isServerUrlValid() {
        if (!enabled) {
            return true;
        }
        if (StringUtils.isBlank(serverUrl)) {
            return false;
        }
        try {
            URI uri = URI.create(serverUrl.trim());
            return ("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))
                && uri.getHost() != null
                && uri.getRawUserInfo() == null
                && uri.getRawQuery() == null
                && uri.getRawFragment() == null;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }
}
