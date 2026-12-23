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
import cn.zclabs.panova.modules.system.application.dto.SysEnableStatusUpdateDTO;
import cn.zclabs.panova.modules.system.application.dto.tenant.SysTenantUserJoinDTO;
import cn.zclabs.panova.modules.system.application.dto.tenant.SysTenantUserProfileQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.user.SysUserPasswordResetDTO;
import cn.zclabs.panova.modules.system.application.service.SysTenantUserService;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantUserProfileVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 租户成员管理控制器，提供成员查询与管理接口（所有者成员关系在建租户时由 {@code SysTenantCreationService} 自动创建）
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@RestController
@Validated
@RequiredArgsConstructor
@Tag(name = "租户成员管理")
@RequestMapping("/sys/tenant-user")
public class SysTenantUserController {

    private final SysTenantUserService sysTenantUserService;

    /**
     * 分页查询租户用户列表（成员关系 + 用户资料）；平台身份按传入 {@code tenantId} 查询，租户身份仅限当前租户
     *
     * @param queryDTO 查询条件
     * @return {@link R} 分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @PostMapping("/user-page")
    @SaCheckPermission("sys:tenant-user:user-page")
    @Operation(summary = "分页查询租户成员", description = "分页返回租户成员及其账号、姓名和联系方式；租户管理员仅能查询当前租户")
    public R<RPage<SysTenantUserProfileVO>> userPage(@Valid @RequestBody SysTenantUserProfileQueryDTO queryDTO) {
        return R.ok(sysTenantUserService.pageUserProfiles(queryDTO));
    }

    /**
     * 加入租户成员（把已有用户加入租户）；平台身份按传入 {@code tenantId} 指定租户，租户身份仅限当前租户
     *
     * @param joinDTO 加入请求
     * @return {@link R} 成员关系主键ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @PostMapping
    @SaCheckPermission("sys:tenant-user:add")
    @Operation(summary = "添加租户成员", description = "将已有用户加入指定租户；租户管理员只能向当前租户添加成员，已加入的用户不能重复添加")
    public R<Long> add(@Valid @RequestBody SysTenantUserJoinDTO joinDTO) {
        return R.ok(sysTenantUserService.addMember(joinDTO));
    }

    /**
     * 重置租户成员密码并撤销现有登录态；凭据为全局单一源，重置将影响该用户在平台和所有租户中的登录
     *
     * @param id       成员关系ID
     * @param resetDTO 重置请求对象
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    @PutMapping("/{id}/password/reset")
    @SaCheckPermission("sys:tenant-user:password:reset")
    @Operation(summary = "重置租户成员密码", description = "为指定成员设置新密码并结束其已有登录会话；新密码同时用于该用户加入的其他租户")
    public R<Void> resetPassword(@PathVariable Long id, @Valid @RequestBody SysUserPasswordResetDTO resetDTO) {
        sysTenantUserService.resetMemberPassword(id, resetDTO.getNewPassword());
        return R.ok();
    }

    /**
     * 批量移除租户成员：仅删除成员关系不删用户资料；所有者不可移除，租户身份仅限当前租户
     *
     * @param ids 成员关系ID集合
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @DeleteMapping
    @SaCheckPermission("sys:tenant-user:remove")
    @Operation(summary = "移除租户成员", description = "批量解除用户与租户的成员关系，不删除用户资料；租户所有者不可移除")
    public R<Void> remove(@RequestBody List<Long> ids) {
        sysTenantUserService.removeMembers(ids);
        return R.ok();
    }

    /**
     * 切换租户成员启用 / 禁用状态：仅约束成员能否进入本租户，不影响平台及其他租户；所有者不可禁用，租户身份仅限当前租户
     *
     * @param id        成员关系ID
     * @param updateDTO 状态更新请求对象
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @PatchMapping("/{id}/status")
    @SaCheckPermission("sys:tenant-user:status")
    @Operation(summary = "更新租户成员状态", description = "启用或禁用成员在当前租户的访问资格，不影响该用户在平台或其他租户的状态；租户所有者不可禁用")
    public R<Void> updateStatus(@PathVariable Long id, @Valid @RequestBody SysEnableStatusUpdateDTO updateDTO) {
        sysTenantUserService.updateMemberStatus(id, updateDTO.getStatus());
        return R.ok();
    }
}
