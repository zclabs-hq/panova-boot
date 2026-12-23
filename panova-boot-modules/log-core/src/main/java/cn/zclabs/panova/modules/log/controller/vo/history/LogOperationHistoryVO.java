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

package cn.zclabs.panova.modules.log.controller.vo.history;

import cn.zclabs.panova.common.enums.OperationType;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 单据操作记录，包含系统操作和数据库直接修改
 *
 * @param id                操作日志 ID；直接修改为数据变更记录 ID
 * @param operationType     操作类型
 * @param source            执行来源，取值同日志来源
 * @param content           操作内容；直接修改为空
 * @param reason            操作原因或意见
 * @param occurredAt        操作记录时间
 * @param actorName         操作人姓名；代入时为真实操作人
 * @param effectiveUserName 代入时被代入成员的姓名；未代入或直接修改为空
 * @param extra             操作附加数据，结构按操作类型区分
 * @param changes           本单据被修改的字段，同一请求的多次修改按字段合并
 * @param relatedChanges    同一次请求中其他数据的变更数量
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
public record LogOperationHistoryVO(UUID id, OperationType operationType, String source, String content,
                                    String reason, Instant occurredAt, String actorName, String effectiveUserName,
                                    Map<String, Object> extra,
                                    List<LogOperationFieldChangeVO> changes,
                                    List<LogOperationRelatedChangeVO> relatedChanges) implements Serializable {

    @Serial
    private static final long serialVersionUID = 5072729259855066715L;

}
