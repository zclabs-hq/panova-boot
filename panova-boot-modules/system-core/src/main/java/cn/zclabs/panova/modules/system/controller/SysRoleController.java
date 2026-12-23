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
import cn.zclabs.panova.infrastructure.scaffold.AbstractController;
import cn.zclabs.panova.modules.system.application.dto.SysEnableStatusUpdateDTO;
import cn.zclabs.panova.modules.system.application.dto.role.SysRoleCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.role.SysRoleQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.role.SysRoleUpdateDTO;
import cn.zclabs.panova.modules.system.application.service.SysRoleService;
import cn.zclabs.panova.modules.system.controller.vo.role.SysRoleVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/**
 * 角色管理控制器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@RestController
@Validated
@RequiredArgsConstructor
@Tag(name = "角色管理")
@RequestMapping("/sys/role")
public class SysRoleController
    extends AbstractController<SysRoleVO, SysRoleQueryDTO, SysRoleCreateDTO, SysRoleUpdateDTO, SysRoleService> {

    private final SysRoleService sysRoleService;

    @Override
    protected SysRoleService service() {
        return sysRoleService;
    }

    /**
     * 切换角色启用 / 禁用状态
     *
     * @param id        角色 ID
     * @param updateDTO 状态更新请求对象
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @PatchMapping("/{id}/status")
    @SaCheckPermission("sys:role:status")
    @Operation(summary = "更新角色状态", description = "启用或禁用指定角色；禁用后使用该角色的用户需重新登录")
    public R<Void> updateStatus(@PathVariable Long id, @Valid @RequestBody SysEnableStatusUpdateDTO updateDTO) {
        sysRoleService.updateStatus(id, updateDTO.getStatus());
        return R.ok();
    }
}
