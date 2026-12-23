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
import cn.zclabs.panova.infrastructure.persistence.mybatis.BigintArrayTypeHandler;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.util.List;

/**
 * 用户部门关联数据对象，映射 sys_user_dept 表
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@ChangeTracked
@TableName(value = "sys_user_dept", autoResultMap = true)
public class SysUserDeptDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = 4701952813645207831L;

    /**
     * 用户ID
     */
    private Long userId;

    /**
     * 部门ID
     */
    private Long deptId;

    /**
     * 是否主部门：0-否 1-是，同一用户仅允许一条为 1
     */
    private Integer primaryFlag;

    /**
     * 是否部门负责人：0-否 1-是，同一部门允许多个负责人
     */
    private Integer principalFlag;

    /**
     * 直属上级用户ID数组：该用户在本部门的直属上级，为空表示未设置
     */
    @TableField(typeHandler = BigintArrayTypeHandler.class)
    private List<Long> leaderUserIds;
}
