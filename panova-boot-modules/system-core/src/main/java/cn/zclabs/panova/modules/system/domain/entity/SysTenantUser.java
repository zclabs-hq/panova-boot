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

import cn.zclabs.panova.common.entity.BaseEntity;
import cn.zclabs.panova.common.entity.HasTenant;
import cn.zclabs.panova.common.enums.CommonStatus;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;

/**
 * 租户成员关系领域实体
 * <p>
 * 记录用户加入的租户及其在该租户内当前选择的组织、部门和岗位
 * 同一用户可同时持有平台角色并加入多个租户，但同一租户内不重复添加同一用户
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@SuperBuilder
public class SysTenantUser extends BaseEntity implements HasTenant {

    @Serial
    private static final long serialVersionUID = 2690020963090843176L;

    /**
     * 租户ID
     */
    private Long tenantId;

    /**
     * 用户ID
     */
    private Long userId;

    /**
     * 成员状态：0-禁用 1-启用
     */
    private Integer status;

    /**
     * 成员加入来源，取值见 {@link cn.zclabs.panova.modules.system.api.enums.TenantMemberJoinSource}
     */
    private Integer joinSource;

    /**
     * 当前工作组织ID
     */
    private Long currentOrgId;

    /**
     * 当前工作部门ID
     */
    private Long currentDeptId;

    /**
     * 当前工作岗位ID
     */
    private Long currentPositionId;

    /**
     * 判断成员关系是否启用
     *
     * @return {@code boolean} true 表示启用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public boolean isEnabled() {
        return CommonStatus.ENABLED.matches(this.status);
    }
}
