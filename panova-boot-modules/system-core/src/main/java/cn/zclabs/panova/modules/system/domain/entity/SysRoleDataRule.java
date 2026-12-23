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
 * 角色在某个数据资源上的一条读或写规则
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
@Setter
public class SysRoleDataRule extends AssociationEntity {

    @Serial
    private static final long serialVersionUID = 1235085447805680867L;

    /**
     * 角色 ID
     */
    private Long roleId;

    /**
     * 数据资源编码
     */
    private String resourceCode;

    /**
     * READ 或 WRITE
     */
    private String action;

    /**
     * 范围类型
     */
    private String scopeType;

    /**
     * 自定义范围 ID JSON
     */
    private String scopeIds;

    /**
     * 授权筛选 JSON
     */
    private String scopeFilter;

    /**
     * 组装一条待保存的规则
     *
     * @param roleId       角色
     * @param resourceCode 资源编码
     * @param action       READ 或 WRITE
     * @param scopeType    范围类型
     * @param scopeIds     自定义 ID JSON，可空
     * @param scopeFilter  授权筛选 JSON，可空
     * @return {@link SysRoleDataRule} 规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public static SysRoleDataRule of(Long roleId, String resourceCode, String action, String scopeType,
                                     String scopeIds, String scopeFilter) {
        SysRoleDataRule rule = new SysRoleDataRule();
        rule.setRoleId(roleId);
        rule.setResourceCode(resourceCode);
        rule.setAction(action);
        rule.setScopeType(scopeType);
        rule.setScopeIds(scopeIds);
        rule.setScopeFilter(scopeFilter);
        return rule;
    }
}
