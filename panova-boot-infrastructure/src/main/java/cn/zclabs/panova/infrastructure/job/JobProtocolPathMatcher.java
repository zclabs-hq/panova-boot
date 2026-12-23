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

package cn.zclabs.panova.infrastructure.job;

import cn.zclabs.panova.common.constants.Chars;
import jakarta.servlet.http.HttpServletRequest;

import java.util.List;

/**
 * 任务执行器与桥接内网协议路径匹配器，供安全拦截器、数据权限与日志过滤放行固定单段协议动作
 * <p>
 * 放行主应用内网执行器 {@code /internal/job-executor/*} 与告警桥接 {@code /internal/job-bridge/*}
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
public final class JobProtocolPathMatcher {

    /**
     * 仅供 MVC 拦截器排除的单段协议路径，不匹配后续多级子路径
     */
    public static final String[] PUBLIC_PATH_PATTERNS = {
        "/internal/job-executor/*",
        "/internal/job-bridge/*"
    };

    /**
     * 单段内部协议路径前缀列表
     */
    private static final List<String> SINGLE_SEGMENT_PREFIXES = List.of(
        "/internal/job-executor/",
        "/internal/job-bridge/"
    );

    /**
     * 禁止实例化
     */
    private JobProtocolPathMatcher() {
    }

    /**
     * 判断请求是否命中任务调度内部协议的单段动作入口
     *
     * @param request 当前 HTTP 请求
     * @return {@code true} 表示匹配固定内部协议的单段路径
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static boolean matches(HttpServletRequest request) {
        String path = request.getServletPath();
        for (String prefix : SINGLE_SEGMENT_PREFIXES) {
            if (path.startsWith(prefix)
                && path.length() > prefix.length()
                && path.indexOf(Chars.SLASH, prefix.length()) < 0) {
                return true;
            }
        }
        return false;
    }
}
