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

import cn.zclabs.panova.common.constants.Chars;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.PathMatchConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.time.Duration;
import java.util.List;

/**
 * 全局 Web MVC 配置：统一配置 {@link RestController} 的路径前缀及跨域访问规则
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-10
 */
@RequiredArgsConstructor
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(CorsProperties.class)
public class WebMvcConfiguration implements WebMvcConfigurer {

    /**
     * Controller 路径前缀，默认 {@code /}，配置 {@code /api} 时统一加在控制器路径之前
     */
    private static final String API_PREFIX = Chars.SLASH;

    /**
     * CORS 预检缓存时长
     */
    private static final Duration CORS_MAX_AGE = Duration.ofHours(1);

    private final CorsProperties corsProperties;

    /**
     * 为直接声明 RestController 注解的控制器添加统一路径前缀
     *
     * @param configurer MVC 路径匹配配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    @Override
    public void configurePathMatch(PathMatchConfigurer configurer) {
        configurer.addPathPrefix(API_PREFIX, clazz -> clazz.isAnnotationPresent(RestController.class));
    }

    /**
     * 只允许与白名单匹配的来源发起跨域凭证请求
     * 白名单为空时跳过注册，避免 Spring MVC 的默认来源通配符与凭证配置冲突
     * 暴露 Content-Disposition 供前端读取下载文件名
     *
     * @param registry CORS 注册表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    @Override
    public void addCorsMappings(@NonNull CorsRegistry registry) {
        List<String> allowedOrigins = corsProperties.getAllowedOrigins();
        if (ObjectUtils.isEmpty(allowedOrigins)) {
            return;
        }
        registry.addMapping("/**")
            .allowedOriginPatterns(allowedOrigins.toArray(String[]::new))
            .allowedMethods("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS")
            .allowedHeaders(Chars.ASTERISK)
            .exposedHeaders(HttpHeaders.CONTENT_DISPOSITION)
            .allowCredentials(true)
            .maxAge(CORS_MAX_AGE.toSeconds());
    }
}
