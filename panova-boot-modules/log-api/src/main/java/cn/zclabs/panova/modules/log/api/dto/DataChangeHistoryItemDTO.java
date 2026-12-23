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

package cn.zclabs.panova.modules.log.api.dto;

import lombok.*;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;
import java.util.List;

/**
 * 单行数据变更履历项，给业务单据详情页用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataChangeHistoryItemDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 3407354960859526137L;

    /**
     * 日志主键
     */
    private String id;

    /**
     * 事件发生时间
     */
    private Instant occurredAt;

    /**
     * 变更类型
     */
    private String changeKind;

    /**
     * 来源
     */
    private String source;

    /**
     * 操作人
     */
    private Long actorId;

    /**
     * 操作人姓名
     */
    private String actorName;

    /**
     * 追踪标识
     */
    private String traceId;

    /**
     * 变化列名
     */
    private List<String> changedFields;

    /**
     * 变化明细 jsonb 原文
     */
    private String changes;
}
