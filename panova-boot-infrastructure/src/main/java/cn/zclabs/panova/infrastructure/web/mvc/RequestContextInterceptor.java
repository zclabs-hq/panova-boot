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

import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.util.LocaleUtils;
import cn.zclabs.panova.infrastructure.log.capture.ApiLogDraft;
import cn.zclabs.panova.infrastructure.log.capture.ApiOperationMetadata;
import cn.zclabs.panova.infrastructure.security.satoken.RequestScopedJwtStpLogic;
import cn.zclabs.panova.infrastructure.security.session.RequestPermissionCache;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.NullMarked;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.AsyncHandlerInterceptor;

import java.util.Locale;

/**
 * 在请求开始时初始化身份、语言和令牌查询缓存，请求结束或转为异步时清理
 * 接口元数据写入日志草稿，身份由登录拦截器补充
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-10
 */
@Slf4j
@Component
public class RequestContextInterceptor implements AsyncHandlerInterceptor {

    /**
     * 客户端指定请求语言的标准请求头名称
     *
     * @since 1.0.0 - 2026-01-10
     */
    public static final String LANGUAGE_HEADER = "Accept-Language";

    /**
     * 清理旧身份并初始化请求缓存、接口元数据和语言
     * Accept-Language 仅接受单个语言标签，不支持或未匹配时使用简体中文
     *
     * @param request  当前 HTTP 请求
     * @param response 当前 HTTP 响应
     * @param handler  本次请求匹配的处理器
     * @return {@code true}，允许请求继续处理
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    @Override
    @NullMarked
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 1. 初始化本次请求的令牌查询缓存，清除上一请求留下的身份和权限
        RequestScopedJwtStpLogic.beginRequestScope();
        RequestPermissionCache.clear();
        clearOwnedContexts();

        // 2. 把接口名称、权限码和记录方式写入接口日志草稿；过滤器跳过的请求没有草稿
        ApiLogDraft draft = ApiLogDraft.of(request);
        if (draft != null && handler instanceof HandlerMethod method) {
            draft.setOperation(ApiOperationMetadata.read(method.getMethod(), method.getBeanType()));
        }

        // 3. 按请求头设置语言，未指定或不支持时使用简体中文
        String language = request.getHeader(LANGUAGE_HEADER);
        Locale locale = LocaleUtils.isSupportedTag(language) ? LocaleUtils.parse(language) : LocaleUtils.DEFAULT_LOCALE;
        LocaleContextHolder.setLocale(locale);
        if (StringUtils.isNotBlank(language)) {
            log.debug("请求语言设置: {}", language);
        }
        return true;
    }

    /**
     * 请求转为异步处理时清理原请求线程
     * 令牌查询缓存仅供原请求线程使用，异步线程不能复用其中的用户 ID
     *
     * @param request  当前 HTTP 请求
     * @param response 当前 HTTP 响应
     * @param handler  本次请求匹配的处理器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    @Override
    @NullMarked
    public void afterConcurrentHandlingStarted(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 避免原请求线程被复用时保留本次请求的身份和缓存
        RequestScopedJwtStpLogic.clearRequestScope();
        RequestPermissionCache.clear();
        clearOwnedContexts();
    }

    /**
     * 请求处理结束后清理本次请求的缓存和线程上下文
     *
     * @param request  当前 HTTP 请求
     * @param response 当前 HTTP 响应
     * @param handler  本次请求匹配的处理器
     * @param ex       请求处理时未被异常处理器处理的异常，无此类异常时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    @Override
    public void afterCompletion(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                @NonNull Object handler, Exception ex) {
        // 避免下一个请求使用本次请求的身份、权限或语言
        RequestScopedJwtStpLogic.clearRequestScope();
        RequestPermissionCache.clear();
        clearOwnedContexts();
    }

    /**
     * 清除当前线程的用户（含会话和工作区）、数据权限和语言信息，避免影响下一个请求
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    private static void clearOwnedContexts() {
        DataScopeContextHolder.clear();
        UserContextHolder.clear();
        LocaleContextHolder.resetLocaleContext();
    }
}
