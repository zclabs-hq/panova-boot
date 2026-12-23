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

import com.google.common.html.HtmlEscapers;
import org.apache.commons.lang3.StringUtils;

/**
 * 将五种 HTML 特殊字符转义为实体，供请求包装器使用
 * JavaScript、CSS、URL 等输出场景仍需按各自上下文处理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-10
 */
public final class XssUtils {

    /**
     * 私有构造器
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    private XssUtils() {
    }

    /**
     * 转义 {@code &}、{@code <}、{@code >}、双引号和单引号，其他字符原样保留
     * 已有实体中的 {@code &} 也会被再次转义
     *
     * @param input 原始字符串
     * @return {@link String} 转义后的字符串；null 或空字符串原样返回
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static String escape(String input) {
        if (StringUtils.isEmpty(input)) {
            return input;
        }
        return HtmlEscapers.htmlEscaper().escape(input);
    }
}
