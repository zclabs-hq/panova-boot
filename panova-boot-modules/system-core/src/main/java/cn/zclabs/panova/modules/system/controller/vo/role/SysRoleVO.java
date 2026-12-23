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

import cn.zclabs.panova.common.core.BaseVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;

/**
 * 角色响应对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */

@Getter
@Setter
@SuperBuilder
@Schema(title = "系统角色", description = "系统角色的名称、编码、状态和内置标记。")
public class SysRoleVO extends BaseVO {

    @Serial
    private static final long serialVersionUID = 3718492056183746920L;

    /**
     * 角色名称
     */
    @Schema(title = "角色名称", description = "用于展示和识别角色的名称。", example = "系统管理员")
    private String name;

    /**
     * 角色编码
     */
    @Schema(title = "角色编码", description = "用于识别角色的业务编码。", example = "SYSTEM_ADMIN")
    private String code;

    /**
     * 描述
     */
    @Schema(title = "描述", description = "对当前对象用途或含义的补充说明。", example = "系统最高管理角色")
    private String description;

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

    /**
     * 是否系统内置：0-否 1-是
     */
    @Schema(title = "是否系统内置", description = "是否系统内置：0 表示否，1 表示是（内置角色禁止删除与修改编码）。", example = "0")
    private Integer builtin;
}
