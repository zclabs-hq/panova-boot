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

package cn.zclabs.panova.common.context;

import org.apache.commons.lang3.StringUtils;
import org.slf4j.MDC;

import java.util.List;

/**
 * 跨线程传递用户（含会话和工作区）、数据范围、执行来源、后台任务发起人权限和 traceId
 * 各字段保留原上下文引用，不复制对象内容
 *
 * @param traceId              MDC 中的 traceId；未绑定时为 {@code null}
 * @param userContext          实际绑定的用户上下文，含当前会话；线程没有绑定用户时为 {@code null}
 * @param dataScopeContext     数据范围上下文；未绑定时为 {@code null}
 * @param originContext        执行入口、系统任务名与代入时的真实操作人；入口未设置时为 {@code null}
 * @param initiatorPermissions {@link BackgroundIdentity#callAsInitiator} 绑定的发起人权限；未绑定时为 {@code null}
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
public record ThreadContext(
    String traceId,
    UserContext userContext,
    DataScopeContext dataScopeContext,
    OriginContext originContext,
    List<String> initiatorPermissions) {

    /**
     * 日志 MDC 中的 traceId 键，TraceIdPropagationFilter 与 BackgroundIdentity 引用同一常量
     *
     * @since 1.0.0 - 2026-01-03
     */
    public static final String TRACE_ID_MDC_KEY = "traceId";

    /**
     * 捕获当前线程实际绑定的上下文，不补默认身份
     *
     * @return {@link ThreadContext} 当前线程上下文，未绑定的字段为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static ThreadContext capture() {
        return new ThreadContext(
            MDC.get(TRACE_ID_MDC_KEY),
            UserContextHolder.peek(),
            DataScopeContextHolder.get(),
            OriginContextHolder.get(),
            BackgroundIdentity.initiatorPermissions());
    }

    /**
     * 将本对象保存的上下文绑定到当前线程，覆盖该线程原有绑定
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public void restore() {
        if (StringUtils.isNotEmpty(traceId)) {
            MDC.put(TRACE_ID_MDC_KEY, traceId);
        } else {
            MDC.remove(TRACE_ID_MDC_KEY);
        }

        // 未绑定的字段传入 null，以清除目标线程中对应的旧值
        UserContextHolder.set(userContext);
        DataScopeContextHolder.set(dataScopeContext);
        OriginContextHolder.set(originContext);
        BackgroundIdentity.restoreInitiatorPermissions(initiatorPermissions);
    }

    /**
     * 清理当前线程全部已登记的上下文与 MDC traceId
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static void clearAll() {
        MDC.remove(TRACE_ID_MDC_KEY);
        UserContextHolder.clear();
        DataScopeContextHolder.clear();
        OriginContextHolder.clear();
        BackgroundIdentity.clearInitiatorPermissions();
    }
}
