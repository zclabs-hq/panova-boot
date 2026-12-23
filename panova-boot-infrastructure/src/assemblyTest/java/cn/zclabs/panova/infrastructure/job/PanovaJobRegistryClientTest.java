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

import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.job.protocol.JobCallbackItemPayload;
import cn.zclabs.panova.infrastructure.job.protocol.JobProtocolHeaders;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 {@link PanovaJobRegistryClient} 的多调度中心故障转移、协议请求头与注册/回调/注销请求
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
class PanovaJobRegistryClientTest {

    @Test
    void sendsProtocolRequestsWithFailoverAndAuthHeaders() throws Exception {
        List<String> paths = new CopyOnWriteArrayList<>();
        List<String> bodies = new CopyOnWriteArrayList<>();
        List<String> tokens = new CopyOnWriteArrayList<>();
        List<String> appNames = new CopyOnWriteArrayList<>();

        HttpServer failingAdmin = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        failingAdmin.createContext("/job-admin/api/", exchange -> {
            try (exchange) {
                exchange.getRequestBody().readAllBytes();
                byte[] resp = "{\"code\":500,\"msg\":\"busy\",\"data\":null}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, resp.length);
                exchange.getResponseBody().write(resp);
            }
        });

        HttpServer healthyAdmin = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        healthyAdmin.createContext("/job-admin/api/", exchange -> {
            try (exchange) {
                paths.add(exchange.getRequestURI().getPath());
                tokens.add(exchange.getRequestHeaders().getFirst(JobProtocolHeaders.ACCESS_TOKEN));
                appNames.add(exchange.getRequestHeaders().getFirst(JobProtocolHeaders.APP_NAME));
                bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                byte[] resp = "{\"code\":200,\"msg\":null,\"data\":null}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, resp.length);
                exchange.getResponseBody().write(resp);
            }
        });

        failingAdmin.start();
        healthyAdmin.start();
        try {
            JobExecutorProperties properties = new JobExecutorProperties();
            properties.setEnabled(true);
            properties.setAppName("panova-boot-executor");
            properties.setAccessToken("executor-secret-token-0123456789ab");
            properties.setAdminAddresses("http://127.0.0.1:%d/job-admin, http://127.0.0.1:%d/job-admin/"
                .formatted(failingAdmin.getAddress().getPort(), healthyAdmin.getAddress().getPort()));

            PanovaJobRegistryClient client = new PanovaJobRegistryClient(properties);
            String endpoint = "http://127.0.0.1:8080/internal/job-executor";

            assertThat(client.register(endpoint)).isTrue();
            assertThat(client.callback(List.of(new JobCallbackItemPayload(101L, 2000L, 200, "done")))).contains(java.util.Set.of());
            assertThat(client.unregister(endpoint)).isTrue();

            assertThat(paths).containsExactly(
                "/job-admin/api/registry",
                "/job-admin/api/callback",
                "/job-admin/api/registryRemove");
            assertThat(tokens).containsOnly("executor-secret-token-0123456789ab");
            assertThat(appNames).containsOnly("panova-boot-executor");
            assertThat(JsonUtils.toObjectNode(bodies.get(0)).get("registryValue").asString()).isEqualTo(endpoint);
            assertThat(JsonUtils.toObjectNode(bodies.get(1)).get("callbackList").get(0).get("logId").asLong())
                .isEqualTo(101L);
        } finally {
            failingAdmin.stop(0);
            healthyAdmin.stop(0);
        }
    }
}
