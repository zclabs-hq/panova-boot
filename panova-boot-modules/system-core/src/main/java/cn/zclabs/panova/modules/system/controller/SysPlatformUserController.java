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
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.infrastructure.tablefilter.FilterableTable;
import cn.zclabs.panova.modules.system.application.dto.user.platform.SysPlatformUserCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.user.platform.SysPlatformUserQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.user.platform.SysPlatformUserRoleUpdateDTO;
import cn.zclabs.panova.modules.system.application.service.SysPlatformUserService;
import cn.zclabs.panova.modules.system.controller.vo.user.SysPlatformUserTenantVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserVO;
import cn.zclabs.panova.modules.system.domain.constants.SystemTableKeys;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 平台用户管理控制器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Validated
@RestController
@RequiredArgsConstructor
@Tag(name = "平台用户管理")
@RequestMapping("/sys/platform-user")
public class SysPlatformUserController {

    private final SysPlatformUserService sysPlatformUserService;

    /**
     * 分页查询平台用户
     *
     * @param queryDTO 查询条件
     * @return {@link R} 平台用户分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @PostMapping("/page")
    @SaCheckPermission(value = {"sys:user:page", "sys:tenant:create", "sys:tenant-user:add"}, mode = SaMode.OR)
    @FilterableTable(tableKey = SystemTableKeys.PLATFORM_USER, workspace = WorkspaceType.PLATFORM)
    @Operation(summary = "分页查询平台用户", description = "按是否持有平台角色分页返回账号，默认仅返回已分配平台角色的用户")
    public R<RPage<SysUserVO>> page(@Valid @RequestBody SysPlatformUserQueryDTO queryDTO) {
        return R.ok(sysPlatformUserService.page(queryDTO));
    }

    /**
     * 查看用户所属租户
     *
     * @param userId 用户 ID
     * @return {@link R} 该账号已加入的租户列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @GetMapping("/{userId}/tenants")
    @SaCheckPermission("sys:user:page")
    @Operation(summary = "查看用户所属租户", description = "返回该账号已加入的租户及其状态，仅平台工作区可用")
    public R<List<SysPlatformUserTenantVO>> listUserTenants(@PathVariable Long userId) {
        return R.ok(sysPlatformUserService.listUserTenants(userId));
    }

    /**
     * 创建平台用户
     *
     * @param createDTO 用户资料、凭据与初始平台角色
     * @return {@link R} 新用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @PostMapping
    @SaCheckPermission("sys:user:create")
    @Operation(summary = "创建平台用户", description = "创建可登录平台后台的用户，并完成初始平台角色分配")
    public R<Long> create(@Valid @RequestBody SysPlatformUserCreateDTO createDTO) {
        return R.ok(sysPlatformUserService.create(createDTO));
    }

    /**
     * 全量保存平台用户角色
     *
     * @param userId    用户 ID
     * @param updateDTO 保存后应保留的平台角色与预期用户版本
     * @return {@link R} 保存后的平台用户版本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @PutMapping("/{userId}/roles")
    @SaCheckPermission("sys:role:user:assign")
    @Operation(summary = "配置平台用户角色", description = "校验用户版本后按提交结果更新用户的平台角色，不影响该用户在各租户内的角色")
    public R<Integer> updateRoles(@PathVariable Long userId, @Valid @RequestBody SysPlatformUserRoleUpdateDTO updateDTO) {
        return R.ok(sysPlatformUserService.updateRoles(userId, updateDTO));
    }
}
