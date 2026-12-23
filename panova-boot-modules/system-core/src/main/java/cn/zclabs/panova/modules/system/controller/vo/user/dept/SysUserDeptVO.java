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

package cn.zclabs.panova.modules.system.controller.vo.user.dept;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 用户部门关联响应对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(title = "用户部门关联", description = "用户与部门之间的一条关联记录。")
public class SysUserDeptVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 7410293856047382619L;

    /**
     * 关联ID
     */
    @Schema(title = "关联 ID", description = "当前关联记录的唯一标识。", example = "1925334124419710977")
    private Long id;

    /**
     * 用户ID
     */
    @Schema(title = "用户 ID", description = "用于标识用户的唯一编号。", example = "1925334124419710978")
    private Long userId;

    /**
     * 部门ID
     */
    @Schema(title = "部门 ID", description = "用于标识部门的唯一编号。", example = "1925334124419710979")
    private Long deptId;

    /**
     * 是否主部门：0-否 1-是
     */
    @Schema(title = "是否主部门", description = "是否主部门：0 表示否，1 表示是。", example = "1")
    private Integer primaryFlag;

    /**
     * 是否部门负责人：0-否 1-是
     */
    @Schema(title = "是否部门负责人", description = "是否部门负责人：0 表示否，1 表示是。", example = "0")
    private Integer principalFlag;

    /**
     * 直属上级用户ID列表
     */
    @Schema(title = "直属上级用户 ID 列表", description = "该用户在本部门的直属上级；未设置时为空。")
    private List<Long> leaderUserIds;

    /**
     * 部门名称
     */
    @Schema(title = "部门名称", description = "用于展示和识别部门的名称。", example = "研发部")
    private String deptName;
}
