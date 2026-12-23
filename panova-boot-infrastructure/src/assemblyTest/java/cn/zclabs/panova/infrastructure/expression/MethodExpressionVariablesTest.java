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
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * 验证切面表达式变量保留实参绑定与同名变量覆盖规则
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-14
 */
@ExtendWith(MockitoExtension.class)
class MethodExpressionVariablesTest {

    @Mock
    private ProceedingJoinPoint joinPoint;

    @Mock
    private MethodSignature signature;

    @Test
    void methodArgumentsOverrideClientIpAndRetainNullValues() throws NoSuchMethodException {
        when(joinPoint.getSignature()).thenReturn(signature);
        when(signature.getMethod()).thenReturn(getClass().getDeclaredMethod("sample", String.class, String.class));
        when(joinPoint.getArgs()).thenReturn(new Object[]{"192.0.2.1", null});

        Map<String, Object> variables = MethodExpressionVariables.from(joinPoint);

        assertEquals("192.0.2.1", variables.get("clientIp"));
        assertTrue(variables.containsKey("account"));
        assertNull(variables.get("account"));
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void currentIdentityComesFromBoundUserContext() throws NoSuchMethodException {
        when(joinPoint.getSignature()).thenReturn(signature);
        when(signature.getMethod()).thenReturn(getClass().getDeclaredMethod("sample", String.class, String.class));
        when(joinPoint.getArgs()).thenReturn(new Object[]{"192.0.2.1", "admin"});

        Map<String, Object> anonymous = MethodExpressionVariables.from(joinPoint);
        assertNull(anonymous.get("currentUserId"));
        assertNull(anonymous.get("currentTenantId"));

        UserContext user = UserContext.ofSystem().toBuilder().userId(7L).session(null).build();
        UserContextHolder.set(user);
        assertEquals(7L, MethodExpressionVariables.from(joinPoint).get("currentUserId"));
        assertNull(MethodExpressionVariables.from(joinPoint).get("currentTenantId"));

        UserContextHolder.set(user.withSession(UserContext.Session.platform()));
        assertNull(MethodExpressionVariables.from(joinPoint).get("currentTenantId"));

        UserContextHolder.set(user.withSession(UserContext.Session.workspace(2L)));
        assertEquals(2L, MethodExpressionVariables.from(joinPoint).get("currentTenantId"));
    }

    @SuppressWarnings("unused")
    private void sample(String clientIp, String account) {
    }
}
