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

package cn.zclabs.panova.infrastructure.expression;

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.infrastructure.web.IpUtils;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.DefaultParameterNameDiscoverer;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

/**
 * 为限流和分布式锁表达式提供方法实参、客户端 IP、当前用户 ID 和当前租户 ID
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-13
 */
public final class MethodExpressionVariables {

    /**
     * 读取方法参数名，供表达式变量绑定使用
     */
    private static final DefaultParameterNameDiscoverer NAME_DISCOVERER = new DefaultParameterNameDiscoverer();

    /**
     * 私有构造器
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private MethodExpressionVariables() {
    }

    /**
     * 收集当前调用的表达式变量，同名方法参数覆盖预置变量
     * {@code currentUserId} 来自已绑定的用户，{@code currentTenantId} 来自已绑定的租户会话，缺少对应上下文时为 {@code null}
     *
     * @param joinPoint 切入点
     * @return {@link Map} 方法实参、客户端 IP、当前用户 ID 和当前租户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    public static Map<String, Object> from(ProceedingJoinPoint joinPoint) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        String[] paramNames = NAME_DISCOVERER.getParameterNames(method);
        Object[] args = joinPoint.getArgs();

        Map<String, Object> variables = new HashMap<>();
        variables.put("clientIp", IpUtils.getClientIp());
        UserContext userContext = UserContextHolder.peek();
        UserContext.Session session = UserContextHolder.peekSession();
        variables.put("currentUserId", userContext == null ? null : userContext.userId());
        variables.put("currentTenantId", session == null ? null : session.tenantId());
        if (paramNames != null) {
            // 参数名与同下标实参成对写入上下文，下标对应同一参数
            for (int i = 0; i < paramNames.length; i++) {
                variables.put(paramNames[i], args[i]);
            }
        }
        return variables;
    }
}
