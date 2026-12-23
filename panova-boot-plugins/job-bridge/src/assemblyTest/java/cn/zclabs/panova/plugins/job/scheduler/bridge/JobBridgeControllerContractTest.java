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

package cn.zclabs.panova.plugins.job.scheduler.bridge;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpLogic;
import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.common.enums.DataScopeType;
import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.datascope.DataScopeAction;
import cn.zclabs.panova.infrastructure.datascope.DataScopeRuntimeProvider;
import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeAssignment;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.job.JobProtocolPathMatcher;
import cn.zclabs.panova.infrastructure.log.LogDispatcher;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.log.capture.ApiPayloadCapturer;
import cn.zclabs.panova.infrastructure.log.exception.ExceptionLogRecorder;
import cn.zclabs.panova.infrastructure.web.mvc.GlobalExceptionHandler;
import cn.zclabs.panova.modules.system.api.message.SysMessageApi;
import cn.zclabs.panova.modules.system.api.message.dto.MessageSendCommandDTO;
import cn.zclabs.panova.plugins.job.scheduler.bridge.client.JobBridgeClient;
import cn.zclabs.panova.plugins.job.scheduler.bridge.config.JobBridgeProperties;
import cn.zclabs.panova.plugins.job.scheduler.bridge.controller.JobAlarmBridgeController;
import cn.zclabs.panova.plugins.job.scheduler.bridge.controller.JobBridgeHandlerMappingRegistrar;
import cn.zclabs.panova.plugins.job.scheduler.bridge.controller.JobCodeBridgeController;
import cn.zclabs.panova.plugins.job.scheduler.bridge.controller.JobExecutionBridgeController;
import cn.zclabs.panova.plugins.job.scheduler.bridge.controller.JobExecutorBridgeController;
import cn.zclabs.panova.plugins.job.scheduler.bridge.controller.JobOverviewBridgeController;
import cn.zclabs.panova.plugins.job.scheduler.bridge.controller.JobTaskBridgeController;
import cn.zclabs.panova.plugins.job.scheduler.bridge.scope.JobBridgeScopeHeader;
import cn.zclabs.panova.plugins.job.scheduler.bridge.scope.JobBridgeScopeSerializer;
import cn.zclabs.panova.plugins.job.scheduler.bridge.spi.JobDataResourceProvider;
import cn.zclabs.panova.plugins.job.scheduler.bridge.spi.JobMessageSceneProvider;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.PropertyPlaceholderAutoConfiguration;
import org.springframework.boot.http.converter.autoconfigure.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.validation.beanvalidation.MethodValidationPostProcessor;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证 {@link JobBridgeAutoConfiguration} 开关装配、MVC 路由挂载、权限与参数校验、
 * 内网代理头透传、操作审计及告警回调密钥校验
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
class JobBridgeControllerContractTest {

    /**
     * 测试使用的内网共享密钥
     */
    private static final String INTERNAL_TOKEN = "bridge-test-internal-token-0123456789abcdef";

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void disablesPluginBeansWhenSwitchIsFalse() {
        new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                PropertyPlaceholderAutoConfiguration.class,
                HttpMessageConvertersAutoConfiguration.class,
                WebMvcAutoConfiguration.class,
                JobBridgeAutoConfiguration.class))
            .withUserConfiguration(BridgeStubInfrastructureConfiguration.class)
            .withPropertyValues("panova.plugins.job-bridge.enabled=false")
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).doesNotHaveBean(JobBridgeAutoConfiguration.class);
                assertThat(context).doesNotHaveBean(JobDataResourceProvider.class);
                assertThat(context).doesNotHaveBean(JobMessageSceneProvider.class);
                assertThat(context).doesNotHaveBean(JobOverviewBridgeController.class);
                assertThat(context).doesNotHaveBean(JobBridgeHandlerMappingRegistrar.class);
            });
    }

    @Test
    void registersEndpointsEnforcesPermissionsValidatesRequestsAuditsWritesAndHandlesAlarmCallback() throws Exception {
        List<String> paths = new CopyOnWriteArrayList<>();
        AtomicReference<String> lastTokenHeader = new AtomicReference<>();
        AtomicReference<String> lastRequestBody = new AtomicReference<>();
        AtomicReference<String> lastAcceptLang = new AtomicReference<>();
        AtomicInteger groupCreateCounter = new AtomicInteger(0);
        AtomicReference<String> killMode = new AtomicReference<>("ok");

        HttpServer mockServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        mockServer.createContext("/job/management/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            paths.add(path);
            lastTokenHeader.set(exchange.getRequestHeaders().getFirst(JobBridgeClient.INTERNAL_TOKEN_HEADER));
            lastAcceptLang.set(exchange.getRequestHeaders().getFirst(HttpHeaders.ACCEPT_LANGUAGE));
            lastRequestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));

            int httpStatus = 200;
            String body;
            if ("/job/management/overview".equals(path)) {
                body = "{\"code\":20000,\"data\":{\"jobInfoCount\":4,\"jobLogCount\":9,\"jobLogSuccessCount\":8,\"executorCount\":2},\"message\":\"success\",\"success\":true}";
            } else if ("/job/management/groups/7".equals(path)) {
                body = "{\"code\":20000,\"data\":{\"id\":7,\"appname\":\"panova-boot-executor\",\"name\":\"Default\",\"addressType\":0,\"accessTokenFlag\":true,\"registryList\":[],\"version\":3},\"message\":\"success\",\"success\":true}";
            } else if ("/job/management/groups/create".equals(path)) {
                groupCreateCounter.incrementAndGet();
                body = "{\"code\":20000,\"data\":42,\"message\":\"success\",\"success\":true}";
            } else if ("/job/management/jobs/create".equals(path)) {
                body = "{\"code\":20000,\"data\":\"88\",\"message\":\"success\",\"success\":true}";
            } else if ("/job/management/groups/99/delete".equals(path)) {
                httpStatus = 409;
                body = "{\"code\":40900,\"message\":\"Group has tasks\",\"success\":false}";
            } else if ("/job/management/groups/77/update".equals(path)) {
                httpStatus = 400;
                body = "{\"code\":40008,\"message\":\"This data has changed. Refresh and try again\",\"success\":false}";
            } else if ("/job/management/jobs/55/delete".equals(path)) {
                httpStatus = 400;
                body = "{\"code\":40008,\"message\":\"This data has changed. Refresh and try again\",\"success\":false}";
            } else if ("/job/management/logs/12/kill".equals(path)) {
                if ("drop".equals(killMode.get())) {
                    exchange.close();
                    return;
                }
                body = "{\"code\":20000,\"message\":\"success\",\"success\":true}";
            } else {
                httpStatus = 404;
                body = "{\"code\":40400,\"message\":\"Not found\",\"success\":false}";
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);
            exchange.sendResponseHeaders(httpStatus, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        mockServer.start();

        try {
            String serverUrl = "http://127.0.0.1:" + mockServer.getAddress().getPort();
            new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                    PropertyPlaceholderAutoConfiguration.class,
                    HttpMessageConvertersAutoConfiguration.class,
                    WebMvcAutoConfiguration.class,
                    JobBridgeAutoConfiguration.class))
                .withUserConfiguration(BridgeStubInfrastructureConfiguration.class)
                .withPropertyValues(
                    "panova.plugins.job-bridge.enabled=true",
                    "panova.plugins.job-bridge.server-url=" + serverUrl,
                    "panova.plugins.job-bridge.internal-token=" + INTERNAL_TOKEN,
                    "panova.plugins.job-bridge.timeout-seconds=5")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(JobBridgeProperties.class);
                    assertThat(context).hasSingleBean(JobOverviewBridgeController.class);
                    assertThat(context).hasSingleBean(JobExecutorBridgeController.class);
                    assertThat(context).hasSingleBean(JobTaskBridgeController.class);
                    assertThat(context).hasSingleBean(JobExecutionBridgeController.class);
                    assertThat(context).hasSingleBean(JobCodeBridgeController.class);
                    assertThat(context).hasSingleBean(JobAlarmBridgeController.class);

                    MockMvc mockMvc = MockMvcBuilders.webAppContextSetup((WebApplicationContext) context).build();
                    LogDispatcher logDispatcher = context.getBean(LogDispatcher.class);
                    SysMessageApi sysMessageApi = context.getBean(SysMessageApi.class);
                    when(sysMessageApi.send(any(MessageSendCommandDTO.class))).thenReturn(1L);

                    UserContextHolder.set(UserContext.builder()
                        .userId(1L)
                        .account("admin")
                        .timeZone(TimeZones.DEFAULT_ID)
                        .session(UserContext.Session.workspace(null))
                        .build());

                    StpLogic previousLogic = StpUtil.getStpLogic();
                    AtomicBoolean denyExecutorCreate = new AtomicBoolean(false);
                    StpLogic mockLogic = mock(StpLogic.class);
                    when(mockLogic.getLoginType()).thenReturn(StpUtil.TYPE);
                    when(mockLogic.isLogin()).thenReturn(true);
                    doNothing().when(mockLogic).checkLogin();
                    when(mockLogic.hasPermission(JobBridgeScopeSerializer.EXECUTOR_UPDATE_PERMISSION)).thenReturn(true);
                    when(mockLogic.hasPermission("job:glue:save")).thenReturn(false);
                    doAnswer(invocation -> {
                        Object[] args = invocation.getArguments();
                        if (denyExecutorCreate.get() && args != null && args.length > 0
                                && "job:executor:create".equals(args[0])) {
                            throw new NotPermissionException("job:executor:create");
                        }
                        return null;
                    }).when(mockLogic).checkPermissionAnd(any());
                    doAnswer(_ -> null).when(mockLogic).checkPermissionOr(any());

                    try {
                        StpUtil.setStpLogic(mockLogic);

                        // 0. 校验未登录拦截与 /job/management/** 访问拒绝
                        doThrow(new NotLoginException("未登录", StpUtil.TYPE, NotLoginException.NOT_TOKEN))
                            .when(mockLogic).checkLogin();
                        mockMvc.perform(post("/job/management/overview"))
                            .andExpect(status().isUnauthorized())
                            .andExpect(jsonPath("$.code").value(ResultCode.UNAUTHORIZED.getCode()));
                        doNothing().when(mockLogic).checkLogin();

                        // 1. 校验概述代理及内部协议请求头透传
                        mockMvc.perform(post("/job/management/overview").header(HttpHeaders.ACCEPT_LANGUAGE, "zh-CN"))
                            .andExpect(status().isOk())
                            .andExpect(jsonPath("$.code").value(ResultCode.SUCCESS.getCode()))
                            .andExpect(jsonPath("$.data.jobInfoCount").value(4));
                        assertThat(lastTokenHeader.get()).isEqualTo(INTERNAL_TOKEN);
                        assertThat(lastAcceptLang.get()).isEqualTo("zh-CN");
                        JobBridgeScopeHeader decodedScope = JsonUtils.fromJson(
                            JsonUtils.toObjectNode(lastRequestBody.get()).get("scope").toString(),
                            JobBridgeScopeHeader.class);
                        assertThat(decodedScope).isNotNull();
                        assertThat(decodedScope.canUseExternalTriggerAddress()).isTrue();

                        // 2. 校验 SaCheckPermission 注解鉴权与 @Valid / @Min 校验在注册路由上生效
                        denyExecutorCreate.set(true);
                        mockMvc.perform(post("/job/management/groups/create")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"appname\":\"app-1\",\"name\":\"Demo\",\"addressType\":0}"))
                            .andExpect(status().isForbidden())
                            .andExpect(jsonPath("$.code").value(ResultCode.API_PERMISSION_DENIED.getCode()));

                        denyExecutorCreate.set(false);
                        mockMvc.perform(post("/job/management/groups/create")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                            .andExpect(status().isBadRequest())
                            .andExpect(jsonPath("$.code").value(ResultCode.BAD_REQUEST.getCode()));
                        mockMvc.perform(post("/job/management/groups/0/delete")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"version\":0}"))
                            .andExpect(status().isBadRequest())
                            .andExpect(jsonPath("$.code").value(ResultCode.BAD_REQUEST.getCode()));
                        mockMvc.perform(post("/job/management/groups/99/delete")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                            .andExpect(status().isBadRequest())
                            .andExpect(jsonPath("$.code").value(ResultCode.BAD_REQUEST.getCode()));
                        mockMvc.perform(post("/job/management/jobs/55/delete")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"version\":-1}"))
                            .andExpect(status().isBadRequest())
                            .andExpect(jsonPath("$.code").value(ResultCode.BAD_REQUEST.getCode()));

                        // 2.1 分组详情接口返回版本号
                        mockMvc.perform(post("/job/management/groups/7"))
                            .andExpect(status().isOk())
                            .andExpect(jsonPath("$.code").value(ResultCode.SUCCESS.getCode()))
                            .andExpect(jsonPath("$.data.version").value(3));

                        // 3. 创建分组记录审计并返回 R<Void>
                        mockMvc.perform(post("/job/management/groups/create")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"appname\":\"panova-boot-executor\",\"name\":\"Default\",\"addressType\":0,\"accessToken\":\"0123456789abcdef0123456789abcdef\"}"))
                            .andExpect(status().isOk())
                            .andExpect(jsonPath("$.code").value(ResultCode.SUCCESS.getCode()));
                        assertThat(groupCreateCounter.get()).isEqualTo(1);
                        verify(logDispatcher).dispatchOperation(
                            org.mockito.ArgumentMatchers.argThat(event ->
                                "42".equals(event.bizId()) && "job.operation.executor.create".equals(event.content())));

                        // 4. 透传远端 409 与 40008 失败响应，不记录成功审计，并确认删除携带 version
                        mockMvc.perform(post("/job/management/groups/99/delete")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"version\":2}"))
                            .andExpect(status().isConflict())
                            .andExpect(jsonPath("$.code").value(40900))
                            .andExpect(jsonPath("$.message").value("Group has tasks"));
                        assertThat(JsonUtils.toObjectNode(lastRequestBody.get()).get("payload").get("version").intValue())
                            .isEqualTo(2);

                        mockMvc.perform(post("/job/management/groups/77/update")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"appname\":\"panova-boot-executor\",\"name\":\"Default\",\"addressType\":0,\"version\":1}"))
                            .andExpect(status().isBadRequest())
                            .andExpect(jsonPath("$.code").value(40008))
                            .andExpect(jsonPath("$.message").value("This data has changed. Refresh and try again"));
                        verify(logDispatcher, org.mockito.Mockito.never()).dispatchOperation(
                            org.mockito.ArgumentMatchers.argThat(event ->
                                "77".equals(event.bizId()) && "job.operation.executor.update".equals(event.content())));

                        mockMvc.perform(post("/job/management/jobs/55/delete")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"version\":0}"))
                            .andExpect(status().isBadRequest())
                            .andExpect(jsonPath("$.code").value(40008));
                        assertThat(JsonUtils.toObjectNode(lastRequestBody.get()).get("payload").get("version").intValue())
                            .isZero();
                        verify(logDispatcher, org.mockito.Mockito.never()).dispatchOperation(
                            org.mockito.ArgumentMatchers.argThat(event ->
                                "55".equals(event.bizId()) && "job.operation.task.remove".equals(event.content())));

                        // 5. 创建非 BEAN 任务但缺少 job:glue:save 时本地拦截，不触发远端调用
                        String nonBeanPayload = """
                            {"jobGroup":1,"name":"Script","author":"Panova","scheduleType":"NONE","misfireStrategy":"DO_NOTHING","executorRouteStrategy":"FIRST","executorBlockStrategy":"SERIAL_EXECUTION","glueType":"GLUE_SHELL"}
                            """;
                        mockMvc.perform(post("/job/management/jobs/create")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(nonBeanPayload))
                            .andExpect(status().isBadRequest())
                            .andExpect(jsonPath("$.message").value("job.management.glue-create-denied"));
                        assertThat(paths).doesNotContain("/job/management/jobs/create");

                        // 6. 终止任务成功与连接断开（kill-pending）审计验证
                        mockMvc.perform(post("/job/management/logs/12/kill"))
                            .andExpect(status().isOk())
                            .andExpect(jsonPath("$.code").value(ResultCode.SUCCESS.getCode()));
                        verify(logDispatcher).dispatchOperation(
                            org.mockito.ArgumentMatchers.argThat(event ->
                                "12".equals(event.bizId()) && "job.operation.execution.kill".equals(event.content())));

                        killMode.set("drop");
                        mockMvc.perform(post("/job/management/logs/12/kill"))
                            .andExpect(status().isOk())
                            .andExpect(jsonPath("$.code").value(ResultCode.JOB_KILL_OUTCOME_UNKNOWN.getCode()))
                            .andExpect(jsonPath("$.message").value("job.management.pending"));
                        verify(logDispatcher).dispatchOperation(
                            org.mockito.ArgumentMatchers.argThat(event ->
                                "12".equals(event.bizId()) && "job.operation.execution.kill-pending".equals(event.content())));

                        // 7. 告警回调端到端校验, 缺/错令牌拒绝 401, 正确令牌投递消息中心
                        String alarmJson = """
                            {"executionId":88,"taskId":5,"taskDesc":"Daily","executorName":"Exec","alarmEmails":["ops@example.com","ops@example.com"],"alarmContent":"Timeout"}
                            """;
                        mockMvc.perform(post("/internal/job-bridge/alarm")
                                .header(JobBridgeClient.INTERNAL_TOKEN_HEADER, "wrong")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(alarmJson))
                            .andExpect(status().isUnauthorized());
                        verifyNoInteractions(sysMessageApi);

                        mockMvc.perform(post("/internal/job-bridge/alarm")
                                .header(JobBridgeClient.INTERNAL_TOKEN_HEADER, INTERNAL_TOKEN)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(alarmJson))
                            .andExpect(status().isOk())
                            .andExpect(jsonPath("$.code").value(ResultCode.SUCCESS.getCode()));
                        ArgumentCaptor<MessageSendCommandDTO> cmdCaptor = ArgumentCaptor.forClass(MessageSendCommandDTO.class);
                        verify(sysMessageApi).send(cmdCaptor.capture());
                        assertThat(cmdCaptor.getValue().sceneCode()).isEqualTo("job.task.failed");
                        assertThat(cmdCaptor.getValue().bizKey()).isEqualTo("job-alarm:88");
                        assertThat(cmdCaptor.getValue().receivers()).hasSize(1);
                        assertThat(cmdCaptor.getValue().receivers().getFirst().channel()).isEqualTo(MessageChannel.EMAIL);
                    } finally {
                        StpUtil.setStpLogic(previousLogic);
                    }
                });
        } finally {
            mockServer.stop(0);
        }
    }

    /**
     * 为桥接测试提供最小化的基础设施与鉴权异常拦截桩
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @Configuration(proxyBeanMethods = false)
    @Import(SaPermissionAdvice.class)
    static class BridgeStubInfrastructureConfiguration implements WebMvcConfigurer {

        @Override
        public void addInterceptors(InterceptorRegistry registry) {
            registry.addInterceptor(new SaInterceptor(_ -> StpUtil.checkLogin()))
                .addPathPatterns("/**")
                .excludePathPatterns(JobProtocolPathMatcher.PUBLIC_PATH_PATTERNS);
        }

        @Bean
        MessageSource messageSource() {
            StaticMessageSource source = new StaticMessageSource();
            source.setUseCodeAsDefaultMessage(true);
            new I18nUtils(source);
            return source;
        }

        @Bean
        LogDispatcher logDispatcher() {
            return mock(LogDispatcher.class);
        }

        @Bean
        OperationLogRecorder operationLogRecorder(LogDispatcher logDispatcher, MessageSource messageSource) {
            return new OperationLogRecorder(logDispatcher, messageSource);
        }

        @Bean
        DataScopeRuntimeProvider dataScopeRuntimeProvider() {
            DataScopeRuntimeProvider provider = mock(DataScopeRuntimeProvider.class);
            when(provider.listAssignments(anyString(), any(DataScopeAction.class))).thenReturn(List.of(
                new DataScopeAssignment(DataScopeType.ALL, List.of(), null)));
            return provider;
        }

        @Bean
        SysMessageApi sysMessageApi() {
            return mock(SysMessageApi.class);
        }

        @Bean
        LocalValidatorFactoryBean defaultValidator() {
            return new LocalValidatorFactoryBean();
        }

        @Bean
        static MethodValidationPostProcessor methodValidationPostProcessor() {
            return new MethodValidationPostProcessor();
        }

        @Bean
        GlobalExceptionHandler globalExceptionHandler() {
            return new GlobalExceptionHandler(mock(ExceptionLogRecorder.class), mock(ApiPayloadCapturer.class));
        }
    }

    /**
     * 补充测试上下文中 Sa-Token 权限异常向 403 响应的映射
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @RestControllerAdvice
    static class SaPermissionAdvice {

        @ExceptionHandler(NotLoginException.class)
        ResponseEntity<R<Void>> unauthorized(NotLoginException ex) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.UNAUTHORIZED)
                .body(R.fail(ResultCode.UNAUTHORIZED, ex.getMessage()));
        }

        @ExceptionHandler(NotPermissionException.class)
        ResponseEntity<R<Void>> forbidden(NotPermissionException ex) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.FORBIDDEN)
                .body(R.fail(ResultCode.API_PERMISSION_DENIED, ex.getMessage()));
        }
    }
}
