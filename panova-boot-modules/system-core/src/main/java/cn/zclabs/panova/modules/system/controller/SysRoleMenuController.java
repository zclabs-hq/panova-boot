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
import cn.zclabs.panova.modules.system.application.dto.role.menu.SysRoleMenuCreateDTO;
import cn.zclabs.panova.modules.system.application.service.SysMenuService;
import cn.zclabs.panova.modules.system.application.service.SysRoleMenuService;
import cn.zclabs.panova.modules.system.controller.vo.menu.SysMenuTreeVO;
import cn.zclabs.panova.modules.system.controller.vo.role.menu.SysRoleMenuSelectionVO;
import cn.zclabs.panova.modules.system.controller.vo.role.menu.SysRoleMenuVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 角色菜单权限管理控制器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "角色菜单权限管理")
@RequestMapping("/sys/role/menu")
public class SysRoleMenuController {

    private final SysRoleMenuService sysRoleMenuService;

    private final SysMenuService sysMenuService;

    /**
     * 查询角色的所有菜单权限
     *
     * @param roleId 角色ID
     * @return {@link R} 菜单关联列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @GetMapping("/{roleId}")
    @SaCheckPermission("sys:role:menu:list")
    @Operation(summary = "查询角色菜单权限", description = "返回指定角色已授权的全部菜单关系")
    public R<List<SysRoleMenuVO>> listByRoleId(@PathVariable Long roleId) {
        return R.ok(sysRoleMenuService.listByRoleId(roleId));
    }

    /**
     * 查询角色授权的所有菜单 ID
     *
     * @param roleId 角色ID
     * @return {@link R} 角色已授权菜单 ID 列表与角色版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @GetMapping("/{roleId}/menu-ids")
    @SaCheckPermission("sys:role:menu:list")
    @Operation(summary = "查询角色已选菜单", description = "返回角色主记录版本与已授权菜单标识，供菜单权限树回显选中状态")
    public R<SysRoleMenuSelectionVO> listMenuIdsByRoleId(@PathVariable Long roleId) {
        return R.ok(sysRoleMenuService.getMenuSelectionByRoleId(roleId));
    }

    /**
     * 查询当前操作者在角色授权中可选的菜单树
     *
     * @return {@link R} 可授出的菜单树
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @GetMapping("/assignable-tree")
    @SaCheckPermission("sys:role:menu:assign")
    @Operation(summary = "查询可授出的菜单树", description = "工作区内置管理员返回完整菜单树，其他操作者只返回自己已获授的菜单及其上级目录")
    public R<List<SysMenuTreeVO>> getAssignableTree() {
        return R.ok(sysMenuService.getRoleAssignableTree());
    }

    /**
     * 分配角色菜单权限（按差异增删）
     *
     * @param createDTO 包含 roleId、menuIds 与角色版本号 的请求对象
     * @return {@link R} 更新后的角色版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @PutMapping
    @SaCheckPermission("sys:role:menu:assign")
    @Operation(summary = "分配角色菜单权限",
        description = "只更新操作者可授权范围内的菜单。空列表清除范围内授权，范围外的已有授权不变。")
    public R<Integer> assign(@Valid @RequestBody SysRoleMenuCreateDTO createDTO) {
        return R.ok(sysRoleMenuService.assign(createDTO));
    }

}
