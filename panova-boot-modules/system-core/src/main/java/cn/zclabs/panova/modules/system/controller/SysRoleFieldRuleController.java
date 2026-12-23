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

package cn.zclabs.panova.modules.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.modules.system.application.dto.role.SysRoleFieldRuleAssignDTO;
import cn.zclabs.panova.modules.system.application.service.SysRoleFieldRuleService;
import cn.zclabs.panova.modules.system.controller.vo.role.SysFieldResourceVO;
import cn.zclabs.panova.modules.system.controller.vo.role.SysRoleFieldRuleListVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 角色字段级权限规则管理接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "角色字段规则")
@RequestMapping("/sys/role-field-rule")
public class SysRoleFieldRuleController {

    private final SysRoleFieldRuleService sysRoleFieldRuleService;

    /**
     * 返回当前工作区可管控的字段权限资源与字段列表（含当前租户已启用的受控自定义字段）
     *
     * @return {@link R} 字段权限资源列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @GetMapping("/resources")
    @SaCheckPermission("sys:role:field-rule:list")
    @Operation(summary = "字段权限资源列表", description = "返回已注册的固定受控字段及当前租户启用的受控自定义字段")
    public R<List<SysFieldResourceVO>> listResources() {
        return R.ok(sysRoleFieldRuleService.listResources());
    }

    /**
     * 查询指定角色已保存的字段权限规则
     *
     * @param roleId 角色 ID
     * @return {@link R} 角色字段权限规则列表与角色版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @GetMapping("/role/{roleId}")
    @SaCheckPermission("sys:role:field-rule:list")
    @Operation(summary = "角色字段权限规则", description = "返回角色主记录版本与已配置的字段权限规则")
    public R<SysRoleFieldRuleListVO> listByRoleId(@PathVariable Long roleId) {
        return R.ok(sysRoleFieldRuleService.listByRoleId(roleId));
    }

    /**
     * 校验角色版本与动态字段目录快照后替换当前可维护范围的角色字段权限规则
     *
     * @param roleId 角色 ID
     * @param dto    字段权限规则提交列表与版本快照
     * @return {@link R} 保存后的角色主记录版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @PutMapping("/role/{roleId}")
    @SaCheckPermission("sys:role:field-rule:save")
    @Operation(summary = "保存角色字段权限规则", description = "按角色版本与动态目录快照替换当前可维护范围的字段权限规则")
    public R<Integer> assign(@PathVariable Long roleId, @Valid @RequestBody SysRoleFieldRuleAssignDTO dto) {
        return R.ok(sysRoleFieldRuleService.assign(roleId, dto));
    }
}
