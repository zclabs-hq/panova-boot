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
 * 角色数据对象，映射 sys_role 表
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
@Setter
@ChangeTracked
@TableName("sys_role")
public class SysRoleDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = 5097787202257060604L;

    /**
     * 角色名称
     */
    private String name;

    /**
     * 角色编码，全局唯一，用于权限标识
     */
    private String code;

    /**
     * 描述
     */
    private String description;

    /**
     * 是否系统内置：0-否 1-是（内置角色禁止删除与修改编码）
     */
    private Integer builtin;

    /**
     * 排序值，值越小越靠前
     */
    private Integer sort;

    /**
     * 状态：0-禁用 1-启用
     */
    private Integer status;
}
