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

package cn.zclabs.panova.modules.system.api.enums;

import cn.zclabs.panova.common.enums.ContractEnum;

import java.util.List;

/**
 * 后台任务状态，取值与 sys_task.status 的约束一致
 * <p>
 * 流转：PENDING → RUNNING → SUCCEEDED / FAILED；PENDING、RUNNING → CANCELLED；SUCCEEDED → EXPIRED
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-22
 */
@ContractEnum(dict = true)
public enum TaskStatus {

    /**
     * 已提交，等待工作线程开始
     */
    PENDING,

    /**
     * 进行中
     */
    RUNNING,

    /**
     * 全部成功
     */
    SUCCEEDED,

    /**
     * 整体失败或有失败项，已成功的部分照常生效
     */
    FAILED,

    /**
     * 发起人已取消
     */
    CANCELLED,

    /**
     * 结果文件已过保留期
     */
    EXPIRED;

    /**
     * 进行中的状态，可以取消，也是中断判断的范围
     */
    public static final List<TaskStatus> ACTIVE = List.of(PENDING, RUNNING);

    /**
     * 是否仍在进行
     *
     * @return {@code boolean} 等待或进行中时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    public boolean isActive() {
        return ACTIVE.contains(this);
    }
}
