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

import cn.zclabs.panova.infrastructure.log.LogInstance;
import cn.zclabs.panova.modules.system.controller.vo.monitor.SysMonitorInstanceVO;
import io.micrometer.core.instrument.*;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.search.Search;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.health.actuate.endpoint.CompositeHealthDescriptor;
import org.springframework.boot.health.actuate.endpoint.HealthDescriptor;
import org.springframework.boot.health.actuate.endpoint.HealthEndpoint;
import org.springframework.stereotype.Component;

import java.lang.management.ManagementFactory;
import java.lang.management.OperatingSystemMXBean;
import java.lang.management.RuntimeMXBean;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 在进程内读取本实例的健康状态和 Micrometer 指标，不经过 Actuator 的 HTTP 端点
 * 生产环境因此只需对外开放 health，其他指标由业务接口按权限返回
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-23
 */
@Component
@RequiredArgsConstructor
public class MonitorSnapshotCapturer {

    /**
     * 接口请求指标名
     */
    private static final String HTTP_METRIC = "http.server.requests";

    /**
     * 不计入接口统计的路径：监控轮询和健康探针会反复抬高请求数，消息推送是长连接，耗时没有比较意义
     */
    private static final Set<String> EXCLUDED_URIS = Set.of(
        "/sys/monitor/overview",
        "/sys/monitor/trends",
        "/sys/message-inbox/stream",
        "/actuator/health");

    /**
     * 未匹配到接口的路径模板（找不到的路径和静态资源），只计入总数，不进入慢接口排行
     */
    private static final Set<String> UNROUTED_URIS = Set.of("UNKNOWN", "/**");

    /**
     * 慢接口排行保留的条数
     */
    private static final int SLOWEST_ROUTE_LIMIT = 5;

    private final MeterRegistry meterRegistry;

    private final HealthEndpoint healthEndpoint;

    /**
     * 采集本实例当前的监控快照
     *
     * @return {@link SysMonitorInstanceVO} 本实例快照
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    public SysMonitorInstanceVO capture() {
        return SysMonitorInstanceVO.builder()
            .instanceId(LogInstance.ID)
            .capturedAt(Instant.now())
            .health(captureHealth())
            .runtime(captureRuntime())
            .cpu(SysMonitorInstanceVO.Cpu.builder()
                .systemUsage(sumGauges("system.cpu.usage"))
                .processUsage(sumGauges("process.cpu.usage"))
                .cores(sumGauges("system.cpu.count"))
                .loadAverage(sumGauges("system.load.average.1m"))
                .build())
            .memory(captureMemory())
            .disk(new SysMonitorInstanceVO.Disk(sumGauges("disk.total"), sumGauges("disk.free")))
            .jvm(captureJvm())
            .datasource(SysMonitorInstanceVO.Datasource.builder()
                .active(sumGauges("hikaricp.connections.active"))
                .idle(sumGauges("hikaricp.connections.idle"))
                .pending(sumGauges("hikaricp.connections.pending"))
                .max(sumGauges("hikaricp.connections.max"))
                .timeouts(sumCounters("hikaricp.connections.timeout"))
                .build())
            .tomcat(new SysMonitorInstanceVO.Tomcat(sumGauges("tomcat.threads.busy"),
                sumGauges("tomcat.threads.current"), sumGauges("tomcat.threads.config.max")))
            .http(captureHttp())
            .logEvents(new SysMonitorInstanceVO.LogEvents(
                sumCounters("logback.events", "level", "error"),
                sumCounters("logback.events", "level", "warn")))
            .build();
    }

    /**
     * 读取总状态和各组件状态，只保留状态，磁盘路径、数据库产品等详情不下发
     *
     * @return {@link SysMonitorInstanceVO.Health} 健康状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    private SysMonitorInstanceVO.Health captureHealth() {
        HealthDescriptor descriptor = healthEndpoint.health();
        List<SysMonitorInstanceVO.HealthComponent> components = List.of();
        if (descriptor instanceof CompositeHealthDescriptor composite) {
            Map<String, HealthDescriptor> componentMap = Objects.requireNonNullElse(composite.getComponents(), Map.of());
            components = componentMap.entrySet().stream()
                .map(entry -> new SysMonitorInstanceVO.HealthComponent(entry.getKey(), entry.getValue().getStatus().getCode()))
                .sorted(Comparator.comparing(SysMonitorInstanceVO.HealthComponent::name))
                .toList();
        }
        return new SysMonitorInstanceVO.Health(descriptor.getStatus().getCode(), components);
    }

    /**
     * 读取运行环境
     *
     * @return {@link SysMonitorInstanceVO.RuntimeEnv} 运行环境
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    private SysMonitorInstanceVO.RuntimeEnv captureRuntime() {
        RuntimeMXBean runtime = ManagementFactory.getRuntimeMXBean();
        OperatingSystemMXBean system = ManagementFactory.getOperatingSystemMXBean();
        return SysMonitorInstanceVO.RuntimeEnv.builder()
            .javaVersion(Runtime.version().toString())
            .osName(system.getName())
            .osArch(system.getArch())
            .startedAt(Instant.ofEpochMilli(runtime.getStartTime()))
            .uptimeSeconds((double) TimeUnit.MILLISECONDS.toSeconds(runtime.getUptime()))
            .build();
    }

    /**
     * 读取 JVM 内存和物理内存
     *
     * @return {@link SysMonitorInstanceVO.Memory} 内存使用情况
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    private SysMonitorInstanceVO.Memory captureMemory() {
        SysMonitorInstanceVO.Memory.MemoryBuilder memory = SysMonitorInstanceVO.Memory.builder()
            .heapUsed(sumGauges("jvm.memory.used", "area", "heap"))
            .heapMax(sumGauges("jvm.memory.max", "area", "heap"))
            .nonHeapUsed(sumGauges("jvm.memory.used", "area", "nonheap"))
            .directUsed(sumGauges("jvm.buffer.memory.used", "id", "direct"));
        if (ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean system) {
            memory.physicalTotal((double) system.getTotalMemorySize()).physicalFree((double) system.getFreeMemorySize());
        }
        return memory.build();
    }

    /**
     * 读取 GC、线程与类加载指标
     *
     * @return {@link SysMonitorInstanceVO.Jvm} JVM 指标
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    private SysMonitorInstanceVO.Jvm captureJvm() {
        Collection<Timer> gcPauses = meterRegistry.find("jvm.gc.pause").timers();
        return SysMonitorInstanceVO.Jvm.builder()
            .gcCount(sumCount(gcPauses))
            .gcPauseMs(sumTotalMs(gcPauses))
            .gcMaxPauseMs(maxMs(gcPauses))
            .threadsLive(sumGauges("jvm.threads.live"))
            .threadsPeak(sumGauges("jvm.threads.peak"))
            .threadsDaemon(sumGauges("jvm.threads.daemon"))
            .classesLoaded(sumGauges("jvm.classes.loaded"))
            .build();
    }

    /**
     * 汇总接口请求，并按路径模板找出平均耗时最长的接口
     *
     * @return {@link SysMonitorInstanceVO.Http} 接口请求统计
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    private SysMonitorInstanceVO.Http captureHttp() {
        List<Timer> timers = meterRegistry.find(HTTP_METRIC).timers().stream()
            .filter(timer -> !EXCLUDED_URIS.contains(timer.getId().getTag("uri")))
            .toList();
        List<Timer> errors = timers.stream()
            .filter(timer -> "SERVER_ERROR".equals(timer.getId().getTag("outcome")))
            .toList();
        return SysMonitorInstanceVO.Http.builder()
            .requestCount(sumCount(timers))
            .errorCount(sumCount(errors))
            .totalTimeMs(sumTotalMs(timers))
            .maxTimeMs(maxMs(timers))
            .slowestRoutes(findSlowestRoutes(timers))
            .build();
    }

    /**
     * 合并同一接口不同状态码的指标，按平均耗时倒序取前几条
     *
     * @param timers 参与统计的接口指标
     * @return {@link List} 慢接口排行
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    private List<SysMonitorInstanceVO.HttpRoute> findSlowestRoutes(List<Timer> timers) {
        Map<String, List<Timer>> routes = timers.stream()
            .filter(timer -> !UNROUTED_URIS.contains(timer.getId().getTag("uri")))
            .collect(Collectors.groupingBy(
                timer -> "%s %s".formatted(timer.getId().getTag("method"), timer.getId().getTag("uri"))));
        return routes.entrySet().stream()
            .map(entry -> {
                double count = sumCount(entry.getValue());
                double average = count == 0 ? 0 : sumTotalMs(entry.getValue()) / count;
                return SysMonitorInstanceVO.HttpRoute.builder()
                    .route(entry.getKey())
                    .count(count)
                    .avgTimeMs(average)
                    .maxTimeMs(maxMs(entry.getValue()))
                    .build();
            })
            .sorted(Comparator.comparing(SysMonitorInstanceVO.HttpRoute::avgTimeMs).reversed())
            .limit(SLOWEST_ROUTE_LIMIT)
            .toList();
    }

    /**
     * 按名称和标签汇总仪表值，负数和 NaN 表示该项不可用，不参与求和
     * 堆内存上限按内存池上报，G1 的部分内存池上限为 -1，直接求和会得到错误结果
     *
     * @param name 指标名
     * @param tags 成对的标签键值
     * @return {@link Double} 汇总值，没有可用数据时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    private Double sumGauges(String name, String... tags) {
        double[] values = meterRegistry.find(name).tags(tags).gauges().stream()
            .mapToDouble(Gauge::value)
            .filter(value -> value >= 0)
            .toArray();
        return values.length == 0 ? null : Arrays.stream(values).sum();
    }

    /**
     * 按名称和标签汇总计数器，logback.events 这类由绑定器维护数值的指标注册成 FunctionCounter，要一起统计
     *
     * @param name 指标名
     * @param tags 成对的标签键值
     * @return {@link Double} 汇总值，指标未注册时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    private Double sumCounters(String name, String... tags) {
        Search search = meterRegistry.find(name).tags(tags);
        Collection<Counter> counters = search.counters();
        Collection<FunctionCounter> functionCounters = search.functionCounters();
        if (counters.isEmpty() && functionCounters.isEmpty()) {
            return null;
        }

        return counters.stream().mapToDouble(Counter::count).sum()
            + functionCounters.stream().mapToDouble(FunctionCounter::count).sum();
    }

    /**
     * 汇总计时器的次数
     *
     * @param timers 计时器
     * @return {@code double} 总次数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    private static double sumCount(Collection<Timer> timers) {
        return timers.stream().mapToDouble(Timer::count).sum();
    }

    /**
     * 汇总计时器的累计毫秒数
     *
     * @param timers 计时器
     * @return {@code double} 累计毫秒数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    private static double sumTotalMs(Collection<Timer> timers) {
        return timers.stream().mapToDouble(timer -> timer.totalTime(TimeUnit.MILLISECONDS)).sum();
    }

    /**
     * 取计时器中最长的一次毫秒数
     *
     * @param timers 计时器
     * @return {@code double} 最长毫秒数，没有计时器时为 0
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    private static double maxMs(Collection<Timer> timers) {
        return timers.stream().mapToDouble(timer -> timer.max(TimeUnit.MILLISECONDS)).max().orElse(0);
    }
}
