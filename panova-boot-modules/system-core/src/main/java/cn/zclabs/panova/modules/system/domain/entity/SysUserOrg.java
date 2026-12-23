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
 * 用户组织关联领域实体
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
public class SysUserOrg extends AssociationEntity {

    @Serial
    private static final long serialVersionUID = 5752497553225588228L;

    /**
     * 用户ID
     */
    private Long userId;

    /**
     * 组织ID
     */
    private Long orgId;

    /**
     * 是否主组织：0-否 1-是，同一用户仅允许一条为 1
     */
    private Integer primaryFlag;

    /**
     * 创建用户组织关联对象
     *
     * @param userId      用户ID
     * @param orgId       组织ID
     * @param primaryFlag 是否主组织
     * @return {@link SysUserOrg} 用户组织关联实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public static SysUserOrg of(Long userId, Long orgId, Integer primaryFlag) {
        SysUserOrg entity = new SysUserOrg();
        entity.setUserId(userId);
        entity.setOrgId(orgId);
        entity.setPrimaryFlag(primaryFlag);
        return entity;
    }

    /**
     * 判断是否为主组织
     *
     * @return {@code boolean} true 表示主组织
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public boolean isPrimary() {
        return FlagUtils.isTrue(this.primaryFlag);
    }
}
