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

package cn.zclabs.panova.modules.system.controller.vo.monitor;

import com.google.common.primitives.Doubles;
import lombok.Builder;

import java.time.Instant;
import java.util.List;

/**
 * 单个后端实例的监控快照，各实例写入 Redis 后由监控概览接口统一返回
 * 数值字段都用 Double，序列化后仍是数字；指标不可用时为空
 *
 * @param instanceId 实例标识 hostname:pid
 * @param capturedAt 采集时间
 * @param health     组件健康状态
 * @param runtime    运行环境
 * @param cpu        CPU 使用情况
 * @param memory     内存使用情况
 * @param disk       磁盘空间
 * @param jvm        GC、线程与类加载
 * @param datasource 数据库连接池
 * @param tomcat     Tomcat 请求线程
 * @param http       启动以来的接口请求统计
 * @param logEvents  启动以来的告警与错误日志数
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-23
 */
@Builder
public record SysMonitorInstanceVO(String instanceId, Instant capturedAt, Health health, RuntimeEnv runtime, Cpu cpu,
                                   Memory memory, Disk disk, Jvm jvm, Datasource datasource, Tomcat tomcat, Http http,
                                   LogEvents logEvents) {

    /**
     * 系统 CPU 使用率
     *
     * @return {@link Double} 0 到 100 的百分比，缺少有效采样时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public Double systemCpuPercent() {
        return cpu == null ? null : usagePercent(cpu.systemUsage(), 1.0);
    }

    /**
     * 当前进程 CPU 使用率
     *
     * @return {@link Double} 0 到 100 的百分比，缺少有效采样时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public Double processCpuPercent() {
        return cpu == null ? null : usagePercent(cpu.processUsage(), 1.0);
    }

    /**
     * JVM 堆内存使用率
     *
     * @return {@link Double} 0 到 100 的百分比，缺少有效采样时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public Double heapUsagePercent() {
        return memory == null ? null : usagePercent(memory.heapUsed(), memory.heapMax());
    }

    /**
     * 数据库连接池使用率
     *
     * @return {@link Double} 0 到 100 的百分比，缺少有效采样时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public Double dbPoolUsagePercent() {
        return datasource == null ? null : usagePercent(datasource.active(), datasource.max());
    }

    /**
     * 磁盘使用率
     *
     * @return {@link Double} 0 到 100 的百分比，缺少有效采样时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public Double diskUsagePercent() {
        return disk == null || disk.total() == null || disk.free() == null
            ? null : usagePercent(disk.total() - disk.free(), disk.total());
    }

    /**
     * 根据同次采样的已用量和总量计算百分比，指标暂不可用时保留空值
     *
     * @param used  已用量
     * @param total 总量，比例值以 1 为总量
     * @return {@link Double} 0 到 100 的百分比，缺少有效分母或分子时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static Double usagePercent(Double used, Double total) {
        if (used == null || total == null || total <= 0) {
            return null;
        }
        return Doubles.constrainToRange(used / total * 100.0, 0.0, 100.0);
    }

    /**
     * 组件健康状态
     *
     * @param status     总状态，取值 UP、DOWN、OUT_OF_SERVICE、UNKNOWN
     * @param components 各组件状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    public record Health(String status, List<HealthComponent> components) {
    }

    /**
     * 单个组件的健康状态
     *
     * @param name   组件名，如 db、redis、diskSpace
     * @param status 组件状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    public record HealthComponent(String name, String status) {
    }

    /**
     * 运行环境
     *
     * @param javaVersion   JDK 版本
     * @param osName        操作系统名称
     * @param osArch        CPU 架构
     * @param startedAt     进程启动时间
     * @param uptimeSeconds 已运行秒数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    @Builder
    public record RuntimeEnv(String javaVersion, String osName, String osArch, Instant startedAt,
                             Double uptimeSeconds) {
    }

    /**
     * CPU 使用情况
     *
     * @param systemUsage  系统使用率，0 到 1
     * @param processUsage 本进程使用率，0 到 1
     * @param cores        可用核数
     * @param loadAverage  1 分钟平均负载，Windows 上不可用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    @Builder
    public record Cpu(Double systemUsage, Double processUsage, Double cores, Double loadAverage) {
    }

    /**
     * 内存使用情况，单位都是字节
     *
     * @param heapUsed      堆已用
     * @param heapMax       堆上限
     * @param nonHeapUsed   非堆已用
     * @param directUsed    直接内存已用
     * @param physicalTotal 物理内存总量，容器内为容器限制
     * @param physicalFree  物理内存可用量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    @Builder
    public record Memory(Double heapUsed, Double heapMax, Double nonHeapUsed, Double directUsed, Double physicalTotal,
                         Double physicalFree) {
    }

    /**
     * 应用工作目录所在磁盘，单位都是字节
     *
     * @param total 总量
     * @param free  可用量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    public record Disk(Double total, Double free) {
    }

    /**
     * GC、线程与类加载
     *
     * @param gcCount       GC 暂停次数
     * @param gcPauseMs     GC 累计暂停毫秒数
     * @param gcMaxPauseMs  近期最长一次 GC 暂停毫秒数
     * @param threadsLive   当前线程数
     * @param threadsPeak   线程峰值
     * @param threadsDaemon 守护线程数
     * @param classesLoaded 已加载类数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    @Builder
    public record Jvm(Double gcCount, Double gcPauseMs, Double gcMaxPauseMs, Double threadsLive, Double threadsPeak,
                      Double threadsDaemon, Double classesLoaded) {
    }

    /**
     * 数据库连接池
     *
     * @param active   使用中连接数
     * @param idle     空闲连接数
     * @param pending  等待连接的线程数
     * @param max      连接数上限
     * @param timeouts 启动以来获取连接超时次数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    @Builder
    public record Datasource(Double active, Double idle, Double pending, Double max, Double timeouts) {
    }

    /**
     * Tomcat 请求线程
     *
     * @param busy    繁忙线程数
     * @param current 当前线程数
     * @param max     线程数上限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    public record Tomcat(Double busy, Double current, Double max) {
    }

    /**
     * 启动以来的接口请求统计，前端用相邻两次的差值计算每秒请求数
     *
     * @param requestCount  请求总数
     * @param errorCount    服务端错误数
     * @param totalTimeMs   累计耗时毫秒数
     * @param maxTimeMs     近期最长一次请求毫秒数
     * @param slowestRoutes 平均耗时最长的接口
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    @Builder
    public record Http(Double requestCount, Double errorCount, Double totalTimeMs, Double maxTimeMs,
                       List<HttpRoute> slowestRoutes) {
    }

    /**
     * 单个接口的耗时统计
     *
     * @param route     请求方法和路径模板，如 POST /sys/user/page
     * @param count     请求次数
     * @param avgTimeMs 平均耗时毫秒数
     * @param maxTimeMs 近期最长耗时毫秒数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    @Builder
    public record HttpRoute(String route, Double count, Double avgTimeMs, Double maxTimeMs) {
    }

    /**
     * 启动以来的告警与错误日志数
     *
     * @param errors ERROR 级别条数
     * @param warns  WARN 级别条数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    public record LogEvents(Double errors, Double warns) {
    }
}
