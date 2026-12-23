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

package cn.zclabs.panova.modules.system.controller.vo.role;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 角色在单个受控字段上的权限规则展示对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Getter
@Setter
@Schema(description = "角色字段权限规则")
public class SysRoleFieldRuleVO implements Serializable {

    @Serial
    private static final long serialVersionUID = -2787033266821260793L;

    /**
     * 角色 ID
     */
    @Schema(description = "角色 ID")
    private Long roleId;

    /**
     * 资源编码
     */
    @Schema(description = "资源编码")
    private String resourceCode;

    /**
     * 受控字段键
     */
    @Schema(description = "受控字段键")
    private String fieldKey;

    /**
     * 字段权限级别（EDITABLE / READ_ONLY / HIDDEN）
     */
    @Schema(description = "字段权限级别（EDITABLE / READ_ONLY / HIDDEN）")
    private String permissionLevel;
}
