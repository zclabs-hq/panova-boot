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

package cn.zclabs.panova.common.event;

import cn.zclabs.panova.common.util.UuidUtils;
import lombok.Getter;

import java.time.Instant;

/**
 * 领域事件基类
 * <p>
 * 所有领域事件继承此类，通过 Spring {@code ApplicationEventPublisher} 发布
 * 事件创建后不可变，{@code eventId} 和
 * {@code occurredAt} 自动填充
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
@Getter
public abstract class BaseDomainEvent {

    /**
     * 事件唯一标识，用于关联同一次事件的处理记录
     */
    private final String eventId;
    /**
     * 事件创建时间
     */
    private final Instant occurredAt;

    /**
     * 构造领域事件，自动生成事件 ID 和发生时间
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    protected BaseDomainEvent() {
        this.eventId = UuidUtils.compactUuid();
        this.occurredAt = Instant.now();
    }
}
