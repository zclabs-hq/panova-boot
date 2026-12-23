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

package cn.zclabs.panova.modules.system.controller.vo.announcement;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

/**
 * 平台公告可以投放的租户
 *
 * @param id   租户 ID
 * @param name 租户名称
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Builder
@Schema(title = "公告投放租户")
public record SysAnnouncementTenantVO(
    @Schema(title = "租户 ID") Long id,
    @Schema(title = "租户名称") String name) {
}
