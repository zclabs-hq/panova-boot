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

package cn.zclabs.panova.infrastructure.web.client;

import cn.zclabs.panova.infrastructure.log.capture.OutboundApiLogInterceptor;
import org.springframework.boot.restclient.RestClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 为应用 Spring Boot 定制器的 RestClient 构建器注册出站接口日志
 * 直接自行创建、未应用定制器的客户端不受此配置影响
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-11
 */
@Configuration(proxyBeanMethods = false)
public class RestClientConfiguration {

    /**
     * 注册出站日志拦截器
     *
     * @param interceptor 出站拦截器
     * @return {@link RestClientCustomizer} 定制器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @Bean
    public RestClientCustomizer outboundApiLogRestClientCustomizer(OutboundApiLogInterceptor interceptor) {
        return builder -> builder.requestInterceptor(interceptor);
    }
}
