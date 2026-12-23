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

import cn.zclabs.panova.plugins.log.storage.api.enums.LogType;

/**
 * 日志写事件；操作日志走请求线程同步写入；接口、异常、登录可投递缓冲后批量写
 * 数据变更不走此写事件，只认库触发器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
public sealed interface LogEventDTO permits OperationLogEventDTO, ApiLogEventDTO, ExceptionLogEventDTO, LoginLogEventDTO {

    /**
     * 日志类型
     *
     * @return {@link LogType} 类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    LogType type();

    /**
     * 日志头
     *
     * @return {@link LogHeaderDTO} 日志头
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    LogHeaderDTO header();

    /**
     * 替换日志头并返回新日志事件
     *
     * @param header 更新后的日志头
     * @return {@link LogEventDTO} 新事件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    LogEventDTO withHeader(LogHeaderDTO header);
}
