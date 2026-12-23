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

package cn.zclabs.panova.plugins.log.storage.api.dto;

import cn.zclabs.panova.common.enums.OperationType;
import cn.zclabs.panova.common.util.CollectionUtils;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogType;
import lombok.Builder;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * 业务主动记录的操作事件，内容在调用时冻结
 *
 * @param header        日志头
 * @param bizId         业务对象 ID
 * @param bizNo         业务单号
 * @param operationType 操作类型，不为空
 * @param content       操作内容
 * @param reason        操作原因或意见
 * @param extra         操作附加数据，结构按操作类型区分
 * @param apiLogId      关联的入站接口日志 ID；不在请求线程上记录时为空，通过 traceId 关联
 * @param context       执行上下文
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@Builder(toBuilder = true)
public record OperationLogEventDTO(
    LogHeaderDTO header,
    String bizId,
    String bizNo,
    OperationType operationType,
    String content,
    String reason,
    Map<String, Object> extra,
    UUID apiLogId,
    Map<String, Object> context) implements LogEventDTO {

    /**
     * 操作类型必填；冻结附加数据和上下文，避免提交前被后续操作修改
     */
    public OperationLogEventDTO {
        Objects.requireNonNull(operationType, "操作类型不能为空");
        extra = CollectionUtils.copyMap(extra);
        context = CollectionUtils.copyMap(context);
    }

    @Override
    public LogType type() {
        return LogType.OPERATION;
    }

    @Override
    public OperationLogEventDTO withHeader(LogHeaderDTO header) {
        return toBuilder()
            .header(header)
            .build();
    }
}
