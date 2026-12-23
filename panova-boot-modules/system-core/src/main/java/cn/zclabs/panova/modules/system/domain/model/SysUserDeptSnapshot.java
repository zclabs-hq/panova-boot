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
 * 用户部门摘要
 *
 * @param deptIds          用户所属部门 ID 集合
 * @param primaryDeptId    主部门 ID
 * @param primaryDeptName  主部门名称
 * @param principalDeptIds 当前租户有效的负责部门 ID
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
public record SysUserDeptSnapshot(List<Long> deptIds, Long primaryDeptId, String primaryDeptName,
                                  List<Long> principalDeptIds) {
}
