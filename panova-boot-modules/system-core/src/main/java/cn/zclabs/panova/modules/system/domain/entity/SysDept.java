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
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.tree.FlatTreeBuilder;
import cn.zclabs.panova.common.tree.MaterializedPathChange;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;

/**
 * 部门领域实体
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
public class SysDept extends BaseEntity implements MaterializedPathChange.Node {

    @Serial
    private static final long serialVersionUID = 4456150976381780183L;

    /**
     * 所属组织 ID，关联 sys_org.id
     */
    private Long orgId;

    /**
     * 父节点 ID，同组织内的顶级部门为 {@link FlatTreeBuilder#ROOT_PARENT_ID}
     */
    private Long parentId;

    /**
     * 祖先节点 ID 串，逗号分隔，如 0,1,10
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

    /**
     * 判断是否为顶级部门
     *
     * @return {@code boolean} true 表示顶级部门
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public boolean isRoot() {
        return parentId == null || parentId == FlatTreeBuilder.ROOT_PARENT_ID;
    }

    /**
     * 判断部门是否启用
     *
     * @return {@code boolean} true 表示启用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public boolean isEnabled() {
        return CommonStatus.ENABLED.matches(this.status);
    }
}
