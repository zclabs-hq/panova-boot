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

package cn.zclabs.panova.modules.system.api.org.dto;

import java.io.Serial;
import java.io.Serializable;

/**
 * 工作区启用部门的选项，供选部门列表按上级组成树
 *
 * @param deptId   部门 ID
 * @param parentId 上级部门 ID，顶级部门为 0
 * @param name     部门名称
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
public record DeptOptionDTO(Long deptId, Long parentId, String name) implements Serializable {

    @Serial
    private static final long serialVersionUID = 7720164408315219386L;
}
