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

import cn.zclabs.panova.common.tree.FlatTreeBuilder;
import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeTracked;
import cn.zclabs.panova.infrastructure.persistence.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 部门数据对象，映射 sys_dept 表
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@ChangeTracked
@TableName("sys_dept")
public class SysDeptDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = 5849104792563817423L;

    /**
     * 所属组织 ID，关联 sys_org.id
     */
    private Long orgId;

    /**
     * 父节点 ID，同组织内的顶级部门为 {@link FlatTreeBuilder#ROOT_PARENT_ID}
     */
    private Long parentId;

    /**
     * 祖先节点 ID 串，逗号分隔，如 0,1,10，支持快速子树查询与数据权限过滤
     */
    private String ancestors;

    /**
     * 层级深度，同组织内根部门=1
     */
    private Integer level;

    /**
     * 部门名称
     */
    private String name;

    /**
     * 部门编码，同组织内唯一
     */
    private String code;

    /**
     * 排序值，值越小越靠前
     */
    private Integer sort;

    /**
     * 状态：0-禁用 1-启用
     */
    private Integer status;
}
