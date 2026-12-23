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

package cn.zclabs.panova.modules.system.application.dto.role;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 角色更新请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
@Setter
@Schema(title = "角色更新请求", description = "用于提交角色的更新信息。")
public class SysRoleUpdateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = -4893878799091662658L;

    /**
     * 角色ID
     */
    @NotNull(message = "{system.role.validation.id.required}")
    @Schema(title = "角色 ID", description = "用于标识角色的唯一编号。", example = "1")
    private Long id;

    /**
     * 版本号
     */
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "版本号", description = "更新数据时携带的乐观锁版本号，用于识别并发修改。", example = "1")
    private Integer version;

    /**
     * 角色名称
     */
    @NotBlank(message = "{system.role.validation.name.required}")
    @Schema(title = "角色名称", description = "用于展示和识别角色的名称。", example = "平台管理员")
    private String name;

    /**
     * 角色编码
     */
    @NotBlank(message = "{system.role.validation.code.required}")
    @Schema(title = "角色编码", description = "用于识别角色的业务编码。", example = "PLATFORM_ADMIN")
    private String code;

    /**
     * 描述
     */
    @Schema(title = "描述", description = "对当前对象用途或含义的补充说明。", example = "拥有全部权限")
    private String description;

    /**
     * 排序值
     */
    @Schema(title = "排序值", description = "控制同级数据的展示顺序，数值越小越靠前。", example = "0")
    private Integer sort;

    /**
     * 状态：0-禁用 1-启用
     */
    @Schema(title = "状态", description = "状态：0 表示禁用，1 表示启用。", example = "1")
    private Integer status;
}
