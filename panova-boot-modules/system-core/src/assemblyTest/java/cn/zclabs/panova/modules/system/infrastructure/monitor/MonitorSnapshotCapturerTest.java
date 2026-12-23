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

package cn.zclabs.panova.modules.system.infrastructure.monitor;

import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.log.LogInstance;
import cn.zclabs.panova.modules.system.controller.vo.monitor.SysMonitorInstanceVO;
import io.micrometer.core.instrument.FunctionCounter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.health.actuate.endpoint.CompositeHealthDescriptor;
import org.springframework.boot.health.actuate.endpoint.HealthDescriptor;
import org.springframework.boot.health.actuate.endpoint.HealthEndpoint;
import org.springframework.boot.health.actuate.endpoint.IndicatedHealthDescriptor;
import org.springframework.boot.health.contributor.Status;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MonitorSnapshotCapturerTest {

    /**
     * 内存指标仓库
     */
    private final MeterRegistry registry = new SimpleMeterRegistry();

    /**
     * 健康端点替身
     */
    private final HealthEndpoint healthEndpoint = mock(HealthEndpoint.class);

    /**
     * 被测采集器
     */
    private final MonitorSnapshotCapturer capturer = new MonitorSnapshotCapturer(registry, healthEndpoint);

    @BeforeEach
    void setUp() {
        HealthDescriptor db = mock(IndicatedHealthDescriptor.class);
        when(db.getStatus()).thenReturn(Status.DOWN);
        HealthDescriptor redis = mock(IndicatedHealthDescriptor.class);
        when(redis.getStatus()).thenReturn(Status.UP);
        CompositeHealthDescriptor health = mock(CompositeHealthDescriptor.class);
        when(health.getStatus()).thenReturn(Status.DOWN);
        when(health.getComponents()).thenReturn(Map.of("redis", redis, "db", db));
        when(healthEndpoint.health()).thenReturn(health);
    }

    @Test
    @DisplayName("健康状态只保留状态码并按组件名排序")
    void shouldCaptureHealthStatuses() {
        SysMonitorInstanceVO snapshot = capturer.capture();

        assertThat(snapshot.instanceId()).isEqualTo(LogInstance.ID);
        assertThat(snapshot.health().status()).isEqualTo("DOWN");
        assertThat(snapshot.health().components())
            .containsExactly(new SysMonitorInstanceVO.HealthComponent("db", "DOWN"),
                new SysMonitorInstanceVO.HealthComponent("redis", "UP"));
    }

    @Test
    @DisplayName("组合健康组件映射为空时返回空组件列表")
    void shouldReturnEmptyComponentsWhenCompositeComponentsAreNull() {
        CompositeHealthDescriptor health = mock(CompositeHealthDescriptor.class);
        when(health.getStatus()).thenReturn(Status.UP);
        when(health.getComponents()).thenReturn(null);
        when(healthEndpoint.health()).thenReturn(health);

        SysMonitorInstanceVO snapshot = capturer.capture();

        assertThat(snapshot.health().status()).isEqualTo("UP");
        assertThat(snapshot.health().components()).isEmpty();
    }

    @Test
    @DisplayName("内存池上限为 -1 时不参与求和，未注册的指标为空")
    void shouldSkipUnavailableGauges() {
        Gauge.builder("jvm.memory.max", () -> -1).tags(Tags.of("area", "heap", "id", "eden")).register(registry);
        Gauge.builder("jvm.memory.max", () -> 4096).tags(Tags.of("area", "heap", "id", "old")).register(registry);
        Gauge.builder("system.load.average.1m", () -> -1).register(registry);

        SysMonitorInstanceVO snapshot = capturer.capture();

        assertThat(snapshot.memory().heapMax()).isEqualTo(4096D);
        assertThat(snapshot.cpu().loadAverage()).isNull();
        assertThat(snapshot.datasource().active()).isNull();
    }

    @Test
    @DisplayName("接口统计排除监控轮询和长连接，同一接口跨状态码合并后按平均耗时排序")
    void shouldAggregateHttpRoutes() {
        record("/sys/monitor/overview", "GET", "200", "SUCCESS", 900);
        record("/sys/message-inbox/stream", "GET", "200", "SUCCESS", 90_000);
        record("/actuator/health", "GET", "200", "SUCCESS", 700);
        record("/**", "HEAD", "200", "SUCCESS", 600);
        record("/sys/user/page", "POST", "200", "SUCCESS", 100);
        record("/sys/user/page", "POST", "500", "SERVER_ERROR", 300);
        record("/sys/dict/page", "POST", "200", "SUCCESS", 50);
        record("UNKNOWN", "GET", "404", "CLIENT_ERROR", 800);

        SysMonitorInstanceVO.Http http = capturer.capture().http();

        assertThat(http.requestCount()).isEqualTo(5D);
        assertThat(http.errorCount()).isEqualTo(1D);
        assertThat(http.slowestRoutes()).extracting(SysMonitorInstanceVO.HttpRoute::route)
            .containsExactly("POST /sys/user/page", "POST /sys/dict/page");
        assertThat(http.slowestRoutes().getFirst().avgTimeMs()).isEqualTo(200D);
    }

    @Test
    @DisplayName("logback.events 注册为 FunctionCounter 时也能按级别读取")
    void shouldReadLogEventsFromFunctionCounter() {
        FunctionCounter.builder("logback.events", new AtomicLong(3), AtomicLong::get).tags("level", "error").register(registry);
        FunctionCounter.builder("logback.events", new AtomicLong(8), AtomicLong::get).tags("level", "warn").register(registry);

        SysMonitorInstanceVO.LogEvents events = capturer.capture().logEvents();

        assertThat(events.errors()).isEqualTo(3D);
        assertThat(events.warns()).isEqualTo(8D);
    }

    @Test
    @DisplayName("快照经 Redis 使用的 JSON 工具往返后内容不变")
    void snapshotShouldSurviveJsonRoundTrip() {
        Gauge.builder("system.cpu.usage", () -> 0.5).register(registry);
        record("/sys/user/page", "POST", "200", "SUCCESS", 100);
        SysMonitorInstanceVO snapshot = capturer.capture();

        SysMonitorInstanceVO restored = JsonUtils.fromJson(JsonUtils.toJson(snapshot), SysMonitorInstanceVO.class);

        assertThat(restored).isEqualTo(snapshot);
    }

    private void record(String uri, String method, String status, String outcome, long millis) {
        Timer.builder("http.server.requests")
            .tags("uri", uri, "method", method, "status", status, "outcome", outcome)
            .register(registry)
            .record(Duration.ofMillis(millis));
    }
}
