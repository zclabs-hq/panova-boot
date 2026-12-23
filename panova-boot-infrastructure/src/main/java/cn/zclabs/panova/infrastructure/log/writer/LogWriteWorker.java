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

package cn.zclabs.panova.infrastructure.log.writer;

import cn.zclabs.panova.infrastructure.ipregion.IpRegionLookup;
import cn.zclabs.panova.infrastructure.log.LogProperties;
import cn.zclabs.panova.plugins.log.storage.api.LogStorage;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogEventDTO;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogHeaderDTO;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogType;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.SmartLifecycle;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/**
 * 后台批量写入日志缓冲，失败时尝试备用日志通道
 * 入队不表示已持久化，停机只等待指定时长
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@Slf4j
@Component
public class LogWriteWorker implements SmartLifecycle {

    /**
     * 停机等待期间检查剩余缓冲的间隔
     *
     * @since 1.0.0 - 2026-05-01
     */
    private static final long STOP_POLL_INTERVAL_MILLIS = 10L;

    /**
     * 停机时等待日志写入结束的最长纳秒数
     */
    private static final long STOP_WAIT_NANOS = TimeUnit.SECONDS.toNanos(5);

    /**
     * 写入前按客户端 IP 查询归属地
     */
    private final IpRegionLookup ipRegionLookup;

    /**
     * 等待批量写入的日志队列
     */
    private final LogBuffer buffer;

    /**
     * 未启用存储插件或写入失败时，把事件落到 log-fallback.jsonl
     */
    private final LogFallbackAppender fallbackAppender;

    /**
     * 批次大小和轮询等待时间配置
     */
    private final LogProperties properties;

    /**
     * 存储插件注册的日志存储，未启用存储插件时为空
     */
    private final ObjectProvider<LogStorage> logStorageProvider;

    /**
     * 执行日志消费循环的受管线程执行器
     */
    private final TaskExecutor logWriterExecutor;

    /**
     * 消费循环是否仍接受运行调度，停止后继续排空已有日志
     */
    private volatile boolean running;

    /**
     * 当前执行消费循环的线程，用于判断写入线程是否仍存活
     */
    private volatile Thread flushThread;

    /**
     * 已进入批次写入、尚未完成处理的事件数，用于停机等待，不表示已落库数量
     */
    private final AtomicInteger inFlight = new AtomicInteger();

    /**
     * 注入缓冲、配置与写入依赖
     *
     * @param buffer             日志缓冲
     * @param properties         日志配置
     * @param logStorageProvider 存储插件注册的日志存储
     * @param ipRegionLookup     IP 归属地查询
     * @param fallbackAppender   写入 log-fallback.jsonl 的通道
     * @param logWriterExecutor  写入执行器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public LogWriteWorker(
        LogBuffer buffer,
        LogProperties properties,
        ObjectProvider<LogStorage> logStorageProvider,
        IpRegionLookup ipRegionLookup,
        LogFallbackAppender fallbackAppender,
        @Qualifier("logWriterExecutor") TaskExecutor logWriterExecutor) {
        this.buffer = buffer;
        this.properties = properties;
        this.logStorageProvider = logStorageProvider;
        this.ipRegionLookup = ipRegionLookup;
        this.fallbackAppender = fallbackAppender;
        this.logWriterExecutor = logWriterExecutor;
    }

    /**
     * 启动写入循环
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    @Override
    public void start() {
        if (isRunning()) {
            return;
        }
        running = true;
        logWriterExecutor.execute(() -> {
            flushThread = Thread.currentThread();
            try {
                runLoop();
            } finally {
                flushThread = null;
            }
        });
    }

    /**
     * 停止继续运行的标记，最多等待五秒处理剩余事件，超时或中断后返回
     * 消费循环仍按自身退出条件处理缓冲，本方法不强制终止写入线程
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    @Override
    public void stop() {
        running = false;
        long deadline = System.nanoTime() + STOP_WAIT_NANOS;
        while (hasPendingWork() && System.nanoTime() < deadline) {
            try {
                TimeUnit.MILLISECONDS.sleep(STOP_POLL_INTERVAL_MILLIS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    /**
     * 判断是否仍有等待处理或正在处理的日志事件
     *
     * @return {@code boolean} 仍有未处理完的事件时为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    private boolean hasPendingWork() {
        return buffer.size() > 0 || inFlight.get() > 0;
    }

    /**
     * 循环是否仍在运行
     *
     * @return {@code boolean} 运行中为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    @Override
    public boolean isRunning() {
        Thread thread = flushThread;
        return running && thread != null && thread.isAlive();
    }

    /**
     * 使用 SmartLifecycle 默认相位，不在此处定义与其他自定义生命周期组件的先后关系
     *
     * @return {@code int} 默认相位
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    @Override
    public int getPhase() {
        return DEFAULT_PHASE;
    }

    /**
     * 由当前调用线程取出缓冲中的事件并同步处理，供测试使用，不等待其他线程正在处理的批次
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    void flushNow() {
        List<LogEventDTO> batch = new ArrayList<>();
        buffer.drainTo(batch, Integer.MAX_VALUE);
        flushTracked(batch);
    }

    /**
     * 批量处理事件，处理期间将本批数量计入正在处理的事件数
     *
     * @param batch 本轮事件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    private void flushTracked(List<LogEventDTO> batch) {
        if (batch.isEmpty()) {
            return;
        }
        inFlight.addAndGet(batch.size());
        try {
            flush(batch);
        } finally {
            inFlight.addAndGet(-batch.size());
        }
    }

    /**
     * 轮询缓冲并批量写入
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    private void runLoop() {
        Duration flushInterval = properties.getBuffer().getFlushInterval();
        int batchSize = properties.getBuffer().getBatchSize();

        // 1. 运行期间持续消费，停止后继续处理缓冲中尚未写入的日志
        while (running || hasPendingWork()) {
            try {
                LogEventDTO first = buffer.poll(flushInterval);
                if (first == null) {
                    continue;
                }
                List<LogEventDTO> batch = new ArrayList<>();
                batch.add(first);
                buffer.drainTo(batch, batchSize - 1);
                flushTracked(batch);
            } catch (InterruptedException ex) {
                // 2. 中断后尝试将队列剩余事件交给备用通道，再退出消费循环
                Thread.currentThread().interrupt();
                drainRemainingToFallback();
                return;
            } catch (Throwable ex) {
                // 3. Error 也会停掉唯一消费线程；记下后继续，避免缓冲只剩满载告警
                log.error("日志写入循环异常，继续下一轮", ex);
            }
        }
    }

    /**
     * 排空缓冲并落到 log-fallback.jsonl，只在消费线程退出前调用
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    private void drainRemainingToFallback() {
        List<LogEventDTO> remaining = new ArrayList<>();
        buffer.drainTo(remaining, Integer.MAX_VALUE);
        if (remaining.isEmpty()) {
            return;
        }
        log.warn("日志写入线程中断，剩余 {} 条落到 log-fallback.jsonl", remaining.size());
        fallbackAppender.appendAll(remaining);
    }

    /**
     * 按类型分组后批量写入
     *
     * @param batch 本轮事件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    private void flush(List<LogEventDTO> batch) {
        // 1. 补全客户端归属地，再按首次出现的日志类型分组；补全失败时整批落到 log-fallback.jsonl，不能让本批消失
        Map<LogType, List<LogEventDTO>> groups;
        try {
            groups = batch.stream()
                .map(this::withClientRegion)
                .collect(Collectors.groupingBy(LogEventDTO::type, LinkedHashMap::new, Collectors.toList()));
        } catch (RuntimeException ex) {
            log.warn("日志分组失败，整批落到 log-fallback.jsonl, size={}", batch.size(), ex);
            fallbackAppender.appendAll(batch);
            return;
        }

        // 2. 未启用存储插件时整批落到 log-fallback.jsonl
        LogStorage storage = logStorageProvider.getIfAvailable();
        if (storage == null) {
            log.warn("未启用日志存储插件，整批落到 log-fallback.jsonl, size={}", batch.size());
            groups.values().forEach(fallbackAppender::appendAll);
            return;
        }

        // 3. 每组独立批量写入，失败组落到 log-fallback.jsonl，不影响其他类型
        groups.forEach((type, group) -> {
            try {
                storage.writeAll(group);
            } catch (RuntimeException ex) {
                // 4. 批量失败后逐条重试，只把单条重试仍失败的事件交给备用通道
                log.warn("日志批量写入失败，改为逐条重试, type={}, size={}", type, group.size(), ex);
                retryGroupOneByOne(storage, type, group);
            }
        });
    }

    /**
     * 按客户端 IP 补全日志头的归属地，没有 IP 时原样返回，查询异常交给调用方处理
     *
     * @param event 日志事件
     * @return {@link LogEventDTO} 补全归属地后的事件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    private LogEventDTO withClientRegion(LogEventDTO event) {
        LogHeaderDTO header = event.header();
        if (!StringUtils.isNotBlank(header.clientIp())) {
            return event;
        }
        return event.withHeader(header.withClientRegion(ipRegionLookup.searchFormatted(header.clientIp())));
    }

    /**
     * 批量失败后逐条写入，只把仍然失败的事件落到 log-fallback.jsonl
     *
     * @param storage 已取到的日志存储
     * @param type    日志类型
     * @param group   同类型事件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    private void retryGroupOneByOne(LogStorage storage, LogType type, List<LogEventDTO> group) {
        List<LogEventDTO> failed = new ArrayList<>();
        for (LogEventDTO event : group) {
            try {
                storage.writeAll(List.of(event));
            } catch (RuntimeException retryEx) {
                log.warn("日志单条写入失败，落到 log-fallback.jsonl, type={}", type, retryEx);
                failed.add(event);
            }
        }
        if (failed.isEmpty()) {
            return;
        }

        fallbackAppender.appendAll(failed);
    }
}
