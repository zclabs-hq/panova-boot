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

package cn.zclabs.panova.modules.system.application.dto.user.role;

import cn.zclabs.panova.common.core.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 用户角色关联分页查询请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
@Setter
@Schema(title = "用户角色关联分页查询请求", description = "用于按条件分页查询用户角色关联列表。")
public class SysUserRoleQueryDTO extends PageQuery {

    @Serial
    private static final long serialVersionUID = 6469957598260913613L;

    /**
     * 按姓名或账号筛选，支持模糊匹配
     */
    @Schema(title = "关键词", description = "按姓名或账号筛选，支持模糊匹配。")
    private String keyword;

}
