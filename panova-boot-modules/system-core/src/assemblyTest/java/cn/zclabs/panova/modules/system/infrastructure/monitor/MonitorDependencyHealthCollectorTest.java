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

import cn.zclabs.panova.modules.system.api.enums.MonitorDependencyStatus;
import cn.zclabs.panova.modules.system.api.monitor.dto.MonitorDependencyHealthDTO;
import cn.zclabs.panova.modules.system.api.monitor.spi.MonitorDependencyHealthProvider;
import cn.zclabs.panova.modules.system.controller.vo.monitor.SysMonitorVO;
import cn.zclabs.panova.modules.system.domain.model.MonitorMessageQueueSummary;
import cn.zclabs.panova.modules.system.domain.model.MonitorTaskQueueSummary;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageDeliveryRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTaskRepository;
import cn.zclabs.panova.modules.system.infrastructure.template.GotenbergClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证依赖健康汇总：关闭 job-bridge 或未配置 PDF 服务时返回降级状态，短缓存期内不重复探测
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@ExtendWith(MockitoExtension.class)
class MonitorDependencyHealthCollectorTest {

    /**
     * 测试基准时刻
     */
    private static final Instant T0 = Instant.parse("2026-12-06T08:00:00Z");

    @Mock
    private ObjectProvider<JdbcTemplate> jdbcTemplateProvider;
    @Mock
    private SysTaskRepository taskRepository;
    @Mock
    private SysMessageDeliveryRepository messageDeliveryRepository;

    @Test
    @DisplayName("关闭 job-bridge 且未装配 PDF 转换服务时安全降级为 DISABLED，同时正常返回任务与消息积压")
    void shouldDegradeSafelyWhenOptionalServicesAbsent() {
        when(jdbcTemplateProvider.getIfAvailable()).thenReturn(null);
        when(taskRepository.countMonitorSummary(any())).thenReturn(new MonitorTaskQueueSummary(3L, 1L, 2L));
        when(messageDeliveryRepository.countMonitorBacklog(any())).thenReturn(new MonitorMessageQueueSummary(5L, 4L));

        MonitorDependencyHealthCollector collector = new MonitorDependencyHealthCollector(
            jdbcTemplateProvider, taskRepository, messageDeliveryRepository,
            List.of(), new MonitorProperties());

        SysMonitorVO.Dependencies dependencies = collector.collectAt(T0);

        assertThat(dependencies.postgres().status()).isEqualTo(MonitorDependencyStatus.UNKNOWN);
        assertThat(dependencies.taskQueue().pendingCount()).isEqualTo(3L);
        assertThat(dependencies.taskQueue().runningCount()).isEqualTo(1L);
        assertThat(dependencies.taskQueue().failedLast24h()).isEqualTo(2L);
        assertThat(dependencies.messageQueue().pendingCount()).isEqualTo(5L);
        assertThat(dependencies.messageQueue().failedLast24h()).isEqualTo(4L);
        assertThat(dependencies.jobServer().status()).isEqualTo(MonitorDependencyStatus.DISABLED);
        assertThat(dependencies.pdfConversion().status()).isEqualTo(MonitorDependencyStatus.DISABLED);
        assertThat(dependencies.extraServices()).isEmpty();
    }

    @Test
    @DisplayName("装配 job-bridge SPI、Gotenberg 与 PostgreSQL 时返回健康态势，且缓存期内不重复探活")
    @SuppressWarnings("unchecked")
    void shouldAggregateSpiAndCacheWithinTtl() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        when(jdbcTemplateProvider.getIfAvailable()).thenReturn(jdbcTemplate);
        when(jdbcTemplate.queryForObject(anyString(), any(RowMapper.class))).thenReturn(
            SysMonitorVO.Postgres.builder()
                .status(MonitorDependencyStatus.UP)
                .activeConnections(6L)
                .longRunningQueries(1L)
                .blockedLocks(0L)
                .build());

        GotenbergClient gotenbergClient = mock(GotenbergClient.class);
        when(gotenbergClient.checkHealth()).thenReturn(MonitorDependencyHealthDTO.builder()
            .code(GotenbergClient.DEPENDENCY_CODE)
            .status(MonitorDependencyStatus.UP)
            .detail("15ms")
            .build());

        MonitorDependencyHealthProvider jobProvider = mock(MonitorDependencyHealthProvider.class);
        when(jobProvider.checkHealth()).thenReturn(MonitorDependencyHealthDTO.builder()
            .code("job-server")
            .status(MonitorDependencyStatus.UP)
            .failedCount24h(2L)
            .detail("8ms")
            .build());

        when(taskRepository.countMonitorSummary(any())).thenReturn(MonitorTaskQueueSummary.EMPTY);
        when(messageDeliveryRepository.countMonitorBacklog(any())).thenReturn(MonitorMessageQueueSummary.EMPTY);

        MonitorProperties properties = new MonitorProperties();
        properties.setDependencyCacheTtl(Duration.ofSeconds(30));

        MonitorDependencyHealthCollector collector = new MonitorDependencyHealthCollector(
            jdbcTemplateProvider, taskRepository, messageDeliveryRepository,
            List.of(gotenbergClient, jobProvider), properties);

        SysMonitorVO.Dependencies first = collector.collectAt(T0);
        SysMonitorVO.Dependencies cached = collector.collectAt(T0.plusSeconds(15));
        SysMonitorVO.Dependencies refreshed = collector.collectAt(T0.plusSeconds(31));

        assertThat(first.postgres().status()).isEqualTo(MonitorDependencyStatus.UP);
        assertThat(first.postgres().activeConnections()).isEqualTo(6L);
        assertThat(first.postgres().longRunningQueries()).isEqualTo(1L);
        assertThat(first.jobServer().status()).isEqualTo(MonitorDependencyStatus.UP);
        assertThat(first.jobServer().failedCount24h()).isEqualTo(2L);
        assertThat(first.pdfConversion().status()).isEqualTo(MonitorDependencyStatus.UP);
        assertThat(cached).isSameAs(first);
        assertThat(refreshed).isNotSameAs(first);

        verify(jobProvider, times(2)).checkHealth();
        verify(gotenbergClient, times(2)).checkHealth();
    }

    @Test
    @DisplayName("PDF 转换服务配置为空白地址时安全降级为 DISABLED")
    void blankGotenbergUrlShouldDegradeToDisabled() {
        GotenbergClient client = new GotenbergClient("", Duration.ofSeconds(5));

        MonitorDependencyHealthDTO health = client.checkHealth();

        assertThat(health.code()).isEqualTo("pdf-conversion");
        assertThat(health.status()).isEqualTo(MonitorDependencyStatus.DISABLED);
    }

    @Test
    @DisplayName("任务或消息队列统计抛出异常时返回零值但不写入本地缓存，下次请求可重新查询")
    void queueQueryFailureIsNotCached() {
        when(jdbcTemplateProvider.getIfAvailable()).thenReturn(null);
        when(taskRepository.countMonitorSummary(any()))
            .thenThrow(new IllegalStateException("db timeout"))
            .thenReturn(new MonitorTaskQueueSummary(4L, 1L, 0L));
        when(messageDeliveryRepository.countMonitorBacklog(any()))
            .thenReturn(new MonitorMessageQueueSummary(2L, 0L));

        MonitorProperties properties = new MonitorProperties();
        properties.setDependencyCacheTtl(Duration.ofSeconds(30));
        MonitorDependencyHealthCollector collector = new MonitorDependencyHealthCollector(
            jdbcTemplateProvider, taskRepository, messageDeliveryRepository,
            List.of(), properties);

        SysMonitorVO.Dependencies degraded = collector.collectAt(T0);
        assertThat(degraded.taskQueue().pendingCount()).isZero();

        SysMonitorVO.Dependencies recovered = collector.collectAt(T0.plusSeconds(5));
        assertThat(recovered.taskQueue().pendingCount()).isEqualTo(4L);
        verify(taskRepository, times(2)).countMonitorSummary(any());
    }
}
