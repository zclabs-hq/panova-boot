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
import cn.zclabs.panova.modules.system.application.dto.position.role.SysPositionRoleCreateDTO;
import cn.zclabs.panova.modules.system.application.service.SysPositionRoleService;
import cn.zclabs.panova.modules.system.controller.vo.position.role.SysPositionRoleListVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/**
 * 岗位角色关联管理控制器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@Validated
@RestController
@RequiredArgsConstructor
@Tag(name = "岗位角色关联管理")
@RequestMapping("/sys/position/role")
public class SysPositionRoleController {

    private final SysPositionRoleService sysPositionRoleService;

    /**
     * 查询岗位的所有角色关联
     *
     * @param positionId 岗位ID
     * @return {@link R} 岗位版本与角色关联列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @GetMapping("/{positionId}")
    @SaCheckPermission("sys:position:role:list")
    @Operation(summary = "查询岗位角色关系", description = "返回指定岗位的版本和已分配的全部角色关系，不包含角色详细资料")
    public R<SysPositionRoleListVO> listByPositionId(@PathVariable Long positionId) {
        return R.ok(sysPositionRoleService.listByPositionId(positionId));
    }

    /**
     * 分配岗位角色关联（按差异增删）
     *
     * @param createDTO 包含 positionId、version 和 roleIds 的请求对象
     * @return {@link R} 保存后的岗位版本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @PutMapping
    @SaCheckPermission("sys:position:role:assign")
    @Operation(summary = "分配岗位角色", description = "校验岗位版本后按提交的角色列表更新指定岗位的角色分配，保留已选角色并移除未选角色")
    public R<Integer> assign(@Valid @RequestBody SysPositionRoleCreateDTO createDTO) {
        return R.ok(sysPositionRoleService.assign(createDTO));
    }

}
