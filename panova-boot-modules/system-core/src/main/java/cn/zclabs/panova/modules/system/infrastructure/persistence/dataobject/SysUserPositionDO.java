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
 * 用户岗位关联数据对象，映射 sys_user_position 表
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@ChangeTracked
@TableName("sys_user_position")
public class SysUserPositionDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = -7419253081647205936L;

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
}
