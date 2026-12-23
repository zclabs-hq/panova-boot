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

package cn.zclabs.panova.infrastructure.web.mvc;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.zclabs.panova.infrastructure.i18n.I18nTestSupport;
import cn.zclabs.panova.infrastructure.log.capture.ApiPayloadCapturer;
import cn.zclabs.panova.infrastructure.log.exception.ExceptionLogRecorder;
import cn.zclabs.panova.infrastructure.security.satoken.SaTokenExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.config.annotation.DelegatingWebMvcConfiguration;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证白名单留空时不影响同源请求，配置白名单后仅对匹配的来源放行跨域请求
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-11
 */
class WebMvcConfigurationCorsTest {

    /**
     * 供跨域配置测试使用的接口路径
     */
    private static final String PROBE_PATH = "/cors-probe";

    /**
     * 只加载 MVC 配置和测试控制器，不启动完整应用
     */
    private final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
        .withUserConfiguration(DelegatingWebMvcConfiguration.class, WebMvcConfiguration.class, ProbeController.class);

    @Test
    void emptyAllowlistKeepsSameOriginRequestsWorking() {
        contextRunner.withPropertyValues("panova.web.cors.allowed-origins=").run(context -> {
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).build();

            mvc.perform(get(PROBE_PATH))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
            mvc.perform(options(PROBE_PATH)
                    .header(HttpHeaders.ORIGIN, "https://admin.example.com")
                    .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
        });
    }

    @Test
    void protectedRoutesRejectPreflightsWithoutAnAllowlist() {
        ExceptionLogRecorder recorder = mock(ExceptionLogRecorder.class);
        protectedRoutes(recorder, "").run(context -> {
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).build();
            mvc.perform(preflight("https://other.example.com"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS));
            verifyNoInteractions(recorder);
            mvc.perform(post(PROBE_PATH + "/page")).andExpect(status().isUnauthorized());
        });
    }

    @Test
    void protectedRoutesOnlySkipAuthenticationForCorsPreflights() {
        ExceptionLogRecorder recorder = mock(ExceptionLogRecorder.class);
        String allowedOrigin = "https://admin.example.com";
        protectedRoutes(recorder, allowedOrigin).run(context -> {
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).build();
            mvc.perform(preflight("https://other.example.com"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS));
            mvc.perform(preflight(allowedOrigin))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, allowedOrigin))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
            verifyNoInteractions(recorder);

            mvc.perform(options(PROBE_PATH + "/page")).andExpect(status().isUnauthorized());
            mvc.perform(options(PROBE_PATH + "/page").header(HttpHeaders.ORIGIN, allowedOrigin))
                .andExpect(status().isUnauthorized());
            mvc.perform(post(PROBE_PATH + "/page").header(HttpHeaders.ORIGIN, allowedOrigin))
                .andExpect(status().isUnauthorized());
        });
    }

    @Test
    void configuredAllowlistPermitsOnlyMatchingOrigins() {
        String allowedOrigin = "https://admin.example.com";
        contextRunner.withPropertyValues("panova.web.cors.allowed-origins=" + allowedOrigin).run(context -> {
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).build();

            mvc.perform(get(PROBE_PATH).header(HttpHeaders.ORIGIN, allowedOrigin))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, allowedOrigin))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, HttpHeaders.CONTENT_DISPOSITION));
            mvc.perform(get(PROBE_PATH).header(HttpHeaders.ORIGIN, "https://other.example.com"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
        });
    }

    private WebApplicationContextRunner protectedRoutes(ExceptionLogRecorder recorder, String allowedOrigin) {
        I18nTestSupport.initialize();
        return contextRunner.withPropertyValues("panova.web.cors.allowed-origins=" + allowedOrigin)
            .withUserConfiguration(WebMvcInterceptorConfiguration.class, RequestContextInterceptor.class)
            .withBean("saInterceptor", SaInterceptor.class, () -> new SaInterceptor(_ -> {
                throw new NotLoginException("未提供令牌", "login", NotLoginException.NOT_TOKEN);
            }))
            .withBean("saAnnotationInterceptor", SaInterceptor.class, SaInterceptor::new)
            .withBean(SaTokenExceptionHandler.class, () -> new SaTokenExceptionHandler(recorder))
            .withBean(GlobalExceptionHandler.class,
                () -> new GlobalExceptionHandler(recorder, mock(ApiPayloadCapturer.class)));
    }

    private static MockHttpServletRequestBuilder preflight(String origin) {
        return options(PROBE_PATH + "/page")
            .header(HttpHeaders.ORIGIN, origin)
            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization,content-type");
    }

    /**
     * 提供不依赖业务服务的测试接口
     *
     * @since 1.0.0 - 2026-01-11
     */
    @TestComponent
    @RestController
    static class ProbeController {

        @GetMapping(PROBE_PATH)
        String probe() {
            return "ok";
        }

        @PostMapping(PROBE_PATH + "/page")
        String page() {
            return "ok";
        }
    }
}
