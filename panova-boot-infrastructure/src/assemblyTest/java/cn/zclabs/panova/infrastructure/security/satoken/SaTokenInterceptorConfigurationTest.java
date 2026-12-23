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

package cn.zclabs.panova.infrastructure.security.satoken;

import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.context.model.SaRequest;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.context.OriginContext;
import cn.zclabs.panova.common.context.OriginContextHolder;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.infrastructure.log.capture.ApiLogDraft;
import cn.zclabs.panova.infrastructure.security.WorkspaceIpAllowHook;
import cn.zclabs.panova.infrastructure.security.impersonation.ImpersonationAuditHook;
import cn.zclabs.panova.infrastructure.security.session.RequestPermissionCache;
import cn.zclabs.panova.infrastructure.security.session.SessionContextCache;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.infrastructure.security.session.UserContextProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 校验 {@link SaTokenInterceptorConfiguration} 跳过 IP 检查的路径、平台代入时使用的白名单，以及被拒请求的身份日志
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
class SaTokenInterceptorConfigurationTest {

    /**
     * 会话缓存替身
     */
    private SessionContextCache sessionContextCache;

    /**
     * 用户上下文缓存替身
     */
    private UserContextCache userContextCache;

    /**
     * 用户上下文加载器替身
     */
    private UserContextProvider userContextProvider;

    /**
     * 代入审计钩子替身
     */
    private ImpersonationAuditHook impersonationAuditHook;

    /**
     * 工作区 IP 白名单钩子替身
     */
    private WorkspaceIpAllowHook workspaceIpAllowHook;

    /**
     * 被测拦截器实例
     */
    private SaInterceptor interceptor;

    @BeforeEach
    void setUp() {
        sessionContextCache = mock(SessionContextCache.class);
        userContextCache = mock(UserContextCache.class);
        userContextProvider = mock(UserContextProvider.class);
        impersonationAuditHook = mock(ImpersonationAuditHook.class);
        workspaceIpAllowHook = mock(WorkspaceIpAllowHook.class);

        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();
        beanFactory.addBean("impersonationAuditHook", impersonationAuditHook);
        beanFactory.addBean("workspaceIpAllowHook", workspaceIpAllowHook);
        ObjectProvider<ImpersonationAuditHook> auditProvider = beanFactory.getBeanProvider(ImpersonationAuditHook.class);
        ObjectProvider<WorkspaceIpAllowHook> allowProvider = beanFactory.getBeanProvider(WorkspaceIpAllowHook.class);

        interceptor = new SaTokenInterceptorConfiguration(
            sessionContextCache, userContextCache, userContextProvider, auditProvider, allowProvider)
            .saInterceptor();
    }

    @AfterEach
    void tearDown() {
        RequestPermissionCache.clear();
        OriginContextHolder.clear();
        UserContextHolder.clear();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void exemptsLogoutAndImpersonationEndFromWorkspaceIpAllowCheck() {
        UserContext.Session tenantSession = UserContext.Session.tenant(101L, 1L, null, null, null);
        when(sessionContextCache.get("tok-1")).thenReturn(Optional.of(tenantSession));
        when(userContextCache.get(7L, 101L)).thenReturn(Optional.of(baseUser(7L)));

        runInterceptor("/sys/auth/logout", 7L, "tok-1", "WEB", "198.51.100.8");
        runInterceptor("/platform/impersonate/end", 7L, "tok-1", ImpersonationAuditHook.DEVICE_TYPE_IMPERSONATION, "198.51.100.8");

        verifyNoInteractions(workspaceIpAllowHook);
    }

    @Test
    void impersonationEvaluatesPlatformAllowlistAndCapturesImpersonatorInApiLogDraft() {
        UserContext.Session impersonationSession = UserContext.Session.tenant(101L, 1L, null, null, null)
            .withDeviceType(ImpersonationAuditHook.DEVICE_TYPE_IMPERSONATION);
        when(sessionContextCache.get("imp-tok")).thenReturn(Optional.of(impersonationSession));
        when(userContextCache.get(7L, 101L)).thenReturn(Optional.of(baseUser(7L)));
        OriginContextHolder.set(OriginContext.web());
        when(impersonationAuditHook.audit("imp-tok", "/sls/order/page"))
            .thenReturn(Optional.of(new OriginContext.Impersonator(55L, 1L, "平台管理员")));

        ApiLogDraft draft = runInterceptor("/sls/order/page", 7L, "imp-tok",
            ImpersonationAuditHook.DEVICE_TYPE_IMPERSONATION, "203.0.113.20");

        verify(workspaceIpAllowHook).assertRequestAllowed(null, "203.0.113.20");
        verify(workspaceIpAllowHook, never()).assertRequestAllowed(eq(101L), any());
        assertThat(draft.getHeader().actorId()).isEqualTo(1L);
        assertThat(draft.getHeader().actorName()).isEqualTo("平台管理员");
        assertThat(draft.getHeader().tenantId()).isEqualTo(101L);
        assertThat(draft.getContext()).containsEntry("effective_user_id", 7L)
            .containsEntry("impersonation_session_id", 55L);
    }

    @Test
    void capturesAuthenticatedUserHeaderEvenWhenIpAllowlistRejectsRequest() {
        UserContext.Session tenantSession = UserContext.Session.tenant(101L, 1L, null, null, null);
        when(sessionContextCache.get("tok-2")).thenReturn(Optional.of(tenantSession));
        when(userContextCache.get(7L, 101L)).thenReturn(Optional.of(baseUser(7L)));
        doThrow(BizException.i18n(ResultCode.FORBIDDEN, "auth.login.ip-not-allowed"))
            .when(workspaceIpAllowHook).assertRequestAllowed(101L, "203.0.113.99");

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/sls/order/page");
        request.setRemoteAddr("203.0.113.99");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        ApiLogDraft draft = ApiLogDraft.start(request, "203.0.113.99");

        assertThatThrownBy(() -> invokeInterceptor("/sls/order/page", 7L, "tok-2", "WEB"))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> assertThat(((BizException) ex).getMessageKey()).isEqualTo("auth.login.ip-not-allowed"));

        assertThat(draft.getHeader().actorId()).isEqualTo(7L);
        assertThat(draft.getHeader().actorName()).isEqualTo("测试员");
        assertThat(draft.getHeader().tenantId()).isEqualTo(101L);
    }

    private ApiLogDraft runInterceptor(String path, Long userId, String tokenValue, String deviceType, String remoteIp) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
        request.setRemoteAddr(remoteIp);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        ApiLogDraft draft = ApiLogDraft.start(request, remoteIp);
        invokeInterceptor(path, userId, tokenValue, deviceType);
        return draft;
    }

    private void invokeInterceptor(String path, Long userId, String tokenValue, String deviceType) {
        SaRequest saRequest = mock(SaRequest.class);
        when(saRequest.getRequestPath()).thenReturn(path);
        try (MockedStatic<SaHolder> saHolder = mockStatic(SaHolder.class);
             MockedStatic<StpUtil> stpUtil = mockStatic(StpUtil.class)) {
            saHolder.when(SaHolder::getRequest).thenReturn(saRequest);
            stpUtil.when(StpUtil::getLoginIdAsLong).thenReturn(userId);
            stpUtil.when(StpUtil::getTokenValue).thenReturn(tokenValue);
            stpUtil.when(StpUtil::getLoginDeviceType).thenReturn(deviceType);
            interceptor.auth.run(null);
        }
    }

    private static UserContext baseUser(Long userId) {
        return UserContext.builder()
            .userId(userId)
            .account("tester")
            .realName("测试员")
            .timeZone(TimeZones.DEFAULT_ID)
            .build();
    }
}
