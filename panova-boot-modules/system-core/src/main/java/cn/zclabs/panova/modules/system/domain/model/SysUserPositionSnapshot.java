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
import java.util.Map;

/**
 * 用户岗位摘要
 *
 * @param positionIds               用户所属岗位 ID 集合
 * @param primaryPositionIdByDept   各部门主岗位 ID（key 为部门 ID）
 * @param primaryPositionNameByDept 各部门主岗位名称（key 为部门 ID）
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
public record SysUserPositionSnapshot(List<Long> positionIds, Map<Long, Long> primaryPositionIdByDept,
                                      Map<Long, String> primaryPositionNameByDept) {
}
