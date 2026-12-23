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

import java.util.List;

/**
 * 用户组织摘要
 *
 * @param orgIds         用户所属组织 ID 集合
 * @param primaryOrgId   主组织 ID
 * @param primaryOrgName 主组织名称
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
public record SysUserOrgSnapshot(List<Long> orgIds, Long primaryOrgId, String primaryOrgName) {
}
