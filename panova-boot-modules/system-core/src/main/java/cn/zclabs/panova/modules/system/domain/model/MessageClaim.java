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

import java.time.Instant;

/**
 * 后台领取到的一条消息或投递，只带切换工作区和确认领取归属需要的信息
 *
 * @param id        消息或投递 ID
 * @param tenantId  所属租户，平台为空；处理时切换到这个工作区
 * @param claimedAt 领取时写入的更新时间；行被超时重新领取后会变化，旧执行者据此放弃写入
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
public record MessageClaim(Long id, Long tenantId, Instant claimedAt) {
}
