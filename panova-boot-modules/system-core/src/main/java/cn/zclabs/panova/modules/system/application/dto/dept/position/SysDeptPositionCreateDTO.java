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

package cn.zclabs.panova.modules.system.application.dto.dept.position;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 部门岗位绑定请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@Schema(title = "部门岗位绑定请求", description = "用于提交部门岗位绑定关系。")
public class SysDeptPositionCreateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = -7212602004581458158L;

    /**
     * 部门ID
     */
    @NotNull(message = "{system.dept-position.validation.dept.required}")
    @Schema(title = "部门 ID", description = "用于标识部门的唯一编号。", example = "1")
    private Long deptId;

    /**
     * 岗位ID列表
     */
    @NotNull(message = "{system.dept-position.validation.position.required}")
    @Schema(title = "岗位 ID 列表", description = "需要处理的岗位唯一标识列表。", example = "[1, 2, 3]")
    private List<Long> positionIds;

    /**
     * 部门版本号
     */
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "部门版本号", description = "读取部门岗位关系时返回的部门版本号。", example = "0")
    private Integer version;
}
