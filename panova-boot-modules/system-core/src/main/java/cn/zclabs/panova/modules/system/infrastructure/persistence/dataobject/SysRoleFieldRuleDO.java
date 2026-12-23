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

import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeTracked;
import cn.zclabs.panova.infrastructure.persistence.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 角色字段权限规则数据对象，映射 sys_role_field_rule
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Getter
@Setter
@ChangeTracked
@TableName("sys_role_field_rule")
public class SysRoleFieldRuleDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = 803345249558166673L;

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
     * 字段权限级别
     */
    private String permissionLevel;
}
