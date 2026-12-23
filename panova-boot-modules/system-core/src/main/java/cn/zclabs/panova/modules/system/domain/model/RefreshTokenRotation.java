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
 * 登录会话更换刷新令牌的条件和新值，刷新令牌与切换租户共用
 * 只有会话仍为 ACTIVE 且当前刷新令牌哈希与 {@code oldRefreshHash} 一致时才更新
 *
 * @param sessionId           会话主键
 * @param oldRefreshHash      必须匹配的旧刷新令牌哈希
 * @param newRefreshTokenHash 新刷新令牌哈希
 * @param lastActiveAt        本次更换的时间
 * @param expiredAt           新刷新令牌的预计过期时间
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-21
 */
@Builder
public record RefreshTokenRotation(Long sessionId, String oldRefreshHash, String newRefreshTokenHash,
                                   Instant lastActiveAt, Instant expiredAt) {
}
