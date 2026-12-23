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

package cn.zclabs.panova.modules.log.controller.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

/**
 * 日志列表和详情共有的事件信息，字段仍按原名称平铺返回
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
public abstract class LogRecordVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 3871156418705456474L;

    /**
     * 主键
     */
    @Schema(title = "主键", description = "UUIDv7。")
    private UUID id;

    /**
     * 事件发生时间
     */
    @Schema(title = "发生时间", description = "事件发生时间。")
    private Instant occurredAt;

    /**
     * 形成记录时间
     */
    @Schema(title = "记录时间", description = "形成记录时间，分区键。")
    private Instant recordedAt;

    /**
     * 追踪标识
     */
    @Schema(title = "追踪标识", description = "一次执行的关联键。")
    private String traceId;

    /**
     * 租户
     */
    @Schema(title = "租户", description = "归属租户。")
    private Long tenantId;


    /**
     * 操作人
     */
    @Schema(title = "操作人", description = "真实操作人。")
    private Long actorId;

    /**
     * 操作人姓名
     */
    @Schema(title = "操作人姓名", description = "操作人姓名快照。")
    private String actorName;

    /**
     * 来源
     */
    @Schema(title = "来源", description = "WEB / API / JOB 等。")
    private String source;

}
