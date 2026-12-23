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

package cn.zclabs.panova.modules.system.domain.model;

import lombok.Builder;

import java.time.Instant;

/**
 * 刷新旋转后带回的会话主键和新过期时间
 *
 * @param sessionId 会话主键
 * @param expiredAt 新过期时间
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-21
 */
@Builder
public record LoginSessionRotationResult(Long sessionId, Instant expiredAt) {
}
