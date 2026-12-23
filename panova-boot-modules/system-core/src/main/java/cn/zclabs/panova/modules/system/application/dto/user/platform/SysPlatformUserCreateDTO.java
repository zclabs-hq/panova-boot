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

package cn.zclabs.panova.modules.system.application.dto.user.platform;

import cn.zclabs.panova.modules.system.application.dto.user.SysUserCreateDTO;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.util.List;

/**
 * 平台用户创建请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@Schema(title = "平台用户创建请求", description = "用于提交平台用户的创建信息。")
public class SysPlatformUserCreateDTO extends SysUserCreateDTO {

    @Serial
    private static final long serialVersionUID = 8110735138377053563L;

    /**
     * 初始平台角色 ID 列表
     */
    @NotEmpty(message = "{system.user-role.validation.platform-roles.required}")
    @Schema(title = "初始平台角色 ID 列表", description = "需要处理的初始平台角色唯一标识列表。", example = "[1925334124419710977]")
    private List<Long> roleIds;
}
