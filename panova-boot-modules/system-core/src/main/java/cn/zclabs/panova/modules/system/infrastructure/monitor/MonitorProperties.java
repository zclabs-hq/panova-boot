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

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * 系统监控后台采样与本地告警巡检配置，前缀 {@code panova.monitor}
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "panova.monitor")
public class MonitorProperties {

    /**
     * 是否开启实例后台定时采样，关闭后仅在打开监控页时按需采集快照
     */
    private boolean samplingEnabled = true;

    /**
     * 后台定时采样周期，默认 60 秒
     */
    private Duration samplingInterval = Duration.ofSeconds(60);

    /**
     * 本实例未启用任务执行器时，是否在进程内按周期抢锁执行监控告警巡检；启用执行器后由调度中心驱动，此项不生效
     */
    private boolean localAlertCheckEnabled = true;

    /**
     * 进程内告警巡检周期，默认 60 秒，最短 15 秒
     */
    private Duration localAlertCheckInterval = Duration.ofSeconds(60);

    /**
     * 外部依赖健康探测结果的本地缓存时长，防止高频刷新概览反复检查
     */
    private Duration dependencyCacheTtl = Duration.ofSeconds(30);
}
