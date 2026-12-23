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

package cn.zclabs.panova.modules.system.controller.vo.dept;

import cn.zclabs.panova.common.core.BaseVO;
import cn.zclabs.panova.common.tree.FlatTreeBuilder;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;

/**
 * 部门响应对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@SuperBuilder
@Schema(title = "系统部门", description = "系统部门的层级、名称、状态和排序信息。")
public class SysDeptVO extends BaseVO {

    @Serial
    private static final long serialVersionUID = 3047182956403872619L;

    /**
     * 所属组织 ID
     */
    @Schema(title = "所属组织 ID", description = "用于标识所属组织的唯一编号。", example = "1925334124419710977")
    private Long orgId;

    /**
     * 父节点 ID，同组织内的顶级部门为 {@link FlatTreeBuilder#ROOT_PARENT_ID}
     */
    @Schema(title = "父节点 ID", description = "父节点 ID；传 0 表示顶级节点。", example = "0")
    private Long parentId;

    /**
     * 祖先节点 ID 串
     */
    @Schema(title = "祖先节点 ID 串", description = "从根节点到父节点的标识路径，使用逗号分隔。", example = "0")
    private String ancestors;

    /**
     * 层级深度
     */
    @Schema(title = "层级深度", description = "当前节点在树形结构中的层级深度。", example = "1")
    private Integer level;

    /**
     * 部门名称
     */
    @Schema(title = "部门名称", description = "用于展示和识别部门的名称。", example = "研发部")
    private String name;

    /**
     * 部门编码
     */
    @Schema(title = "部门编码", description = "用于识别部门的业务编码。", example = "DEV")
    private String code;

    /**
     * 排序值
     */
    @Schema(title = "排序值", description = "控制同级数据的展示顺序，数值越小越靠前。", example = "1")
    private Integer sort;

    /**
     * 状态：0-禁用 1-启用
     */
    @Schema(title = "状态", description = "状态：0 表示禁用，1 表示启用。", example = "1")
    private Integer status;
}
