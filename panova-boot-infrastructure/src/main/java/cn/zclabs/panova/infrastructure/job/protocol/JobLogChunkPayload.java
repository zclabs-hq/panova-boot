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

package cn.zclabs.panova.infrastructure.job.protocol;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 执行器 {@code /log} 响应的数据载荷
 * <p>
 * 显式声明 {@code @JsonProperty("isEnd")} 使调度中心能用 {@code LogData.isEnd} 读取日志结束标志
 *
 * @param fromLineNum 起始行号
 * @param toLineNum   已读取的终止行号
 * @param logContent  本次读取到的日志文本
 * @param isEnd       是否已到达日志末尾
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public record JobLogChunkPayload(int fromLineNum, int toLineNum, String logContent,
                                 @JsonProperty("isEnd") boolean isEnd) {
}
