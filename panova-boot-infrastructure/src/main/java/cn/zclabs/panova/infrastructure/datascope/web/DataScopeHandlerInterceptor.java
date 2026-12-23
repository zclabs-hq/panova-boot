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

import cn.zclabs.panova.common.context.DataScopeContext;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContextHolder;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.NullMarked;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.AsyncHandlerInterceptor;

/**
 * 在 Controller 执行前按登录会话建立数据范围上下文
 * <p>
 * 每次进入都重新写入，离开请求线程或切换异步线程时清理，避免容器线程复用上一请求的范围
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@Component
public class DataScopeHandlerInterceptor implements AsyncHandlerInterceptor {

    /**
     * 先清除当前线程上的旧范围，已登录的请求再进入 SCOPED 模式，未登录的请求不建立范围
     * 此阶段只按是否登录决定模式，不读取角色规则，实际范围由后续数据权限链路计算
     *
     * @param request  当前请求
     * @param response 当前响应
     * @param handler  选定的处理器
     * @return {@code boolean} 继续处理
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    @NullMarked
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        DataScopeContextHolder.clear();
        if (UserContextHolder.isPresent()) {
            DataScopeContextHolder.set(DataScopeContext.scoped());
        }
        return true;
    }

    /**
     * 异步处理启动后清掉原请求线程上的数据范围
     *
     * @param request  当前请求
     * @param response 当前响应
     * @param handler  处理器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    @NullMarked
    public void afterConcurrentHandlingStarted(HttpServletRequest request, HttpServletResponse response, Object handler) {
        DataScopeContextHolder.clear();
    }

    /**
     * 请求结束必须清掉 Holder，避免线程复用时把上一请求的范围带到下一请求
     *
     * @param request  当前请求
     * @param response 当前响应
     * @param handler  选定的处理器
     * @param ex       处理器异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public void afterCompletion(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                @NonNull Object handler, Exception ex) {
        DataScopeContextHolder.clear();
    }
}
