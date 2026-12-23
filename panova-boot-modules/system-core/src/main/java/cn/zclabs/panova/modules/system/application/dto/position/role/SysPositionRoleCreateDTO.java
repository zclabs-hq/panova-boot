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

package cn.zclabs.panova.modules.system.application.dto.position.role;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 岗位角色关联创建请求对象：批量绑定，一个岗位对应多个角色ID
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
@Setter
@Schema(title = "岗位角色绑定请求", description = "用于提交岗位角色绑定关系。")
public class SysPositionRoleCreateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 6089555185759940882L;

    /**
     * 岗位ID
     */
    @NotNull(message = "{system.position-role.validation.position.required}")
    @Schema(title = "岗位 ID", description = "用于标识岗位的唯一编号。", example = "1")
    private Long positionId;

    /**
     * 角色ID列表
     */
    @NotNull(message = "{system.position-role.validation.role.required}")
    @Schema(title = "角色 ID 列表", description = "需要处理的角色唯一标识列表。", example = "[1, 2, 3]")
    private List<Long> roleIds;

    /**
     * 岗位版本号
     */
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "岗位版本号", description = "读取岗位角色关系时返回的岗位版本号。", example = "0")
    private Integer version;
}
