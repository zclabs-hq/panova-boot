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

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaCheckRole;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.web.mvc.WebMvcInterceptorConfiguration;
import cn.zclabs.panova.modules.system.application.service.SysOAuthLoginService;
import cn.zclabs.panova.modules.system.application.service.SysSettingRuntimeService;
import cn.zclabs.panova.modules.system.application.service.SysSettingValueService;
import cn.zclabs.panova.modules.system.infrastructure.capability.CapabilityRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证 {@code GET /sys/setting-runtime/capabilities} 返回结构、空列表默认值与免登录放行
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
class SysSettingRuntimeControllerTest {

    /** 能力注册表桩对象 */
    private CapabilityRegistry capabilityRegistry;

    /** 独立控制器 MockMvc 客户端 */
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        StaticMessageSource messages = new StaticMessageSource();
        messages.setUseCodeAsDefaultMessage(true);
        new I18nUtils(messages);

        capabilityRegistry = mock(CapabilityRegistry.class);
        SysSettingRuntimeService runtimeService = new SysSettingRuntimeService(
            capabilityRegistry,
            mock(SysOAuthLoginService.class),
            mock(SysSettingValueService.class));
        SysSettingRuntimeController controller = new SysSettingRuntimeController(runtimeService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    @SuppressWarnings("unchecked")
    void returnsModulesAndPluginsWithStableEnvelopeWithoutSensitiveFields() throws Exception {
        when(capabilityRegistry.modules()).thenReturn(List.of("job", "open", "workflow"));
        when(capabilityRegistry.plugins()).thenReturn(List.of("file-storage-local", "workflow-engine-builtin"));

        MvcResult result = mockMvc.perform(get("/sys/setting-runtime/capabilities")
                .accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(ResultCode.SUCCESS.getCode()))
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.modules[0]").value("job"))
            .andExpect(jsonPath("$.data.modules[1]").value("open"))
            .andExpect(jsonPath("$.data.modules[2]").value("workflow"))
            .andExpect(jsonPath("$.data.plugins[0]").value("file-storage-local"))
            .andExpect(jsonPath("$.data.plugins[1]").value("workflow-engine-builtin"))
            .andReturn();

        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        Map<String, Object> root = JsonUtils.toObjectMap(body);
        Map<String, Object> data = (Map<String, Object>) root.get("data");
        assertThat(data).containsOnlyKeys("modules", "plugins");
    }

    @Test
    void returnsEmptyListsWhenNoOptionalModulesOrPluginsEnabled() throws Exception {
        when(capabilityRegistry.modules()).thenReturn(List.of());
        when(capabilityRegistry.plugins()).thenReturn(List.of());

        mockMvc.perform(get("/sys/setting-runtime/capabilities")
                .accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(ResultCode.SUCCESS.getCode()))
            .andExpect(jsonPath("$.data.modules").isArray())
            .andExpect(jsonPath("$.data.modules").isEmpty())
            .andExpect(jsonPath("$.data.plugins").isArray())
            .andExpect(jsonPath("$.data.plugins").isEmpty());
    }

    @Test
    void capabilitiesEndpointIsPublicAndRequiresNoPermissionAnnotations() throws NoSuchMethodException {
        RequestMapping classMapping = SysSettingRuntimeController.class.getAnnotation(RequestMapping.class);
        Method method = SysSettingRuntimeController.class.getMethod("getCapabilities");
        GetMapping methodMapping = method.getAnnotation(GetMapping.class);

        String endpointPath = classMapping.value()[0] + methodMapping.value()[0];
        assertThat(endpointPath).isEqualTo("/sys/setting-runtime/capabilities");
        assertThat(WebMvcInterceptorConfiguration.SETTING_PUBLIC_PATH_PATTERNS).contains(endpointPath);

        assertThat(SysSettingRuntimeController.class.getAnnotation(SaCheckLogin.class)).isNull();
        assertThat(SysSettingRuntimeController.class.getAnnotation(SaCheckPermission.class)).isNull();
        assertThat(SysSettingRuntimeController.class.getAnnotation(SaCheckRole.class)).isNull();
        assertThat(method.getAnnotation(SaCheckLogin.class)).isNull();
        assertThat(method.getAnnotation(SaCheckPermission.class)).isNull();
        assertThat(method.getAnnotation(SaCheckRole.class)).isNull();
    }
}
