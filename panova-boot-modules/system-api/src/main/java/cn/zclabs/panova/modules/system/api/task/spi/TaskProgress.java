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

package cn.zclabs.panova.modules.system.api.task.spi;

import cn.zclabs.panova.modules.system.api.task.TaskCancelledException;
import cn.zclabs.panova.modules.system.api.task.dto.TaskOutcomeDTO;

import java.util.function.Supplier;

/**
 * 处理器写入进度和心跳的入口，仅更新 RUNNING 任务
 * 任务已取消或中断时抛出 {@link TaskCancelledException}，处理器应停止并清理中间产物
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-22
 */
public interface TaskProgress {

    /**
     * 写入当前计数并刷新心跳，至少每 30 秒调用一次
     *
     * @param succeeded 已成功的数量
     * @param failed    已失败的数量
     * @throws TaskCancelledException 任务已不在进行中时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    void update(int succeeded, int failed);

    /**
     * 只刷新心跳，处理单个大文件时在复制过程中调用；实现可合并过于频繁的调用
     *
     * @throws TaskCancelledException 任务已不在进行中时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    void heartbeat();

    /**
     * 重新检查发起人的角色和工作区，按当前的数据范围执行下一项
     *
     * @param action 业务操作
     * @param <T>    本次操作的结果类型
     * @return {@code T} 按发起人当前权限执行的结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    default <T> T asInitiator(Supplier<T> action) {
        return action.get();
    }

    /**
     * 在任务仍可完成时一并提交成品文件和任务结果
     *
     * @param product 写入最终文件并返回任务结果的操作
     * @return {@link TaskOutcomeDTO} 已提交的任务结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    default TaskOutcomeDTO publish(Supplier<TaskOutcomeDTO> product) {
        return product.get();
    }
}
