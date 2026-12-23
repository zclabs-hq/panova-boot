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

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 角色字段权限规则列表及对应的角色版本号，内置管理员和空规则同样返回版本号
 *
 * @param rules   字段权限规则列表
 * @param version 角色版本号
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-20
 */
@Schema(title = "角色字段权限规则与版本", description = "角色字段权限规则列表及对应的角色版本号")
public record SysRoleFieldRuleListVO(
    @Schema(title = "角色字段权限规则列表", description = "角色当前已配置的字段权限规则")
    List<SysRoleFieldRuleVO> rules,
    @Schema(title = "角色版本号", description = "角色当前乐观锁版本号", example = "0")
    Integer version
) implements Serializable {

    @Serial
    private static final long serialVersionUID = -3847261950284716392L;
}
