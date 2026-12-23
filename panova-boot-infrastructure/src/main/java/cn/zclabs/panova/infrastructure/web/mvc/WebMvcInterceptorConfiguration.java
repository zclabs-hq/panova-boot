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

import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.zclabs.panova.infrastructure.async.ContextCallableInterceptor;
import cn.zclabs.panova.infrastructure.datascope.web.DataScopeHandlerInterceptor;
import cn.zclabs.panova.infrastructure.job.JobProtocolPathMatcher;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.web.cors.CorsUtils;
import org.springframework.web.cors.PreFlightRequestHandler;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.config.annotation.AsyncSupportConfigurer;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 配置请求初始化、认证和数据范围的拦截顺序及公开路径
 * 数据范围由 {@link DataScopeHandlerInterceptor} 建立，登录与注解鉴权仅在首次分派执行
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-10
 */
@Configuration
public class WebMvcInterceptorConfiguration implements WebMvcConfigurer {

    /**
     * 接口文档所需的公开资源路径
     */
    public static final String[] SWAGGER_PUBLIC_PATH_PATTERNS = {
        "/v3/**",
        "/webjars/**",
        "/swagger-ui/**",
        "/swagger-resources/**",
        "/favicon.ico",
        "/api.html",
        "/api",
        "/api-docs",
        "/api-docs/**",
        "/doc.html",
        "/doc.html/**",
        "/swagger-ui.html",
        "/swagger-ui.html/**"
    };

    /**
     * 登录、扫码登录、刷新、选择租户和登录人机验证等无需已有登录态的入口，令牌或凭证由各入口自行校验
     */
    public static final String[] AUTH_PUBLIC_PATH_PATTERNS = {
        "/sys/auth/login",
        "/sys/auth/login/code/send",
        "/sys/auth/oauth/*/authorize",
        "/sys/auth/oauth/*/login",
        "/sys/auth/refresh-token",
        "/sys/auth/select-tenant",
        "/sys/auth/captcha/**"
    };

    /**
     * 登录页和初始化阶段无需登录即可读取的运行时配置与能力清单入口
     */
    public static final String[] SETTING_PUBLIC_PATH_PATTERNS = {
        "/sys/setting-runtime/login-page",
        "/sys/setting-runtime/capabilities"
    };

    /**
     * 前端开发时读取枚举定义的接口，只在配置开启时注册；关闭时路径不存在，放行不产生影响
     */
    public static final String[] CONTRACT_ENUM_PUBLIC_PATH_PATTERNS = {
        "/sys/contract-enum"
    };

    /**
     * 开放接口的令牌端点和统一入口，使用应用身份，由 open-core 自行认证；后台管理接口 /open/app 不在此列
     */
    public static final String[] OPEN_PUBLIC_PATH_PATTERNS = {
        "/open/oauth/token",
        "/open/gateway"
    };

    /**
     * 供健康探针访问的公开路径，其余 Actuator 路径仍执行登录校验
     */
    public static final String[] ACTUATOR_PUBLIC_PATH_PATTERNS = {
        "/actuator/health",
        "/actuator/health/**"
    };

    /**
     * 在请求进入和结束时管理用户、租户及语言上下文
     */
    private final RequestContextInterceptor requestContextInterceptor;

    /**
     * 在上下文建立后执行接口注解鉴权
     */
    private final SaInterceptor saAnnotationInterceptor;

    /**
     * 先校验登录并建立业务上下文的拦截器
     */
    private final SaInterceptor saInterceptor;

    /**
     * 按组件名称区分两个 {@link SaInterceptor}，分别用于登录校验和注解权限校验
     *
     * @param requestContextInterceptor 语言与线程上下文清理
     * @param saInterceptor             登录校验并写入用户 / 租户上下文
     * @param saAnnotationInterceptor   注解鉴权，必须晚于上下文写入
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public WebMvcInterceptorConfiguration(RequestContextInterceptor requestContextInterceptor,
                                          @Qualifier("saInterceptor") SaInterceptor saInterceptor,
                                          @Qualifier("saAnnotationInterceptor") SaInterceptor saAnnotationInterceptor) {
        this.requestContextInterceptor = requestContextInterceptor;
        this.saInterceptor = saInterceptor;
        this.saAnnotationInterceptor = saAnnotationInterceptor;
    }

    /**
     * 注册请求上下文、登录和注解鉴权三个拦截器，并设置公开路径
     * 数据范围拦截器由 DataScopeWebMvcConfiguration 单独注册
     *
     * @param registry 拦截器注册器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 1. 最先初始化请求缓存和语言，并在请求结束时清理线程上下文
        registry.addInterceptor(requestContextInterceptor)
            .addPathPatterns("/**")
            .order(Ordered.HIGHEST_PRECEDENCE);

        // 2. 校验登录并设置当前用户与租户，公开路径跳过此校验
        registerProtectedInterceptor(registry, saInterceptor, Ordered.HIGHEST_PRECEDENCE + 1);

        // 3. 使用已建立的用户与租户身份检查接口权限，避免将租户用户按平台身份校验
        registerProtectedInterceptor(registry, saAnnotationInterceptor, Ordered.HIGHEST_PRECEDENCE + 2);
    }

    /**
     * 注册拦截全部路径、排除公开路径且仅在首次分派执行的鉴权拦截器
     *
     * @param registry    拦截器注册器
     * @param interceptor 目标拦截器
     * @param order       拦截器执行顺序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    private static void registerProtectedInterceptor(InterceptorRegistry registry, HandlerInterceptor interceptor,
                                                     int order) {
        registry.addInterceptor(requestDispatchOnly(interceptor))
            .addPathPatterns("/**")
            .excludePathPatterns(SWAGGER_PUBLIC_PATH_PATTERNS)
            .excludePathPatterns(AUTH_PUBLIC_PATH_PATTERNS)
            .excludePathPatterns(SETTING_PUBLIC_PATH_PATTERNS)
            .excludePathPatterns(CONTRACT_ENUM_PUBLIC_PATH_PATTERNS)
            .excludePathPatterns(OPEN_PUBLIC_PATH_PATTERNS)
            .excludePathPatterns(ACTUATOR_PUBLIC_PATH_PATTERNS)
            .excludePathPatterns(JobProtocolPathMatcher.PUBLIC_PATH_PATTERNS)
            .order(order);
    }

    /**
     * 只对首次分派的业务请求执行鉴权，预检由 Spring 处理，异步和错误分派不重复鉴权
     *
     * @param interceptor 被包装的拦截器
     * @return {@link HandlerInterceptor} 只处理 REQUEST 分派的拦截器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    private static HandlerInterceptor requestDispatchOnly(HandlerInterceptor interceptor) {
        return new HandlerInterceptor() {
            @Override
            public boolean preHandle(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                     @NonNull Object handler)
                throws Exception {
                if (request.getDispatcherType() != DispatcherType.REQUEST) {
                    return true;
                }
                // 白名单为空时，Spring 的预检响应没有允许跨域的响应头，此时返回 403
                if (handler instanceof PreFlightRequestHandler && CorsUtils.isPreFlightRequest(request)) {
                    if (!response.containsHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)) {
                        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                    }
                    return false;
                }
                return interceptor.preHandle(request, response, handler);
            }

            @Override
            public void postHandle(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                   @NonNull Object handler, @Nullable ModelAndView modelAndView) throws Exception {
                if (request.getDispatcherType() == DispatcherType.REQUEST) {
                    interceptor.postHandle(request, response, handler, modelAndView);
                }
            }

            @Override
            public void afterCompletion(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                        @NonNull Object handler, @Nullable Exception ex) throws Exception {
                if (request.getDispatcherType() == DispatcherType.REQUEST) {
                    interceptor.afterCompletion(request, response, handler, ex);
                }
            }
        };
    }

    /**
     * 为 MVC Callable 任务注册上下文传递拦截器，让工作线程使用提前保存的用户与租户信息
     * 不负责所有 DeferredResult 或调用方自行创建线程的上下文传递
     *
     * @param configurer 异步支持配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    @Override
    public void configureAsyncSupport(AsyncSupportConfigurer configurer) {
        configurer.registerCallableInterceptors(new ContextCallableInterceptor());
    }
}
