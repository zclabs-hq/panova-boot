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
 * 角色在一个数据资源上的读或写规则
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
@Setter
@Schema(description = "角色数据规则")
public class SysRoleDataRuleVO implements Serializable {

    @Serial
    private static final long serialVersionUID = -4016366290103625891L;

    /**
     * 角色 ID
     */
    @Schema(description = "角色 ID")
    private Long roleId;

    /**
     * 数据资源编码
     */
    @Schema(description = "数据资源编码")
    private String resourceCode;

    /**
     * READ 或 WRITE
     */
    @Schema(description = "READ 或 WRITE")
    private String action;

    /**
     * 范围类型
     */
    @Schema(description = "范围类型")
    private String scopeType;

    /**
     * 自定义范围 ID
     */
    @Schema(description = "自定义范围 ID")
    private String scopeIds;

    /**
     * 授权筛选 JSON
     */
    @Schema(description = "授权筛选 JSON")
    private String scopeFilter;
}
