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

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.capture.ApiPayloadCapturer;
import cn.zclabs.panova.infrastructure.log.exception.ExceptionLogRecorder;
import cn.zclabs.panova.infrastructure.web.mvc.GlobalExceptionHandler;
import cn.zclabs.panova.modules.system.application.guard.TenantMemberGuard;
import cn.zclabs.panova.modules.system.application.service.SysIdentityBindingService;
import cn.zclabs.panova.modules.system.application.service.SysTenantInvitationService;
import cn.zclabs.panova.modules.system.application.service.SysTenantUserService;
import cn.zclabs.panova.modules.system.application.service.SysUserPreferenceService;
import cn.zclabs.panova.modules.system.application.service.SysUserService;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserVO;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 用户详情保留租户访问校验，缺失数据按资源不存在响应并翻译提示
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@ExtendWith(MockitoExtension.class)
class SysUserDetailTest {

    @Mock
    private SysUserRepository repository;

    @Mock
    private TenantMemberGuard tenantMemberGuard;

    @InjectMocks
    private SysUserService service;

    /** 经过真实 Controller、Service 和异常处理器的请求入口 */
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        WorkspaceTestSupport.enter(null);
        var messages = new ResourceBundleMessageSource();
        messages.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        messages.setDefaultEncoding("UTF-8");
        new I18nUtils(messages);
        var controller = new SysUserController(mock(SysIdentityBindingService.class),
            mock(SysTenantInvitationService.class), mock(SysTenantUserService.class),
            mock(SysUserPreferenceService.class), service);
        mvc = MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new GlobalExceptionHandler(mock(ExceptionLogRecorder.class), mock(ApiPayloadCapturer.class)))
            .build();
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
        LocaleContextHolder.resetLocaleContext();
    }

    @ParameterizedTest
    @CsvSource({
        "zh-CN, 用户不存在或已被删除，请刷新后重试",
        "en-US, The user does not exist or has been deleted. Refresh and try again"
    })
    void missingPlatformUserReturnsLocalized404(String language, String message) throws Exception {
        mvc.perform(get("/sys/user/404").header("Accept-Language", language))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value(ResultCode.NOT_FOUND.getCode()))
            .andExpect(jsonPath("$.message").value(message));
    }

    @Test
    void existingUserStillReturnsTheDetails() throws Exception {
        when(repository.findVOById(7L)).thenReturn(SysUserVO.builder().id(7L).account("test-user").build());
        mvc.perform(get("/sys/user/7"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.account").value("test-user"));
    }

    @Test
    void tenantBoundaryIsCheckedBeforeLookingUpGlobalUserDetails() throws Exception {
        WorkspaceTestSupport.enter(7L);
        doThrow(BizException.i18n(ResultCode.NOT_FOUND, "system.user.not-found"))
            .when(tenantMemberGuard).assertCurrentTenantMember(9L);
        mvc.perform(get("/sys/user/9").header("Accept-Language", "en-US"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("The user does not exist or has been deleted. Refresh and try again"));
        verifyNoInteractions(repository);
    }

    @Test
    void tenantMembershipDoesNotTurnMissingUserDataIntoSuccess() throws Exception {
        WorkspaceTestSupport.enter(7L);
        mvc.perform(get("/sys/user/404"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value(ResultCode.NOT_FOUND.getCode()));
    }
}
