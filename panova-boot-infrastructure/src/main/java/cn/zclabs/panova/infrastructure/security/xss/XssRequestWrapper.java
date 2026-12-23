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

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;

/**
 * 在 {@code getParameter}、{@code getParameterValues} 和 {@code getHeader} 读取时执行 HTML 转义
 * 参数映射、请求头枚举和请求体读取沿用原请求，不经过这三个方法的读取不会被转义
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-10
 */
public class XssRequestWrapper extends HttpServletRequestWrapper {

    /**
     * 构造 XSS 请求包装器
     *
     * @param request HTTP 请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public XssRequestWrapper(HttpServletRequest request) {
        super(request);
    }

    /**
     * 获取经 XSS 转义后的参数值
     *
     * @param name 参数名
     * @return {@link String} XSS 转义后的参数字符串；参数不存在时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    @Override
    public String getParameter(String name) {
        String value = super.getParameter(name);
        return XssUtils.escape(value);
    }

    /**
     * 获取经 XSS 转义后的参数值数组
     *
     * @param name 参数名
     * @return {@code String[]} XSS 转义后的参数字符串数组；参数不存在时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    @Override
    public String[] getParameterValues(String name) {
        String[] values = super.getParameterValues(name);
        if (values == null) {
            return null;
        }
        String[] escaped = new String[values.length];
        for (int i = 0; i < values.length; i++) {
            escaped[i] = XssUtils.escape(values[i]);
        }
        return escaped;
    }

    /**
     * 获取经 XSS 转义后的请求头
     *
     * @param name 请求头名
     * @return {@link String} HTML 转义后的头值；请求头不存在时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    @Override
    public String getHeader(String name) {
        String value = super.getHeader(name);
        return XssUtils.escape(value);
    }
}
