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

import cn.zclabs.panova.infrastructure.log.LogProperties;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogEventDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Collection;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 日志事件有界缓冲，满则入队失败并节流告警
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@Slf4j
@Component
public class LogBuffer {

    /**
     * 队列满载告警之间的最小纳秒间隔
     */
    private static final long WARN_INTERVAL_NANOS = TimeUnit.SECONDS.toNanos(60);

    /**
     * 等待异步落库的有界日志队列
     */
    private final ArrayBlockingQueue<LogEventDTO> queue;
    /**
     * 上次满载告警的单调时钟时间，供告警节流使用
     */
    private final AtomicLong lastWarnAtNanos;

    /**
     * 按配置容量建队列
     *
     * @param properties 日志配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public LogBuffer(LogProperties properties) {
        this.queue = new ArrayBlockingQueue<>(properties.getBuffer().getCapacity());
        // 原点取构造时刻减去节流窗口，首次入队失败立即告警，不依赖 nanoTime 绝对值
        this.lastWarnAtNanos = new AtomicLong(System.nanoTime() - WARN_INTERVAL_NANOS);
    }

    /**
     * 非阻塞尝试入队，队列满时返回 false 并节流告警，备用通道处理由调用方负责
     *
     * @param event 日志事件
     * @return {@code boolean} 入队成功为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public boolean offer(LogEventDTO event) {
        boolean accepted = queue.offer(event);
        if (accepted) {
            return true;
        }
        long now = System.nanoTime();
        long previous = lastWarnAtNanos.get();
        if (now - previous >= WARN_INTERVAL_NANOS && lastWarnAtNanos.compareAndSet(previous, now)) {
            log.warn("日志缓冲区已满，{} 事件入队失败，将落到 log-fallback.jsonl, capacity={}", event.type(),
                queue.size() + queue.remainingCapacity());
        }
        return false;
    }

    /**
     * 阻塞取出一个事件
     *
     * @param timeout 等待上限
     * @return {@link LogEventDTO} 事件；超时为 {@code null}
     * @throws InterruptedException 等待被中断
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public LogEventDTO poll(Duration timeout) throws InterruptedException {
        return queue.poll(timeout.toMillis(), TimeUnit.MILLISECONDS);
    }

    /**
     * 批量取出
     *
     * @param target 目标集合
     * @param max    最多条数
     * @return {@code int} 实际取出条数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public int drainTo(Collection<? super LogEventDTO> target, int max) {
        return queue.drainTo(target, max);
    }

    /**
     * 当前缓冲条数
     *
     * @return {@code int} 条数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public int size() {
        return queue.size();
    }
}
