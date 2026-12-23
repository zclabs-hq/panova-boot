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

package cn.zclabs.panova.plugins.job.scheduler.bridge.spi;

import cn.zclabs.panova.modules.system.api.enums.MonitorDependencyStatus;
import cn.zclabs.panova.modules.system.api.monitor.dto.MonitorDependencyHealthDTO;
import cn.zclabs.panova.plugins.job.scheduler.bridge.config.JobBridgeProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * 调度中心监控健康探针测试：未配置、健康可达及缺少近 24 小时失败数时返回空值
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
class JobBridgeMonitorHealthProviderTest {

    @Test
    void returnsDisabledWhenServerUrlIsBlank() {
        JobBridgeProperties properties = new JobBridgeProperties();
        properties.setServerUrl("  ");
        JobBridgeMonitorHealthProvider provider = new JobBridgeMonitorHealthProvider(properties);

        MonitorDependencyHealthDTO dto = provider.checkHealth();
        assertThat(dto.code()).isEqualTo(JobBridgeMonitorHealthProvider.DEPENDENCY_CODE);
        assertThat(dto.status()).isEqualTo(MonitorDependencyStatus.DISABLED);
    }

    @Test
    void returnsUpWithNullFailedCount24hInsteadOfCumulativeSubtraction() {
        JobBridgeProperties properties = new JobBridgeProperties();
        properties.setServerUrl("http://127.0.0.1:9090/");
        properties.setInternalToken("internal-tok");
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://127.0.0.1:9090/actuator/health"))
            .andExpect(method(HttpMethod.GET))
            .andRespond(withSuccess("{\"status\":\"UP\"}", MediaType.APPLICATION_JSON));

        JobBridgeMonitorHealthProvider provider = new JobBridgeMonitorHealthProvider(properties, builder.build());
        MonitorDependencyHealthDTO dto = provider.checkHealth();

        assertThat(dto.status()).isEqualTo(MonitorDependencyStatus.UP);
        assertThat(dto.failedCount24h()).isNull();
        assertThat(dto.detail()).endsWith("ms");
        server.verify();
    }

    @Test
    void returnsDownWhenHealthEndpointReturnsServerError() {
        JobBridgeProperties properties = new JobBridgeProperties();
        properties.setServerUrl("http://127.0.0.1:9090");
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://127.0.0.1:9090/actuator/health"))
            .andExpect(method(HttpMethod.GET))
            .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        JobBridgeMonitorHealthProvider provider = new JobBridgeMonitorHealthProvider(properties, builder.build());
        MonitorDependencyHealthDTO dto = provider.checkHealth();

        assertThat(dto.status()).isEqualTo(MonitorDependencyStatus.DOWN);
        assertThat(dto.detail()).endsWith("ms");
        server.verify();
    }

    @Test
    void returnsDownWithNullDetailWhenHealthEndpointIsUnreachable() {
        JobBridgeProperties properties = new JobBridgeProperties();
        properties.setServerUrl("http://127.0.0.1:9090");
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://127.0.0.1:9090/actuator/health"))
            .andExpect(method(HttpMethod.GET))
            .andRespond(_ -> {
                throw new IOException("connection refused");
            });

        JobBridgeMonitorHealthProvider provider = new JobBridgeMonitorHealthProvider(properties, builder.build());
        MonitorDependencyHealthDTO dto = provider.checkHealth();

        assertThat(dto.status()).isEqualTo(MonitorDependencyStatus.DOWN);
        assertThat(dto.detail()).isNull();
        server.verify();
    }
}
