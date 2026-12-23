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
import cn.zclabs.panova.modules.system.application.dto.SysEnableStatusUpdateDTO;
import cn.zclabs.panova.modules.system.application.dto.menu.SysMenuCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.menu.SysMenuUpdateDTO;
import cn.zclabs.panova.modules.system.application.service.SysMenuService;
import cn.zclabs.panova.modules.system.controller.vo.menu.SysMenuTreeVO;
import cn.zclabs.panova.modules.system.controller.vo.menu.SysMenuVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 菜单管理控制器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@RestController
@Validated
@RequiredArgsConstructor
@Tag(name = "菜单管理")
@RequestMapping("/sys/menu")
public class SysMenuController {

    private final SysMenuService sysMenuService;

    /**
     * 查询菜单详情
     *
     * @param id 菜单 ID
     * @return {@link R} 菜单详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @GetMapping("/{id}")
    @SaCheckPermission("sys:menu:detail")
    @Operation(summary = "查询菜单详情", description = "按菜单 ID 查询菜单详情")
    public R<SysMenuVO> getById(@PathVariable Long id) {
        return R.ok(sysMenuService.getById(id));
    }

    /**
     * 创建菜单
     *
     * @param createDTO 菜单创建参数
     * @return {@link R} 新菜单 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @PostMapping
    @SaCheckPermission("sys:menu:create")
    @Operation(summary = "创建菜单", description = "创建一个新的菜单")
    public R<Long> create(@Valid @RequestBody SysMenuCreateDTO createDTO) {
        return R.ok(sysMenuService.create(createDTO));
    }

    /**
     * 更新菜单
     *
     * @param updateDTO 菜单更新参数
     * @return {@link R} 空响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @PutMapping
    @SaCheckPermission("sys:menu:update")
    @Operation(summary = "更新菜单", description = "按菜单 ID 更新菜单信息")
    public R<Void> update(@Valid @RequestBody SysMenuUpdateDTO updateDTO) {
        sysMenuService.update(updateDTO);
        return R.ok();
    }

    /**
     * 批量删除菜单
     *
     * @param ids 菜单 ID 列表
     * @return {@link R} 空响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @DeleteMapping
    @SaCheckPermission("sys:menu:delete")
    @Operation(summary = "批量删除菜单", description = "按菜单 ID 列表批量删除菜单")
    public R<Void> remove(@RequestBody List<Long> ids) {
        sysMenuService.remove(ids);
        return R.ok();
    }

    /**
     * 查询当前工作区菜单树；菜单管理与角色授权共用同一入口，后端按平台或租户上下文返回对应数据
     *
     * @return {@link R} 当前工作区菜单树
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @GetMapping("/tree")
    @SaCheckPermission("sys:menu:page")
    @Operation(summary = "查询当前工作区菜单树", description = "平台返回全量菜单；租户返回已开通菜单、覆写后的生效值及租户菜单关系子对象")
    public R<List<SysMenuTreeVO>> getTree() {
        return R.ok(sysMenuService.getTree());
    }

    /**
     * 切换菜单启用 / 禁用状态
     *
     * @param id        菜单 ID
     * @param updateDTO 状态更新请求对象
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @PatchMapping("/{id}/status")
    @SaCheckPermission("sys:menu:status")
    @Operation(summary = "更新菜单状态", description = "启用或禁用指定菜单；状态变更后同步刷新受影响用户的菜单权限")
    public R<Void> updateStatus(@PathVariable Long id, @Valid @RequestBody SysEnableStatusUpdateDTO updateDTO) {
        sysMenuService.updateStatus(id, updateDTO.getStatus());
        return R.ok();
    }
}
