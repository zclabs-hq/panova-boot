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

package cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject;

import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeIgnored;
import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeTracked;
import cn.zclabs.panova.infrastructure.persistence.dataobject.BaseDO;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTable;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 租户成员数据对象，映射 sys_tenant_user 表
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@TenantIgnoreTable
@ChangeTracked
@TableName("sys_tenant_user")
public class SysTenantUserDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = -1429083712739184522L;

    /**
     * 用户ID，关联 sys_user.id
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
     * 当前工作组织ID，按租户成员独立保存
     */
    @ChangeIgnored
    private Long currentOrgId;

    /**
     * 当前工作部门ID，按租户成员独立保存
     */
    @ChangeIgnored
    private Long currentDeptId;

    /**
     * 当前工作岗位ID，按租户成员独立保存
     */
    @ChangeIgnored
    private Long currentPositionId;

    /**
     * 租户ID，关联 sys_tenant.id
     */
    private Long tenantId;
}
