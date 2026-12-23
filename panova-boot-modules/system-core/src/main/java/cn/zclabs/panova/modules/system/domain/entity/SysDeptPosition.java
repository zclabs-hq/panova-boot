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

package cn.zclabs.panova.modules.system.domain.entity;

import cn.zclabs.panova.common.entity.AssociationEntity;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 部门岗位关联领域实体
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
public class SysDeptPosition extends AssociationEntity {

    @Serial
    private static final long serialVersionUID = -9212349609652738976L;

    /**
     * 部门ID
     */
    private Long deptId;

    /**
     * 岗位ID
     */
    private Long positionId;

    /**
     * 创建部门岗位关联对象
     *
     * @param deptId     部门ID
     * @param positionId 岗位ID
     * @return {@link SysDeptPosition} 部门岗位关联实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public static SysDeptPosition of(Long deptId, Long positionId) {
        SysDeptPosition entity = new SysDeptPosition();
        entity.setDeptId(deptId);
        entity.setPositionId(positionId);
        return entity;
    }
}
