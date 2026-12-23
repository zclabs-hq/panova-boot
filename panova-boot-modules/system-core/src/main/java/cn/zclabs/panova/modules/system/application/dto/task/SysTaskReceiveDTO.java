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

package cn.zclabs.panova.modules.system.application.dto.task;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Getter;
import lombok.Setter;

/**
 * 浏览器执行的任务交给后端一个处理对象的原件时，随原件提交的任务信息
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-22
 */
@Getter
@Setter
public class SysTaskReceiveDTO {

    /**
     * 任务 ID，由准备接口返回
     */
    @NotNull(message = "{task.validation.id.required}")
    private Long taskId;

    /**
     * 处理对象在任务中的批内序号，从 0 开始
     */
    @NotNull
    @PositiveOrZero
    private Integer taskIndex;
}
