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

package cn.zclabs.panova.modules.system.infrastructure.task;

import cn.zclabs.panova.modules.system.api.task.spi.TaskHandler;
import cn.zclabs.panova.modules.system.api.task.spi.TaskType;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 启动时收集各模块的任务处理器，按类型键查找；同一类型重复登记时启动失败
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-23
 */
@Component
public class TaskHandlerRegistry {

    /**
     * 类型键到处理器的映射
     */
    private final Map<String, TaskHandler> handlers;

    /**
     * 汇总处理器并检查重复登记
     *
     * @param handlers 各模块注册的处理器
     * @throws IllegalStateException 同一类型登记了多个处理器时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    public TaskHandlerRegistry(List<TaskHandler> handlers) {
        Map<String, TaskHandler> collected = new HashMap<>();
        for (TaskHandler handler : handlers) {
            TaskHandler previous = collected.putIfAbsent(handler.type().key(), handler);
            if (previous != null) {
                throw new IllegalStateException("任务类型 %s 重复登记处理器: %s, %s".formatted(handler.type().key(),
                    previous.getClass().getName(), handler.getClass().getName()));
            }
        }
        this.handlers = Map.copyOf(collected);
    }

    /**
     * 按保存的类型键查找处理器
     *
     * @param typeKey 类型键，模块:编码
     * @return {@link Optional} 处理器；没有登记时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    public Optional<TaskHandler> find(String typeKey) {
        return Optional.ofNullable(handlers.get(typeKey));
    }

    /**
     * 取得已登记的处理器，提交任务前调用
     *
     * @param type 任务类型
     * @return {@link TaskHandler} 处理器
     * @throws IllegalStateException 类型没有登记处理器时抛出，属于编码错误
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    public TaskHandler require(TaskType type) {
        TaskHandler handler = handlers.get(type.key());
        if (handler == null) {
            throw new IllegalStateException("任务类型 %s 没有登记处理器".formatted(type.key()));
        }
        return handler;
    }
}
