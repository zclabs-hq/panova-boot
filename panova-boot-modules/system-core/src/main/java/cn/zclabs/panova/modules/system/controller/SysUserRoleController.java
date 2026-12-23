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
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.modules.system.application.dto.role.user.SysRoleUserBindDTO;
import cn.zclabs.panova.modules.system.application.dto.user.role.SysUserRoleQueryDTO;
import cn.zclabs.panova.modules.system.application.service.SysUserRoleService;
import cn.zclabs.panova.modules.system.controller.vo.role.SysRoleUserVO;
import cn.zclabs.panova.modules.system.controller.vo.user.role.SysUserRoleListVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 用户角色关联管理控制器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "用户角色关联管理")
@RequestMapping("/sys/user/role")
public class SysUserRoleController {

    private final SysUserRoleService sysUserRoleService;

    /**
     * 分页查询角色授权用户列表
     *
     * @param roleId   角色 ID
     * @param queryDTO 请求对象 分页查询参数
     * @return {@link R} 分页角色授权用户列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @PostMapping("/{roleId}/users")
    @SaCheckPermission("sys:role:user:page")
    @Operation(summary = "分页查询角色用户", description = "分页返回指定角色当前覆盖的用户，并区分直接分配与岗位继承来源")
    public R<RPage<SysRoleUserVO>> page(@PathVariable Long roleId, @RequestBody SysUserRoleQueryDTO queryDTO) {
        return R.ok(sysUserRoleService.page(roleId, queryDTO));
    }

    /**
     * 批量分配角色与用户（通过类型区分绑定/解绑，幂等）
     *
     * @param roleId  角色 ID（路径参数）与请求体角色 ID 必须一致
     * @param bindDTO 角色用户分配请求
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @PutMapping("/{roleId}/users")
    @SaCheckPermission("sys:role:user:assign")
    @Operation(summary = "批量调整角色用户", description = "按操作类型批量为用户分配或解除指定角色，重复提交保持结果一致")
    public R<Void> assignRoleUsers(@PathVariable Long roleId, @Valid @RequestBody SysRoleUserBindDTO bindDTO) {
        sysUserRoleService.assignRoleUsers(roleId, bindDTO);
        return R.ok();
    }

    /**
     * 查询指定用户的角色列表（含手动分配 + 岗位继承，已去重）与账号版本
     *
     * @param userId 用户 ID
     * @return {@link R} 账号版本及角色返回对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @GetMapping("/{userId}/roles")
    @SaCheckPermission("sys:user:role:list")
    @Operation(summary = "查询用户有效角色", description = "合并直接分配与岗位继承的角色，返回账号版本及指定用户当前生效且已去重的角色列表")
    public R<SysUserRoleListVO> listRolesByUserId(@PathVariable Long userId) {
        return R.ok(sysUserRoleService.listRolesByUserId(userId));
    }

}
