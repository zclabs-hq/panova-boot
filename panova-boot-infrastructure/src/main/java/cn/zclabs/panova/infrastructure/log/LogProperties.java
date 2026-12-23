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

package cn.zclabs.panova.infrastructure.log;

import cn.zclabs.panova.infrastructure.web.TraceHeaders;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogExceptionType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * 日志中心配置，对应 config/log.yaml 的 panova.log 段
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "panova.log")
public class LogProperties {

    /**
     * 异步写入缓冲
     *
     * @since 1.0.0 - 2026-05-01
     */
    @Valid
    @NotNull
    private Buffer buffer = new Buffer();

    /**
     * 采集范围与上限
     *
     * @since 1.0.0 - 2026-05-01
     */
    @Valid
    @NotNull
    private Capture capture = new Capture();

    /**
     * 不记录接口日志的路径
     *
     * @since 1.0.0 - 2026-05-01
     */
    @Valid
    @NotNull
    private Http http = new Http();

    /**
     * 异步写入缓冲
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    @Getter
    @Setter
    public static class Buffer {

        /**
         * 内存队列容量，入队失败时调用方尝试备用日志通道，不表示持久化容量
         *
         * @since 1.0.0 - 2026-05-01
         */
        @Min(1)
        private int capacity = 10000;

        /**
         * 一次出队批次的事件数上限，实际存储调用按日志类型再分组
         *
         * @since 1.0.0 - 2026-05-01
         */
        @Min(1)
        private int batchSize = 500;

        /**
         * 空队列等待新日志的最长轮询时间，收到日志后即可写入
         *
         * @since 1.0.0 - 2026-05-01
         */
        @NotNull
        private Duration flushInterval = Duration.ofMillis(200);
    }

    /**
     * 采集范围与上限
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    @Getter
    @Setter
    public static class Capture {

        /**
         * 接口日志采集
         *
         * @since 1.0.0 - 2026-05-01
         */
        @Valid
        @NotNull
        private Api api = new Api();

        /**
         * 异常日志采集
         *
         * @since 1.0.0 - 2026-05-01
         */
        @Valid
        @NotNull
        private ExceptionCapture exception = new ExceptionCapture();
    }

    /**
     * 不记录接口日志的路径
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    @Getter
    @Setter
    public static class Http {

        /**
         * 不记接口日志的路径前缀
         *
         * @since 1.0.0 - 2026-05-01
         */
        @NotNull
        private List<String> excludedPathPrefixes = List.of(
            "/actuator/health",
            "/actuator/info",
            "/v3/api-docs",
            "/swagger-ui");
    }

    /**
     * 接口正文与请求头采集
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    @Getter
    @Setter
    public static class Api {

        /**
         * 请求正文采集和存储的字节预算，不限制业务请求的实际正文大小
         *
         * @since 1.0.0 - 2026-05-01
         */
        @Min(0)
        private int requestBodyMaxBytes = 65536;

        /**
         * 响应正文入库上限，不限制业务响应本身
         *
         * @since 1.0.0 - 2026-05-01
         */
        @Min(0)
        private int responseBodyMaxBytes = 131072;

        /**
         * 出站响应正文副本的缓冲上限，应不小于 {@link #responseBodyMaxBytes}
         * 超出缓冲的响应只能标记为不完整（incomplete）
         *
         * @since 1.0.0 - 2026-05-01
         */
        @Min(0)
        private int responseBypassMaxBytes = 1_048_576;

        /**
         * 允许采集的请求头
         *
         * @since 1.0.0 - 2026-05-01
         */
        @NotNull
        private List<String> headerWhitelist = List.of(HttpHeaders.CONTENT_TYPE, HttpHeaders.ACCEPT, HttpHeaders.USER_AGENT, TraceHeaders.TRACE_ID, "X-Requested-With");

        /**
         * 允许采集的响应头
         *
         * @since 1.0.0 - 2026-05-01
         */
        @NotNull
        private List<String> responseHeaderWhitelist = List.of("Content-Type", "Location", "Retry-After");

        /**
         * 正文采集类型白名单，空列表禁用采集，匹配时忽略 charset，application/json 包含 vendor +json
         * 列入 XML/text 不增加解析能力
         *
         * @since 1.0.0 - 2026-05-01
         */
        @NotNull
        private List<String> bodyContentTypes = List.of("application/json", "application/xml", "text/plain");
    }

    /**
     * 异常采集范围
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    @Getter
    @Setter
    public static class ExceptionCapture {

        /**
         * 纳入采集的异常类型，默认包含当前 LogExceptionType 枚举的全部类型
         *
         * @since 1.0.0 - 2026-05-01
         */
        @NotNull
        private Set<LogExceptionType> includeTypes = EnumSet.allOf(LogExceptionType.class);

        /**
         * 堆栈最大字节
         *
         * @since 1.0.0 - 2026-05-01
         */
        @Min(1024)
        private int stackMaxBytes = 65536;

        /**
         * 异常消息的最大 UTF-8 字节数，与堆栈使用相同编码
         *
         * @since 1.0.0 - 2026-05-01
         */
        @Min(1)
        private int messageMaxBytes = 8192;
    }
}
