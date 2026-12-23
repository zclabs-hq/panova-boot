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

package cn.zclabs.panova.modules.system.controller.vo.user.role;

import cn.zclabs.panova.modules.system.controller.vo.role.SysRoleVO;
import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 用户有效角色列表及对应的用户版本号
 *
 * @param roles   用户当前有效角色列表
 * @param version 用户版本号
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-20
 */
@Schema(title = "用户角色列表与版本", description = "用户有效角色列表及对应的用户版本号")
public record SysUserRoleListVO(
    @Schema(title = "用户有效角色列表", description = "用户当前已绑定的有效角色")
    List<SysRoleVO> roles,
    @Schema(title = "用户版本号", description = "用户当前乐观锁版本号", example = "0")
    Integer version
) implements Serializable {

    @Serial
    private static final long serialVersionUID = -5192837465019283741L;
}
