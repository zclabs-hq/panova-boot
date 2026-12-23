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

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 平台用户角色全量更新请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
@Setter
@Schema(title = "平台用户角色全量更新请求", description = "用于提交平台用户角色全量的更新信息。")
public class SysPlatformUserRoleUpdateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = -8439405659054745701L;

    /**
     * 保存后应保留的平台角色 ID 列表
     */
    @NotEmpty(message = "{system.user-role.validation.platform-roles.required}")
    @Schema(title = "保存后应保留的平台角色 ID 列表", description = "需要处理的保存后应保留的平台角色唯一标识列表。", example = "[1925334124419710977]")
    private List<Long> roleIds;

    /**
     * 用户主记录版本号
     */
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "用户版本号", description = "读取用户角色快照时返回的用户主记录版本号。", example = "0")
    private Integer version;
}
