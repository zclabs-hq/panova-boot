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

package cn.zclabs.panova.plugins.log.storage.api.dto;

import lombok.Builder;

/**
 * 服务端确认的租户筛选与工作区身份，平台按租户筛选时仍保留平台身份
 *
 * @param tenantId        租户筛选值，平台查询为空时不限制租户
 * @param tenantWorkspace 是否来自租户工作区
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@Builder
public record LogTenantFilterDTO(Long tenantId, boolean tenantWorkspace) {
    /**
     * 校验租户工作区始终具有租户 ID
     */
    public LogTenantFilterDTO {
        if (tenantWorkspace && tenantId == null) {
            throw new IllegalArgumentException("租户日志查询缺少租户 ID");
        }
    }
}
