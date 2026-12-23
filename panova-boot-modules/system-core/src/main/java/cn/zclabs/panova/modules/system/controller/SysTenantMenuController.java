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
import cn.dev33.satoken.annotation.SaMode;
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.modules.system.application.dto.tenant.menu.SysTenantMenuActivateDTO;
import cn.zclabs.panova.modules.system.application.dto.tenant.menu.SysTenantMenuOverrideDTO;
import cn.zclabs.panova.modules.system.application.dto.tenant.menu.SysTenantMenuQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.tenant.menu.SysTenantPlanMenuResetDTO;
import cn.zclabs.panova.modules.system.application.service.SysTenantMenuService;
import cn.zclabs.panova.modules.system.controller.vo.menu.SysMenuTreeVO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.menu.SysTenantMenuPageVO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.menu.SysTenantPlanMenuPreviewVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 租户菜单开通与覆写控制器：{@code /activate} 供平台身份为租户开通菜单，
 * {@code /override} 供租户身份修改已开通菜单的显示信息，登录身份由 Service 校验
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@RestController
@Validated
@RequiredArgsConstructor
@Tag(name = "租户菜单开通与覆写")
@RequestMapping("/sys/tenant-menu")
public class SysTenantMenuController {

    private final SysTenantMenuService sysTenantMenuService;

    /**
     * 分页查询租户菜单开通关系
     *
     * @param queryDTO 查询条件
     * @return {@link R} 分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @PostMapping("/page")
    @SaCheckPermission("sys:tenant-menu:page")
    @Operation(summary = "分页查询租户菜单", description = "按租户、菜单或可见状态筛选租户已开通的菜单及个性化显示设置，指定租户时空结果也返回租户版本")
    public R<SysTenantMenuPageVO> page(@Valid @RequestBody SysTenantMenuQueryDTO queryDTO) {
        return R.ok(sysTenantMenuService.page(queryDTO));
    }

    /**
     * 平台后台查询可开通给租户的菜单树
     *
     * @return {@link R} 租户域可分配菜单树
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @GetMapping("/assignable-tree")
    @SaCheckPermission(value = {"sys:tenant-menu:page", "sys:tenant-plan:create", "sys:tenant-plan:update"}, mode = SaMode.OR)
    @Operation(summary = "查询租户可开通菜单树", description = "仅平台可用，返回允许开通给租户的目录、菜单和按钮，供租户开通及套餐模板编辑使用")
    public R<List<SysMenuTreeVO>> assignableTree() {
        return R.ok(sysTenantMenuService.listAssignableTree());
    }

    /**
     * 平台后台：用传入的菜单列表覆盖租户当前已开通的菜单
     *
     * @param activateDTO 同步请求
     * @return {@link R} 更新后的租户版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @PostMapping("/activate")
    @SaCheckPermission("sys:tenant-menu:activate")
    @Operation(summary = "配置租户可用菜单", description = "校验租户版本后按提交的菜单列表更新租户开通范围；收回菜单时同步移除租户角色的相关授权、推进变更角色版本并刷新会话权限")
    public R<Integer> activate(@Valid @RequestBody SysTenantMenuActivateDTO activateDTO) {
        return R.ok(sysTenantMenuService.syncActivation(activateDTO));
    }

    /**
     * 租户后台：覆写已开通菜单的显示属性
     *
     * @param overrideDTO 覆写请求
     * @return {@link R} 保存后的关系版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @PutMapping("/override")
    @SaCheckPermission("sys:tenant-menu:override")
    @Operation(summary = "配置租户菜单显示", description = "校验关系 ID 和版本后调整已开通菜单的名称、图标、排序和可见状态；清空自定义值后恢复平台菜单设置")
    public R<Integer> override(@Valid @RequestBody SysTenantMenuOverrideDTO overrideDTO) {
        return R.ok(sysTenantMenuService.overrideDisplay(overrideDTO));
    }

    /**
     * 预览按套餐重置菜单的差异
     *
     * @param tenantId 租户 ID
     * @return {@link R} 重置预览
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    @GetMapping("/{tenantId}/reset-by-plan")
    @SaCheckPermission("sys:tenant-menu:activate")
    @Operation(summary = "预览套餐菜单重置",
        description = "仅平台可用，返回按当前套餐重置后的菜单、待新增和待移除项，以及确认重置所需的租户与套餐版本")
    public R<SysTenantPlanMenuPreviewVO> previewResetByPlan(@Parameter(description = "租户 ID") @PathVariable Long tenantId) {
        return R.ok(sysTenantMenuService.getPlanResetPreview(tenantId));
    }

    /**
     * 确认预览后按套餐重置菜单
     *
     * @param tenantId 租户 ID
     * @param dto      预览版本
     * @return {@link R} 更新后的租户版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    @PostMapping("/{tenantId}/reset-by-plan")
    @SaCheckPermission("sys:tenant-menu:activate")
    @Operation(summary = "按套餐重置菜单",
        description = "仅平台可用，按当前套餐重置租户开通菜单，同步角色授权和权限缓存；租户、套餐、版本号或目标菜单集合与预览不一致时拒绝重置")
    public R<Integer> resetByPlan(@Parameter(description = "租户 ID") @PathVariable Long tenantId,
                                  @Valid @RequestBody SysTenantPlanMenuResetDTO dto) {
        return R.ok(sysTenantMenuService.resetByPlan(tenantId, dto));
    }
}
