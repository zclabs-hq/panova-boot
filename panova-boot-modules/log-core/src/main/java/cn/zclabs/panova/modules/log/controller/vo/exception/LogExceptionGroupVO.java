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

package cn.zclabs.panova.modules.log.controller.vo.exception;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;

/**
 * 异常聚合
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(title = "异常聚合", description = "异常聚合。")
public class LogExceptionGroupVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 6529230071067361428L;

    /**
     * 指纹
     */
    @Schema(title = "指纹", description = "问题指纹。")
    private String fingerprint;

    /**
     * 异常类型
     */
    @Schema(title = "异常类型", description = "DEPENDENCY / BUG / BUSINESS 等。")
    private String exceptionType;

    /**
     * 异常类
     */
    @Schema(title = "异常类", description = "异常类全名。")
    private String exceptionClass;

    /**
     * 模块
     */
    @Schema(title = "模块", description = "权限码第一段或 infrastructure。")
    private String module;

    /**
     * 出现次数
     */
    @Schema(title = "出现次数", description = "时间范围内的出现次数。")
    private Long occurrences;

    /**
     * 首次出现
     */
    @Schema(title = "首次出现", description = "时间范围内最早的 occurred_at。")
    private Instant firstSeen;

    /**
     * 最近出现
     */
    @Schema(title = "最近出现", description = "时间范围内最晚的 occurred_at。")
    private Instant lastSeen;

    /**
     * 最近一次消息
     */
    @Schema(title = "最近一次消息", description = "组内最近一次异常的消息，与 latestId 取自同一行。")
    private String latestMessage;

    /**
     * 最近一次主键
     */
    @Schema(title = "最近一次主键", description = "组内最近一次异常的主键，按发生时间和主键倒序取第一条。")
    private String latestId;

}
