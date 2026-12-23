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
import cn.zclabs.panova.common.util.FlagUtils;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 用户岗位关联领域实体
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
public class SysUserPosition extends AssociationEntity {

    @Serial
    private static final long serialVersionUID = -7494328053379635255L;

    /**
     * 用户ID
     */
    private Long userId;

    /**
     * 岗位ID
     */
    private Long positionId;

    /**
     * 部门ID
     */
    private Long deptId;

    /**
     * 是否主岗位：0-否 1-是
     */
    private Integer primaryFlag;

    /**
     * 创建用户岗位关联对象
     *
     * @param userId      用户ID
     * @param positionId  岗位ID
     * @param deptId      部门ID
     * @param primaryFlag 是否主岗位
     * @return {@link SysUserPosition} 用户岗位关联实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public static SysUserPosition of(Long userId, Long positionId, Long deptId, Integer primaryFlag) {
        SysUserPosition entity = new SysUserPosition();
        entity.setUserId(userId);
        entity.setPositionId(positionId);
        entity.setDeptId(deptId);
        entity.setPrimaryFlag(primaryFlag);
        return entity;
    }

    /**
     * 判断是否为主岗位
     *
     * @return {@code boolean} true 表示主岗位
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public boolean isPrimary() {
        return FlagUtils.isTrue(this.primaryFlag);
    }
}
