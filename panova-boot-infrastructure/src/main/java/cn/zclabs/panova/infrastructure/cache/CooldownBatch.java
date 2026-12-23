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

package cn.zclabs.panova.infrastructure.cache;

import java.time.Instant;

/**
 * 冷却期合并计数放行时的累计结果，由 {@link RedisClient#incrementWithCooldown} 返回
 *
 * @param count   上次放行以来的发生次数，含本次
 * @param firstAt 这段时间内的首次发生时间
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-24
 */
public record CooldownBatch(long count, Instant firstAt) {
}
