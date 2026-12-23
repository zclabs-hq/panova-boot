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
import cn.zclabs.panova.modules.system.application.dto.role.SysRoleDataRuleAssignDTO;
import cn.zclabs.panova.modules.system.application.service.SysRoleDataRuleService;
import cn.zclabs.panova.modules.system.controller.vo.role.SysDataResourceVO;
import cn.zclabs.panova.modules.system.controller.vo.role.SysRoleDataRuleListVO;
import cn.zclabs.panova.modules.system.controller.vo.table.filter.SysTableFilterInitFieldVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 角色数据规则
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@RestController
@Validated
@RequiredArgsConstructor
@Tag(name = "角色数据规则")
@RequestMapping("/sys/role/data-rule")
public class SysRoleDataRuleController {

    private final SysRoleDataRuleService sysRoleDataRuleService;

    /**
     * 返回可配置数据权限的资源；物理表名仅平台管理员可见
     *
     * @return {@link R} 资源列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @GetMapping("/resources")
    @SaCheckPermission("sys:role:data-rule:list")
    @Operation(summary = "数据资源列表", description = "返回可配置数据权限的资源，物理表名仅平台管理员可见")
    public R<List<SysDataResourceVO>> listResources() {
        return R.ok(sysRoleDataRuleService.listResources());
    }

    /**
     * 读取指定角色已保存的数据规则
     *
     * @param roleId 角色 ID
     * @return {@link R} 角色数据规则列表与角色版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @GetMapping("/{roleId}")
    @SaCheckPermission("sys:role:data-rule:list")
    @Operation(summary = "角色数据规则", description = "返回角色主记录版本及已保存的数据规则")
    public R<SysRoleDataRuleListVO> listByRoleId(@PathVariable Long roleId) {
        return R.ok(sysRoleDataRuleService.listByRoleId(roleId));
    }

    /**
     * 读取指定资源允许写入授权条件的筛选字段
     *
     * @param resourceCode 资源编码
     * @return {@link R} 可用于授权条件的筛选字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @GetMapping("/fields")
    @SaCheckPermission("sys:role:data-rule:list")
    @Operation(summary = "授权筛选字段", description = "返回指定资源允许写入授权条件的筛选字段")
    public R<List<SysTableFilterInitFieldVO>> listAuthorizationFields(@RequestParam @NotBlank String resourceCode) {
        return R.ok(sysRoleDataRuleService.listAuthorizationFields(resourceCode));
    }

    /**
     * 用提交列表替换指定角色的全部数据规则，空列表会清空该角色规则
     *
     * @param dto 角色 ID、规则列表与角色版本号
     * @return {@link R} 更新后的角色版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @PutMapping
    @SaCheckPermission("sys:role:data-rule:assign")
    @Operation(summary = "保存角色数据规则", description = "用提交列表替换该角色的全部数据规则，空列表表示清空")
    public R<Integer> assign(@Valid @RequestBody SysRoleDataRuleAssignDTO dto) {
        return R.ok(sysRoleDataRuleService.assign(dto));
    }
}
