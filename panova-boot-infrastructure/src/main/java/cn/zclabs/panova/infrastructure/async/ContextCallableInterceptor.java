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

package cn.zclabs.panova.infrastructure.async;

import cn.zclabs.panova.common.context.ThreadContext;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.NullMarked;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.async.CallableProcessingInterceptor;

import java.util.concurrent.Callable;

/**
 * 在请求线程与 MVC Callable 工作线程之间传递上下文
 * 工作线程由 {@link #postProcess} 清理，超时和完成回调只清理各自所在的线程
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-24
 */
public class ContextCallableInterceptor implements CallableProcessingInterceptor {

    /**
     * 保存 {@link ThreadContext} 的请求属性名，供 Callable 工作线程读取
     */
    static final String CALLABLE_THREAD_CONTEXT_ATTRIBUTE
        = ContextCallableInterceptor.class.getName() + ".CALLABLE_THREAD_CONTEXT";

    /**
     * 清理请求线程前保存实际绑定的上下文，不读取 Holder 的默认身份
     *
     * @param request 当前请求
     * @param task    异步任务
     * @param <T>     Callable 的返回值类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    @Override
    public <T> void beforeConcurrentHandling(NativeWebRequest request, @NonNull Callable<T> task) {
        request.setAttribute(CALLABLE_THREAD_CONTEXT_ATTRIBUTE, ThreadContext.capture(), RequestAttributes.SCOPE_REQUEST);
    }

    /**
     * 异步线程执行 Callable 前，把上下文中的值绑定到当前线程
     *
     * @param request 当前请求
     * @param task    异步任务
     * @param <T>     Callable 的返回值类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    @Override
    public <T> void preProcess(NativeWebRequest request, @NonNull Callable<T> task) {
        Object contextAttribute = request.getAttribute(CALLABLE_THREAD_CONTEXT_ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
        if (!(contextAttribute instanceof ThreadContext threadContext)) {
            return;
        }
        threadContext.restore();
    }

    /**
     * Callable 结束后清理工作线程上下文
     *
     * @param request          当前请求
     * @param task             异步任务
     * @param concurrentResult 结果或异常
     * @param <T>              Callable 的返回值类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    @Override
    public <T> void postProcess(@NonNull NativeWebRequest request, @NonNull Callable<T> task, Object concurrentResult) {
        ThreadContext.clearAll();
    }

    /**
     * 超时发生在容器回调线程，只清理当前回调线程，不代替 {@link #postProcess} 清理工作线程
     *
     * @param request 当前请求
     * @param task    异步任务
     * @param <T>     Callable 的返回值类型
     * @return {@link Object} 不替换结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    @Override
    @NullMarked
    public <T> Object handleTimeout(NativeWebRequest request, Callable<T> task) {
        ThreadContext.clearAll();
        return RESULT_NONE;
    }

    /**
     * 错误回调发生在容器线程，只清理当前回调线程
     *
     * @param request 当前请求
     * @param task    异步任务
     * @param t       错误
     * @param <T>     Callable 的返回值类型
     * @return {@link Object} 不替换结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    @Override
    @NullMarked
    public <T> Object handleError(NativeWebRequest request, Callable<T> task, Throwable t) {
        ThreadContext.clearAll();
        return RESULT_NONE;
    }

    /**
     * 请求结束时的回退清理，作用在当前回调线程，并去掉请求属性里的快照
     *
     * @param request 当前请求
     * @param task    异步任务
     * @param <T>     Callable 的返回值类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    @Override
    public <T> void afterCompletion(NativeWebRequest request, @NonNull Callable<T> task) {
        ThreadContext.clearAll();
        request.removeAttribute(CALLABLE_THREAD_CONTEXT_ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
    }
}
