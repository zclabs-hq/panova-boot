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

import cn.zclabs.panova.modules.system.domain.entity.SysAnnouncement;

import java.time.Instant;

/**
 * 公告及当前用户的阅读和回执时间
 *
 * @param announcement 公告
 * @param readAt       阅读时间
 * @param receiptAt    回执时间
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
public record VisibleAnnouncement(SysAnnouncement announcement, Instant readAt, Instant receiptAt) {
}
