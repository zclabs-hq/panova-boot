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

package cn.zclabs.panova.infrastructure.async;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

/**
 * 合并重复请求的后台处理循环，同一实例同一时刻只处理一批，期间收到新请求时记录标记
 * <p>
 * 用于消息投递和流程 HTTP 调用等队列，由事务提交回调或定时任务请求处理；
 * 多实例之间由调用方通过行锁领取记录，避免重复处理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-24
 */
@Slf4j
@RequiredArgsConstructor
public final class BackgroundBatchLoop {

    /**
     * 名称，用于日志
     */
    private final String name;

    /**
     * 后台处理使用的执行器
     */
    private final TaskExecutor executor;

    /**
     * 批处理回调，领取的记录达到批次上限时返回 true，表示可能还有待处理记录
     */
    private final BooleanSupplier batchTask;

    /**
     * 是否已有处理循环在执行
     */
    private final AtomicBoolean running = new AtomicBoolean();

    /**
     * 是否收到新的处理请求
     */
    private volatile boolean rerunRequested;

    /**
     * 请求后台处理，已有循环在执行时只记录请求
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    public void trigger() {
        // 先记录请求，再争取执行权，避免已有循环遗漏并发到达的请求
        rerunRequested = true;
        if (!running.compareAndSet(false, true)) {
            return;
        }

        try {
            executor.execute(this::runUntilIdle);
        } catch (TaskRejectedException ex) {
            running.set(false);
            log.warn("后台处理线程已停止，等待定时任务再次唤醒, name={}", name);
        }
    }

    /**
     * 连续处理批次，直到没有新请求且当前批次未达到数量上限
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    private void runUntilIdle() {
        // 1. 每批开始前清除请求标记，批次结果不能覆盖执行期间收到的新请求
        try {
            boolean fullBatch;
            do {
                rerunRequested = false;
                fullBatch = batchTask.getAsBoolean();
            } while (fullBatch || rerunRequested);
        } catch (RuntimeException ex) {
            log.warn("后台处理失败，等待下一次唤醒, name={}", name, ex);
        } finally {
            // 2. 无论处理是否成功，都释放执行权，允许后续请求再次启动循环
            running.set(false);
        }

        // 3. 释放执行权后检查请求标记，有请求时再次启动循环
        if (rerunRequested) {
            trigger();
        }
    }
}
