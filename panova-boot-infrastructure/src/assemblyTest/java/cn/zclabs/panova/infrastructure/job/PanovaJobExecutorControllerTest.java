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

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.i18n.I18nTestSupport;
import cn.zclabs.panova.infrastructure.job.protocol.JobLogChunkPayload;
import cn.zclabs.panova.infrastructure.job.protocol.JobProtocolHeaders;
import cn.zclabs.panova.infrastructure.job.protocol.JobProtocolResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证 {@link PanovaJobExecutorController} 的协议端点头校验、3.5.0 动作路由及 {@code isEnd} 字段序列化，
 * 同时覆盖 {@link JobProtocolPathMatcher} 对内部端点的单段放行判断
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
class PanovaJobExecutorControllerTest {

    /**
     * 期望执行器应用名
     */
    private static final String APP_NAME = "panova-boot-executor";

    /**
     * 期望执行器通信令牌
     */
    private static final String TOKEN = "test-executor-token-0123456789abcdef";

    @BeforeEach
    void initializeMessages() {
        I18nTestSupport.initialize();
    }

    @AfterEach
    void clearLocale() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void localizesProtocolResponsesWithoutChangingStatusOrPayloadFields() throws Exception {
        JobExecutorProperties properties = new JobExecutorProperties();
        properties.setAppName(APP_NAME);
        properties.setAccessToken(TOKEN);
        PanovaJobExecutorEngine engine = mock(PanovaJobExecutorEngine.class);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new PanovaJobExecutorController(properties, engine)).build();

        for (String language : new String[]{"zh-CN", "en-US"}) {
            boolean chinese = "zh-CN".equals(language);
            mvc.perform(post("/internal/job-executor/beat").header("Accept-Language", language))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.msg").value(chinese
                    ? "缺少执行器认证信息" : "Executor authentication information is missing"))
                .andExpect(jsonPath("$.data").isEmpty());

            mvc.perform(post("/internal/job-executor/beat")
                    .header("Accept-Language", language)
                    .header(JobProtocolHeaders.ACCESS_TOKEN, TOKEN)
                    .header(JobProtocolHeaders.APP_NAME, APP_NAME))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.msg").value(chinese ? "操作成功" : "Operation successful"));

            mvc.perform(post("/internal/job-executor/trigger")
                    .header("Accept-Language", language)
                    .header(JobProtocolHeaders.ACCESS_TOKEN, TOKEN)
                    .header(JobProtocolHeaders.APP_NAME, APP_NAME))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.msg").value(chinese ? "任务触发参数无效" : "Invalid trigger request"));
        }
        verifyNoInteractions(engine);
    }

    @Test
    void translatesBusinessExceptionsAndHidesRawDiagnosticDetails() {
        PanovaJobExecutorController controller = new PanovaJobExecutorController(
            new JobExecutorProperties(), mock(PanovaJobExecutorEngine.class));
        LocaleContextHolder.setLocale(Locale.US);
        String businessBody = controller.handleException(BizException.i18n("common.field.required", "name")).getBody();
        assertThat(JsonUtils.toObjectNode(businessBody).get("msg").asString())
            .isEqualTo("Executor invocation failed: Please fill in \"name\"");
        String diagnosticBody = controller.handleException(new IllegalStateException("raw-driver-detail")).getBody();
        assertThat(JsonUtils.toObjectNode(diagnosticBody).get("msg").asString())
            .isEqualTo("The system is busy. Please try again later");
    }

    @Test
    void enforcesMethodAndAuthHeadersAndSerializesProtocolPayloads() throws Exception {
        JobExecutorProperties properties = new JobExecutorProperties();
        properties.setEnabled(true);
        properties.setAppName(APP_NAME);
        properties.setAccessToken(TOKEN);

        PanovaJobExecutorEngine engine = mock(PanovaJobExecutorEngine.class);
        when(engine.idleBeat(12)).thenReturn(JobProtocolResponse.success());
        when(engine.trigger(any())).thenReturn(JobProtocolResponse.success());
        when(engine.kill(12)).thenReturn(JobProtocolResponse.success());
        when(engine.readLog(any())).thenReturn(
            JobProtocolResponse.success(new JobLogChunkPayload(1, 2, "a\nb\n", true)));

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new PanovaJobExecutorController(properties, engine)).build();

        // 1. 拒绝非 POST 与缺失或错误的请求头
        mockMvc.perform(get("/internal/job-executor/beat")
                .header(JobProtocolHeaders.ACCESS_TOKEN, TOKEN)
                .header(JobProtocolHeaders.APP_NAME, APP_NAME))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(500));
        mockMvc.perform(post("/internal/job-executor/beat")
                .header(JobProtocolHeaders.ACCESS_TOKEN, "wrong-token")
                .header(JobProtocolHeaders.APP_NAME, APP_NAME))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(500));
        mockMvc.perform(post("/internal/job-executor/beat")
                .header(JobProtocolHeaders.ACCESS_TOKEN, TOKEN)
                .header(JobProtocolHeaders.APP_NAME, "wrong-app"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(500));
        verifyNoInteractions(engine);

        // 2. 路由全部 3.5.0 执行器动作并确保 LogData 使用 isEnd 字段
        mockMvc.perform(post("/internal/job-executor/beat")
                .header(JobProtocolHeaders.ACCESS_TOKEN, TOKEN)
                .header(JobProtocolHeaders.APP_NAME, APP_NAME))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(post("/internal/job-executor/idleBeat")
                .contentType(MediaType.APPLICATION_JSON)
                .header(JobProtocolHeaders.ACCESS_TOKEN, TOKEN)
                .header(JobProtocolHeaders.APP_NAME, APP_NAME)
                .content("{\"jobId\":12}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(post("/internal/job-executor/trigger")
                .contentType(MediaType.APPLICATION_JSON)
                .header(JobProtocolHeaders.ACCESS_TOKEN, TOKEN)
                .header(JobProtocolHeaders.APP_NAME, APP_NAME)
                .content("{\"jobId\":12,\"logId\":99,\"executorHandler\":\"panovaTaskCleanup\",\"glueType\":\"BEAN\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(post("/internal/job-executor/kill")
                .contentType(MediaType.APPLICATION_JSON)
                .header(JobProtocolHeaders.ACCESS_TOKEN, TOKEN)
                .header(JobProtocolHeaders.APP_NAME, APP_NAME)
                .content("{\"jobId\":12}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(200));

        String logJson = mockMvc.perform(post("/internal/job-executor/log")
                .contentType(MediaType.APPLICATION_JSON)
                .header(JobProtocolHeaders.ACCESS_TOKEN, TOKEN)
                .header(JobProtocolHeaders.APP_NAME, APP_NAME)
                .content("{\"logId\":99,\"logDateTime\":1000,\"fromLineNum\":1}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(200))
            .andExpect(jsonPath("$.data.isEnd").value(true))
            .andReturn().getResponse().getContentAsString();

        assertThat(JsonUtils.toObjectNode(logJson).get("data").has("isEnd")).isTrue();
        assertThat(JsonUtils.toObjectNode(logJson).get("data").has("end")).isFalse();

        mockMvc.perform(post("/internal/job-executor/unknown")
                .header(JobProtocolHeaders.ACCESS_TOKEN, TOKEN)
                .header(JobProtocolHeaders.APP_NAME, APP_NAME))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(500));

        verify(engine).idleBeat(12);
        verify(engine).trigger(any());
        verify(engine).kill(12);
        verify(engine).readLog(any());
    }

    @Test
    void matchesSingleSegmentInternalProtocolPathsOnly() {
        MockHttpServletRequest executorTrigger = new MockHttpServletRequest("POST", "/internal/job-executor/trigger");
        executorTrigger.setServletPath("/internal/job-executor/trigger");
        assertThat(JobProtocolPathMatcher.matches(executorTrigger)).isTrue();

        MockHttpServletRequest nestedExecutor = new MockHttpServletRequest("POST", "/internal/job-executor/a/b");
        nestedExecutor.setServletPath("/internal/job-executor/a/b");
        assertThat(JobProtocolPathMatcher.matches(nestedExecutor)).isFalse();

        MockHttpServletRequest alarmBridge = new MockHttpServletRequest("POST", "/internal/job-bridge/alarm");
        alarmBridge.setServletPath("/internal/job-bridge/alarm");
        assertThat(JobProtocolPathMatcher.matches(alarmBridge)).isTrue();

        MockHttpServletRequest management = new MockHttpServletRequest("POST", "/job/management/tasks/page");
        management.setServletPath("/job/management/tasks/page");
        assertThat(JobProtocolPathMatcher.matches(management)).isFalse();
    }
}
