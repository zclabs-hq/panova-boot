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

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.infrastructure.web.client.HttpHealthProbe;
import cn.zclabs.panova.modules.system.api.enums.MonitorDependencyStatus;
import cn.zclabs.panova.modules.system.api.monitor.dto.MonitorDependencyHealthDTO;
import cn.zclabs.panova.modules.system.api.monitor.spi.MonitorDependencyHealthProvider;
import cn.zclabs.panova.plugins.job.scheduler.bridge.config.JobBridgeProperties;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.springframework.web.client.RestClient;

import java.time.Duration;

/**
 * 向系统监控上报独立调度服务 {@code panova-job-server} 连通状态与失败统计的 SPI 实现
 * 由 {@code JobBridgeAutoConfiguration} 注册，不标注组件注解
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
public class JobBridgeMonitorHealthProvider implements MonitorDependencyHealthProvider {

    /**
     * 调度中心在系统监控中的依赖标识
     */
    public static final String DEPENDENCY_CODE = "job-server";

    /**
     * 健康检查的连接与读取超时，防止调度服务不可达时阻塞监控概览
     */
    private static final Duration PROBE_TIMEOUT = Duration.ofSeconds(2);

    /**
     * 调度桥接配置
     */
    private final JobBridgeProperties properties;

    /**
     * 专用于健康检查的短超时客户端
     */
    private final RestClient probeClient;

    /**
     * 构造调度中心监控健康探针
     *
     * @param properties 调度桥接配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public JobBridgeMonitorHealthProvider(JobBridgeProperties properties) {
        this(properties, HttpHealthProbe.newRestClient(PROBE_TIMEOUT));
    }

    /**
     * 构造带自定义健康检查客户端的调度中心监控健康探针，便于单元测试
     *
     * @param properties  调度桥接配置
     * @param probeClient 健康检查客户端
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public JobBridgeMonitorHealthProvider(JobBridgeProperties properties, RestClient probeClient) {
        this.properties = properties;
        this.probeClient = probeClient;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @Override
    public MonitorDependencyHealthDTO checkHealth() {
        // 1. 校验调度中心地址，未配置时返回 DISABLED
        String baseUrl = Strings.CS.removeEnd(StringUtils.trimToEmpty(properties.getServerUrl()), Chars.SLASH);
        if (StringUtils.isBlank(baseUrl)) {
            return MonitorDependencyHealthDTO.builder()
                .code(DEPENDENCY_CODE)
                .status(MonitorDependencyStatus.DISABLED)
                .build();
        }

        // 2. 探测调度中心健康端点连通状态并统计响应耗时，调度概览无法得出近 24 小时失败数，failedCount24h 留空
        HttpHealthProbe.ProbeResult result = HttpHealthProbe.probe(probeClient, baseUrl + "/actuator/health", baseUrl);
        return MonitorDependencyHealthDTO.builder()
            .code(DEPENDENCY_CODE)
            .status(result.isUp() ? MonitorDependencyStatus.UP : MonitorDependencyStatus.DOWN)
            .detail(result.elapsedDetail())
            .build();
    }
}
