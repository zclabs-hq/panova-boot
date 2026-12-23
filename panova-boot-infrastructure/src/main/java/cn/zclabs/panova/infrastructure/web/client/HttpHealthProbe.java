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

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.BooleanUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

/**
 * 轻量 HTTP 客户端构建与健康探测工具，供监控依赖探测等内部短超时请求复用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class HttpHealthProbe {

    /**
     * 创建仅配置连接与读取超时的 {@link RestClient}
     *
     * @param timeout 连接与读取超时时长
     * @return {@link RestClient} 客户端实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static RestClient newRestClient(Duration timeout) {
        return newRestClient(timeout, null);
    }

    /**
     * 创建配置连接、读取超时和可选基础地址的 {@link RestClient}
     *
     * @param timeout 连接与读取超时时长
     * @param baseUrl 基础地址，为空白时不设置
     * @return {@link RestClient} 客户端实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static RestClient newRestClient(Duration timeout, String baseUrl) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(timeout);
        factory.setReadTimeout(timeout);
        RestClient.Builder builder = RestClient.builder().requestFactory(factory);
        if (StringUtils.isNotBlank(baseUrl)) {
            builder.baseUrl(baseUrl);
        }
        return builder.build();
    }

    /**
     * 发起一次 GET 健康探测并记录耗时，发生网络或客户端异常时返回不可达结果而不向上抛错
     *
     * @param client 用于探测的 {@link RestClient}
     * @param uri    探测端点路径或完整地址
     * @param label  日志标识，通常为服务名或基础地址
     * @return {@link ProbeResult} 探测结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static ProbeResult probe(RestClient client, String uri, String label) {
        long startNanos = System.nanoTime();
        try {
            boolean healthy = BooleanUtils.isTrue(client.get()
                .uri(uri)
                .exchange((_, response) -> response.getStatusCode().is2xxSuccessful()));
            long elapsedMs = Duration.ofNanos(System.nanoTime() - startNanos).toMillis();
            return new ProbeResult(true, healthy, elapsedMs);
        } catch (RuntimeException ex) {
            log.debug("HTTP 健康探测失败: label={}, uri={}", label, uri, ex);
            return ProbeResult.unreachable();
        }
    }

    /**
     * 单次 HTTP 健康探测结果
     *
     * @param reachable 端点是否可达并收到响应
     * @param healthy   响应状态码是否为 2xx
     * @param elapsedMs 探测耗时毫秒数，不可达时为 0
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public record ProbeResult(boolean reachable, boolean healthy, long elapsedMs) {

        /**
         * 构造不可达探测结果
         *
         * @return {@link ProbeResult} 不可达且不健康的探测结果
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-06
         */
        public static ProbeResult unreachable() {
            return new ProbeResult(false, false, 0L);
        }

        /**
         * 格式化探测耗时详情
         *
         * @return {@link String} 可达时返回如 {@code 12ms} 的耗时文本，不可达时为空
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-06
         */
        public String elapsedDetail() {
            return reachable ? "%dms".formatted(elapsedMs) : null;
        }

        /**
         * 判断探测结果是否健康可用
         *
         * @return {@code boolean} 可达且返回 2xx 状态码时为 true
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-06
         */
        public boolean isUp() {
            return reachable && healthy;
        }
    }
}
