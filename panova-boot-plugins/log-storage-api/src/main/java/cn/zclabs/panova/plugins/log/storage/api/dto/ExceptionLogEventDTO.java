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

import cn.zclabs.panova.plugins.log.storage.api.enums.LogExceptionType;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogType;
import lombok.Builder;

import java.util.Map;

/**
 * 异常日志写事件，可投递缓冲后批量写
 *
 * @param header         日志头
 * @param module         模块，写入数据库时不能为空
 * @param exceptionType  异常分类，写入数据库时不能为空
 * @param errorCode      错误码，可空
 * @param exceptionClass 异常类全名，写入数据库时不能为空
 * @param rootClass      根因类全名
 * @param message        异常消息，写入数据库时不能为空
 * @param stackTrace     堆栈
 * @param fingerprint    问题指纹，SHA-256；聚合键还含 exception_type、exception_class、module
 * @param context        上下文，写入数据库时不能为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
@Builder(toBuilder = true)
public record ExceptionLogEventDTO(
    LogHeaderDTO header,
    String module,
    LogExceptionType exceptionType,
    String errorCode,
    String exceptionClass,
    String rootClass,
    String message,
    String stackTrace,
    String fingerprint,
    Map<String, Object> context) implements LogEventDTO {

    /**
     * {@inheritDoc}
     *
     * @return {@link LogType} 异常日志
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    @Override
    public LogType type() {
        return LogType.EXCEPTION;
    }

    /**
     * 替换日志头并返回新日志事件
     *
     * @param header 更新后的日志头
     * @return {@link ExceptionLogEventDTO} 新事件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    @Override
    public ExceptionLogEventDTO withHeader(LogHeaderDTO header) {
        return toBuilder()
            .header(header)
            .build();
    }
}
