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
import org.apache.commons.lang3.ObjectUtils;

import java.io.Serial;
import java.util.List;

/**
 * 用户部门关联领域实体
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
public class SysUserDept extends AssociationEntity {

    @Serial
    private static final long serialVersionUID = -5802631547432107771L;

    /**
     * 用户ID
     */
    private Long userId;

    /**
     * 部门ID
     */
    private Long deptId;

    /**
     * 是否主部门：0-否 1-是
     */
    private Integer primaryFlag;

    /**
     * 是否部门负责人：0-否 1-是
     */
    private Integer principalFlag;

    /**
     * 直属上级用户ID列表：该用户在本部门的直属上级，为空表示未设置
     */
    private List<Long> leaderUserIds;

    /**
     * 创建用户部门关联对象
     *
     * @param userId        用户ID
     * @param deptId        部门ID
     * @param primaryFlag   是否主部门
     * @param principalFlag 是否部门负责人
     * @param leaderUserIds 直属上级用户ID列表，可为空
     * @return {@link SysUserDept} 用户部门关联实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public static SysUserDept of(Long userId, Long deptId, Integer primaryFlag, Integer principalFlag,
                                 List<Long> leaderUserIds) {
        SysUserDept entity = new SysUserDept();
        entity.setUserId(userId);
        entity.setDeptId(deptId);
        entity.setPrimaryFlag(primaryFlag);
        entity.setPrincipalFlag(principalFlag);
        entity.setLeaderUserIds(ObjectUtils.isEmpty(leaderUserIds) ? null : List.copyOf(leaderUserIds));
        return entity;
    }

    /**
     * 判断是否为主部门
     *
     * @return {@code boolean} true 表示主部门
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public boolean isPrimary() {
        return FlagUtils.isTrue(this.primaryFlag);
    }
}
