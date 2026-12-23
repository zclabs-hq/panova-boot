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

package cn.zclabs.panova.modules.system.application.dto.dept;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.tree.FlatTreeBuilder;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 部门创建请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@Schema(title = "部门创建请求", description = "用于提交部门的创建信息。")
public class SysDeptCreateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = -6188058126838883167L;

    /**
     * 所属组织 ID
     */
    @NotNull(message = "{system.dept.validation.org.required}")
    @Schema(title = "所属组织 ID", description = "用于标识所属组织的唯一编号。", example = "1")
    private Long orgId;

    /**
     * 父节点 ID，同组织内的顶级部门为 {@link FlatTreeBuilder#ROOT_PARENT_ID}
     */
    @Schema(title = "父节点 ID", description = "父节点 ID；传 0 表示顶级节点。", example = "0")
    private Long parentId = FlatTreeBuilder.ROOT_PARENT_ID;

    /**
     * 祖先节点 ID 串，逗号分隔
     */
    @Schema(title = "祖先节点 ID 串", description = "从根节点到父节点的标识路径，使用逗号分隔。", example = "0")
    private String ancestors = Chars.ZERO;

    /**
     * 层级深度，根节点=1
     */
    @Schema(title = "层级深度", description = "节点所在的树形层级，根节点从 1 开始。", example = "1")
    private Integer level = 1;

    /**
     * 部门名称
     */
    @NotBlank(message = "{system.dept.validation.name.required}")
    @Schema(title = "部门名称", description = "用于展示和识别部门的名称。", example = "研发中心")
    private String name;

    /**
     * 部门唯一标识，同组织内唯一
     */
    @NotBlank(message = "{system.dept.validation.code.required}")
    @Schema(title = "部门唯一标识", description = "部门在所属组织内使用的唯一业务标识。", example = "RD")
    private String code;

    /**
     * 排序值
     */
    @Schema(title = "排序值", description = "控制同级数据的展示顺序，数值越小越靠前。", example = "0")
    private Integer sort = 0;

    /**
     * 状态：0-禁用 1-启用
     */
    @Schema(title = "状态", description = "状态：0 表示禁用，1 表示启用。", example = "1")
    private Integer status = CommonStatus.ENABLED.getCode();
}
