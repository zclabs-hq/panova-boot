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
 * 岗位角色关联领域实体
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
@Setter
public class SysPositionRole extends AssociationEntity {

    @Serial
    private static final long serialVersionUID = 7265960691636227120L;

    /**
     * 岗位ID
     */
    private Long positionId;

    /**
     * 角色ID
     */
    private Long roleId;

    /**
     * 创建岗位角色关联对象
     *
     * @param positionId 岗位ID
     * @param roleId     角色ID
     * @return {@link SysPositionRole} 岗位角色关联实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public static SysPositionRole of(Long positionId, Long roleId) {
        SysPositionRole entity = new SysPositionRole();
        entity.setPositionId(positionId);
        entity.setRoleId(roleId);
        return entity;
    }
}
