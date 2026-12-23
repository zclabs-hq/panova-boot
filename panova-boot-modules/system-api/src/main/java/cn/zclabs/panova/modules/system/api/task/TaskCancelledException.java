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

package cn.zclabs.panova.modules.system.api.task;

import java.io.Serial;

/**
 * 任务已被取消或判为中断，处理器收到后停止执行并清理中间产物
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-22
 */
public class TaskCancelledException extends RuntimeException {

    /**
     * 序列化版本
     */
    @Serial
    private static final long serialVersionUID = -3261721745269095513L;

    /**
     * 记录不再进行中的任务
     *
     * @param taskId 任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    public TaskCancelledException(Long taskId) {
        super("任务已不在进行中, taskId=%s".formatted(taskId));
    }
}
