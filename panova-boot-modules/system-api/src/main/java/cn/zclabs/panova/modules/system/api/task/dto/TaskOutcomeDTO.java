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

package cn.zclabs.panova.modules.system.api.task.dto;

import lombok.Builder;

import java.time.Duration;

/**
 * 处理器的执行结果
 *
 * @param result       结构化结果，序列化为 JSON 对象，可为空
 * @param resultFileId 结果文件 ID，归属本任务，可为空
 * @param retention    结果文件的保留时长，为空时任务和文件永久保存；附件打包这类临时结果才指定，到期后文件被删除、任务改为已过期
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-22
 */
@Builder
public record TaskOutcomeDTO(Object result, Long resultFileId, Duration retention) {

    /**
     * 指定保留时长时必须为正数
     */
    public TaskOutcomeDTO {
        if (retention != null && (retention.isNegative() || retention.isZero())) {
            throw new IllegalArgumentException("结果文件的保留时长必须为正数");
        }
    }

    /**
     * 只有结构化结果、没有结果文件
     *
     * @param result 结构化结果
     * @return {@link TaskOutcomeDTO} 执行结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    public static TaskOutcomeDTO of(Object result) {
        return TaskOutcomeDTO.builder().result(result).build();
    }
}
