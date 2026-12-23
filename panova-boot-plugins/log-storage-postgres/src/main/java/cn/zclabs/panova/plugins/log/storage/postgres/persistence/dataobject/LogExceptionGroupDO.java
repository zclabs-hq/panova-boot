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

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;

/**
 * 异常按 fingerprint、exception_type、exception_class、module 聚合后的读模型，不是表实体
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-16
 */
@Getter
@Setter
public class LogExceptionGroupDO implements Serializable {

    @Serial
    private static final long serialVersionUID = 3915236828937765300L;

    /**
     * 聚合键之一，问题指纹，不为空
     */
    private String fingerprint;

    /**
     * 聚合键之一，异常分类编码，不为空
     */
    private String exceptionType;

    /**
     * 聚合键之一，异常类名，不为空
     */
    private String exceptionClass;

    /**
     * 聚合键之一，业务模块名，不为空
     */
    private String module;

    /**
     * 该聚合键出现次数，由 count(*) 得到
     */
    private Long occurrences;

    /**
     * 组内最早 occurredAt
     */
    private Instant firstSeen;

    /**
     * 组内最晚 occurredAt
     */
    private Instant lastSeen;

    /**
     * 组内最近一次异常的消息，与 latestId 取自同一行
     */
    private String latestMessage;

    /**
     * 组内最近一次异常的主键，按 occurredAt、id 倒序取第一条
     */
    private String latestId;
}
