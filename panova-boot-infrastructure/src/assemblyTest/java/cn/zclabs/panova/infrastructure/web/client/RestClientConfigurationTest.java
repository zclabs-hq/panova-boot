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

package cn.zclabs.panova.infrastructure.web.client;

import cn.zclabs.panova.infrastructure.log.LogDispatcher;
import cn.zclabs.panova.infrastructure.log.capture.ApiPayloadCapturer;
import cn.zclabs.panova.infrastructure.log.capture.OutboundApiLogInterceptor;
import cn.zclabs.panova.infrastructure.log.LogProperties;
import cn.zclabs.panova.infrastructure.log.exception.ExceptionLogRecorder;
import cn.zclabs.panova.plugins.log.storage.api.dto.ApiLogEventDTO;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogApiDirection;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.restclient.RestClientCustomizer;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * Spring 管理的 RestClient.Builder 只会挂一套出站拦截器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-11
 */
class RestClientConfigurationTest {

    @Test
    void springManagedBuilderAppliesSingleCustomizerAndRecordsOutbound() {
        LogDispatcher logDispatcher = mock(LogDispatcher.class);
        new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(RestClientAutoConfiguration.class))
            .withUserConfiguration(RestClientConfiguration.class, TestConfig.class)
            .withBean(LogDispatcher.class, () -> logDispatcher)
            .run(context -> {
                assertEquals(1, context.getBeansOfType(OutboundApiLogInterceptor.class).size());
                assertTrue(context.containsBean("outboundApiLogRestClientCustomizer"));
                assertFalse(context.getBeansOfType(RestClientCustomizer.class).isEmpty());
                RestClient.Builder builder = context.getBean(RestClient.Builder.class);
                MockClientHttpRequest request = new MockClientHttpRequest(HttpMethod.GET, URI.create("http://peer.example/api"));
                MockClientHttpResponse response = new MockClientHttpResponse("{\"ok\":true}".getBytes(), HttpStatus.OK);
                response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
                request.setResponse(response);
                RestClient client = builder.requestFactory((uri, method) -> request).build();
                client.get()
                    .uri("http://peer.example/api")
                    .header("Authorization", "secret")
                    .header("Cookie", "sid=1")
                    .header("Content-Type", "application/json")
                    .retrieve()
                    .toBodilessEntity();
                request.getBody().close();
                org.mockito.ArgumentCaptor<ApiLogEventDTO> captor = org.mockito.ArgumentCaptor.forClass(ApiLogEventDTO.class);
                verify(logDispatcher, times(1)).dispatchApi(captor.capture());
                ApiLogEventDTO event = captor.getValue();
                assertEquals(LogApiDirection.OUTBOUND, event.direction());
                assertFalse(event.requestHeaders().containsKey("Authorization"));
                assertFalse(event.requestHeaders().containsKey("Cookie"));
            });
    }

    /**
     * 出站拦截器依赖
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @Configuration(proxyBeanMethods = false)
    static class TestConfig {

        /**
         * 日志配置
         *
         * @return {@link LogProperties} 配置
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-11
         */
        @Bean
        LogProperties logProperties() {
            return new LogProperties();
        }

        /**
         * 正文脱敏
         *
         * @param properties 配置
         * @return {@link ApiPayloadCapturer} 脱敏
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-11
         */
        @Bean
        ApiPayloadCapturer apiPayloadCapturer(LogProperties properties) {
            return new ApiPayloadCapturer(properties, JsonMapper.builder().build());
        }

        /**
         * 异常采集
         *
         * @return {@link ExceptionLogRecorder} 记录器
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-11
         */
        @Bean
        ExceptionLogRecorder exceptionLogRecorder() {
            return mock(ExceptionLogRecorder.class);
        }

        /**
         * 出站拦截器
         *
         * @param logDispatcher 日志分发
         * @param capturer      接口日志采集
         * @param properties    配置
         * @param exceptionLog  异常
         * @return {@link OutboundApiLogInterceptor} 拦截器
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-11
         */
        @Bean
        OutboundApiLogInterceptor outboundApiLogInterceptor(
            LogDispatcher logDispatcher,
            ApiPayloadCapturer capturer,
            LogProperties properties,
            ExceptionLogRecorder exceptionLog) {
            return new OutboundApiLogInterceptor(capturer, logDispatcher, properties, exceptionLog);
        }
    }
}
