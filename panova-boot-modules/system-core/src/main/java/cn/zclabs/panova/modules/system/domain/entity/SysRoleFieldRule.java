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
 * 角色在某个资源字段上的一条字段级权限规则
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Getter
@Setter
public class SysRoleFieldRule extends AssociationEntity {

    @Serial
    private static final long serialVersionUID = 8913103330241767202L;

    /**
     * 角色 ID
     */
    private Long roleId;

    /**
     * 资源编码
     */
    private String resourceCode;

    /**
     * 受控字段键
     */
    private String fieldKey;

    /**
     * 字段权限级别（EDITABLE / READ_ONLY / HIDDEN）
     */
    private String permissionLevel;

    /**
     * 组装一条待保存的角色字段权限规则
     *
     * @param roleId          角色 ID
     * @param resourceCode    资源编码
     * @param fieldKey        字段键
     * @param permissionLevel 权限级别编码
     * @return {@link SysRoleFieldRule} 规则实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public static SysRoleFieldRule of(Long roleId, String resourceCode, String fieldKey, String permissionLevel) {
        SysRoleFieldRule rule = new SysRoleFieldRule();
        rule.setRoleId(roleId);
        rule.setResourceCode(resourceCode);
        rule.setFieldKey(fieldKey);
        rule.setPermissionLevel(permissionLevel);
        return rule;
    }
}
