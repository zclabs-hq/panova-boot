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

package cn.zclabs.panova.infrastructure.datascope.web;

import cn.zclabs.panova.infrastructure.job.JobProtocolPathMatcher;
import cn.zclabs.panova.infrastructure.web.mvc.WebMvcInterceptorConfiguration;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 注册数据权限拦截器，在登录和接口权限校验后建立当前请求的数据范围
 * 异步任务的上下文传递由 {@link WebMvcInterceptorConfiguration} 统一配置
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Configuration
@RequiredArgsConstructor
public class DataScopeWebMvcConfiguration implements WebMvcConfigurer {

    private final DataScopeHandlerInterceptor dataScopeHandlerInterceptor;

    /**
     * 将数据范围拦截器排在登录和注解鉴权之后，排除已声明的公开路径及任务调度内网协议路径
     * 排除依据路径配置，不根据请求是否携带令牌决定
     *
     * @param registry 拦截器注册器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(dataScopeHandlerInterceptor)
            .addPathPatterns("/**")
            .excludePathPatterns(WebMvcInterceptorConfiguration.SWAGGER_PUBLIC_PATH_PATTERNS)
            .excludePathPatterns(WebMvcInterceptorConfiguration.AUTH_PUBLIC_PATH_PATTERNS)
            .excludePathPatterns(WebMvcInterceptorConfiguration.SETTING_PUBLIC_PATH_PATTERNS)
            .excludePathPatterns(WebMvcInterceptorConfiguration.CONTRACT_ENUM_PUBLIC_PATH_PATTERNS)
            .excludePathPatterns(WebMvcInterceptorConfiguration.OPEN_PUBLIC_PATH_PATTERNS)
            .excludePathPatterns(WebMvcInterceptorConfiguration.ACTUATOR_PUBLIC_PATH_PATTERNS)
            .excludePathPatterns(JobProtocolPathMatcher.PUBLIC_PATH_PATTERNS)
            .order(Ordered.HIGHEST_PRECEDENCE + 3);
    }

}
