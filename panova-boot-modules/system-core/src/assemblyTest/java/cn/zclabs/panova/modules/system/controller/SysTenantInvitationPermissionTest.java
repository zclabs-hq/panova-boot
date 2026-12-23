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

package cn.zclabs.panova.modules.system.controller;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpLogic;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.exception.ExceptionLogRecorder;
import cn.zclabs.panova.infrastructure.security.satoken.SaTokenExceptionHandler;
import cn.zclabs.panova.modules.system.application.service.SysIdentityBindingService;
import cn.zclabs.panova.modules.system.application.service.SysTenantInvitationService;
import cn.zclabs.panova.modules.system.application.service.SysTenantUserService;
import cn.zclabs.panova.modules.system.application.service.SysUserPreferenceService;
import cn.zclabs.panova.modules.system.application.service.SysUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 确认租户邀请只接受邀请权限，其他权限不能调用邀请管理接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-08
 */
class SysTenantInvitationPermissionTest {

    /** 不写入任何真实邀请，只验证请求是否通过权限检查 */
    private final SysTenantInvitationService invitations = mock(SysTenantInvitationService.class);

    /** 使用真实路由、权限注解和异常处理器的请求入口 */
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var messages = new StaticMessageSource();
        messages.setUseCodeAsDefaultMessage(true);
        new I18nUtils(messages);

        var invitationController = new SysTenantInvitationController(invitations);
        var userController = new SysUserController(mock(SysIdentityBindingService.class), invitations,
            mock(SysTenantUserService.class), mock(SysUserPreferenceService.class), mock(SysUserService.class));
        mvc = MockMvcBuilders.standaloneSetup(invitationController, userController)
            .addInterceptors(new SaInterceptor())
            .setControllerAdvice(new SaTokenExceptionHandler(mock(ExceptionLogRecorder.class)))
            .build();
    }

    @Test
    void invitePermissionAllowsInvitationManagement() throws Exception {
        checkInvitationEndpoints("sys:user:invite", HttpStatus.OK);
    }

    @ParameterizedTest
    @ValueSource(strings = {"sys:user:join", "sys:user:create"})
    void otherPermissionsCannotManageInvitations(String permission) throws Exception {
        checkInvitationEndpoints(permission, HttpStatus.FORBIDDEN);
        verifyNoInteractions(invitations);
    }

    private void checkInvitationEndpoints(String permission, HttpStatus expected) throws Exception {
        StpLogic login = mock(StpLogic.class, CALLS_REAL_METHODS);
        doReturn("7").when(login).getLoginId();
        doReturn(List.of(permission)).when(login).getPermissionList("7");

        String account = "{\"account\":\"fixture_account\"}";
        String invitation = "{\"identityType\":\"ACCOUNT\",\"identifier\":\"fixture_account\"}";
        try (var saManager = mockStatic(SaManager.class, CALLS_REAL_METHODS)) {
            saManager.when(() -> SaManager.getStpLogic("", false)).thenReturn(login);
            for (MockHttpServletRequestBuilder request : List.of(
                post("/sys/tenant-invitation").contentType(MediaType.APPLICATION_JSON).content(invitation),
                post("/sys/user/join").contentType(MediaType.APPLICATION_JSON).content(account),
                post("/sys/tenant-invitation/page").contentType(MediaType.APPLICATION_JSON).content("{}"),
                delete("/sys/tenant-invitation/5"))) {
                mvc.perform(request).andExpect(status().is(expected.value()));
            }
        }
    }
}
