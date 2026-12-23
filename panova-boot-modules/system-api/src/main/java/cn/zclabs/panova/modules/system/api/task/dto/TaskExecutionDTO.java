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

import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.modules.system.api.task.spi.TaskType;
import lombok.Builder;

/**
 * 交给处理器的任务快照
 *
 * @param id             任务 ID
 * @param type           任务类型
 * @param tenantId       任务所属租户，平台为空
 * @param ownerId        发起人 ID
 * @param businessModule 关联单据的业务模块，可为空
 * @param businessType   关联单据的业务类型，可为空
 * @param businessId     关联单据的记录 ID，可为空
 * @param businessNo     关联单据的单号，可为空
 * @param total          处理对象总数
 * @param payload        任务输入的 JSON 对象文本
 * @param result         已记下的结构化结果的 JSON 对象文本，浏览器执行的任务确认时使用
 * @param resultFileId   结果文件 ID，到期处理时使用，可为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-22
 */
@Builder
public record TaskExecutionDTO(
    Long id,
    TaskType type,
    Long tenantId,
    Long ownerId,
    String businessModule,
    String businessType,
    Long businessId,
    String businessNo,
    int total,
    String payload,
    String result,
    Long resultFileId
) {

    /**
     * 按处理器约定的结构读取任务输入
     *
     * @param payloadType 输入结构
     * @param <T>         输入类型
     * @return {@code T} 反序列化后的输入
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    public <T> T payloadAs(Class<T> payloadType) {
        return JsonUtils.fromJson(payload, payloadType);
    }

    /**
     * 按处理器约定的结构读取已记下的结果
     *
     * @param resultType 结果结构
     * @param <T>        结果类型
     * @return {@code T} 反序列化后的结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    public <T> T resultAs(Class<T> resultType) {
        return JsonUtils.fromJson(result, resultType);
    }
}
