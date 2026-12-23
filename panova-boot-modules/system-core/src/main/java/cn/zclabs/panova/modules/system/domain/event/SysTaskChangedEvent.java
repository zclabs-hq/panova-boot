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

package cn.zclabs.panova.modules.system.domain.event;

import cn.zclabs.panova.common.event.BaseDomainEvent;
import cn.zclabs.panova.modules.system.api.enums.TaskStatus;
import cn.zclabs.panova.modules.system.domain.entity.SysTask;
import lombok.Getter;

/**
 * 一个后台任务的状态或进度有变化，事务提交后把最新的状态和计数推送给发起人的在线会话
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-22
 */
@Getter
public class SysTaskChangedEvent extends BaseDomainEvent {

    /**
     * 任务所属工作区，平台为空
     */
    private final Long tenantId;

    /**
     * 任务发起人
     */
    private final Long userId;

    /**
     * 任务 ID
     */
    private final Long taskId;

    /**
     * 变化后的状态
     */
    private final TaskStatus status;

    /**
     * 处理对象总数
     */
    private final int total;

    /**
     * 成功数
     */
    private final int succeeded;

    /**
     * 失败数
     */
    private final int failed;

    /**
     * 按任务当前的状态和计数构造事件
     *
     * @param task 变化后的任务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    public SysTaskChangedEvent(SysTask task) {
        super();
        this.tenantId = task.getTenantId();
        this.userId = task.getCreatedBy();
        this.taskId = task.getId();
        this.status = task.getStatus();
        this.total = task.getTotal();
        this.succeeded = task.getSucceeded();
        this.failed = task.getFailed();
    }
}
