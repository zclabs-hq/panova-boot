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

package cn.zclabs.panova.plugins.log.storage.postgres.persistence.dataobject;

import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * 单据时间线查询的结果行，由 log_operation 和 log_data_change 合并得到，不对应单张表
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-16
 */
@Getter
@Setter
public class LogOperationTimelineDO {

    /**
     * 操作日志 ID；直接修改为数据变更记录 ID
     */
    private UUID id;

    /**
     * 是否为未经系统的直接修改
     */
    private boolean directChange;

    /**
     * 操作类型编码；直接修改按变更类型对应
     */
    private String operationType;

    /**
     * 来源编码，对应 LogSource 落库文本
     */
    private String source;

    /**
     * 操作内容；直接修改为空
     */
    private String content;

    /**
     * 操作原因或意见
     */
    private String reason;

    /**
     * 操作记录时间
     */
    private Instant occurredAt;

    /**
     * 日志记录生成时间
     */
    private Instant recordedAt;

    /**
     * 操作人姓名
     */
    private String actorName;

    /**
     * 代入时被代入成员的姓名，取自 context；直接修改为空
     */
    private String effectiveUserName;

    /**
     * 执行链路标识
     */
    private String traceId;

    /**
     * 操作附加数据 JSON 文本
     */
    private String extra;

    /**
     * 直接修改的变化明细 JSON 数组文本
     */
    private String changes;

    /**
     * 直接修改对应的物理表名，操作日志为空
     */
    private String tableName;
}
