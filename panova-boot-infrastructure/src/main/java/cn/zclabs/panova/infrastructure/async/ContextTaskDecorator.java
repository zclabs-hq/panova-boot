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

import cn.zclabs.panova.common.context.ThreadContext;
import org.jspecify.annotations.NonNull;
import org.springframework.core.task.TaskDecorator;

/**
 * 把提交线程的 {@link ThreadContext} 传到工作线程，任务结束后恢复工作线程原值
 * <p>
 * 工作线程可能已有调用上下文，执行前先备份，结束后恢复，而不是一律清空
 * 本装饰器只传播 {@link ThreadContext} 已登记的 ThreadLocal，由 {@link AsyncConfiguration} 注册为 Bean
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-24
 */
public class ContextTaskDecorator implements TaskDecorator {

    /**
     * 在提交线程捕获上下文，返回在工作线程临时绑定该快照的任务
     * <p>
     * 目标任务正常返回或抛出异常后都恢复工作线程原上下文，不捕获或改写目标任务的异常
     *
     * @param runnable 待执行任务
     * @return {@link Runnable} 带上下文绑定和恢复的任务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    @Override
    public @NonNull Runnable decorate(@NonNull Runnable runnable) {
        ThreadContext submitted = ThreadContext.capture();
        return () -> {
            ThreadContext backup = ThreadContext.capture();
            submitted.restore();
            try {
                runnable.run();
            } finally {
                backup.restore();
            }
        };
    }
}
