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

package cn.zclabs.panova.infrastructure.security.xss;

import cn.zclabs.panova.infrastructure.job.JobProtocolPathMatcher;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 注册 {@link XssRequestWrapper}，对包装器覆盖的参数和请求头读取方法执行 HTML 转义
 * 任务调度内网协议路径直接放行，避免改变协议请求的原始值
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-10
 */
@Configuration(proxyBeanMethods = false)
public class XssFilterConfiguration {

    /**
     * 注册匹配所有路径的过滤器，实际处理时跳过任务调度内网协议路径
     *
     * @return {@link FilterRegistrationBean} XSS 过滤器注册 Bean
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    @Bean
    public FilterRegistrationBean<OncePerRequestFilter> xssFilterRegistration() {
        FilterRegistrationBean<OncePerRequestFilter> registration = new FilterRegistrationBean<>();
        registration.setFilter(new OncePerRequestFilter() {
            /**
             * 判断当前请求是否应保留任务调度内网协议原始值
             *
             * @param request 当前请求
             * @return {@code boolean} 命中协议路径时为 true
             * @author payne.zhuang
             * @since 1.0.0 - 2026-01-10
             */
            @Override
            protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
                return JobProtocolPathMatcher.matches(request);
            }

            /**
             * 将请求包装后交给后续过滤器，不读取或改写请求体
             *
             * @param request     当前请求
             * @param response    当前响应
             * @param filterChain 后续过滤器链
             * @throws ServletException 后续过滤器处理失败
             * @throws IOException      后续请求或响应读写失败
             * @author payne.zhuang
             * @since 1.0.0 - 2026-01-10
             */
            @Override
            protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                            @NonNull FilterChain filterChain) throws ServletException, IOException {
                filterChain.doFilter(new XssRequestWrapper(request), response);
            }
        });
        registration.addUrlPatterns("/*");
        registration.setName("xssFilter");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 1);
        return registration;
    }
}
