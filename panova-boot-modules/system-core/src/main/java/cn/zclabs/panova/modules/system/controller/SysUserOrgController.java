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
import cn.zclabs.panova.modules.system.application.service.SysUserOrgService;
import cn.zclabs.panova.modules.system.controller.vo.user.org.SysUserOrgVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 用户组织关联管理控制器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "用户组织关联管理")
@RequestMapping("/sys/user/org")
public class SysUserOrgController {

    private final SysUserOrgService sysUserOrgService;

    /**
     * 查询用户的所有组织关联
     *
     * @param userId 用户ID
     * @return {@link R} 组织关联列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @GetMapping("/{userId}")
    @SaCheckPermission(value = {SysUserOrgService.LIST_PERMISSION, "sys:user:me:org:primary"}, mode = SaMode.OR)
    @Operation(summary = "查询用户组织关系", description = "返回指定用户所属组织，并标识当前主组织")
    public R<List<SysUserOrgVO>> listByUserId(@PathVariable Long userId) {
        return R.ok(sysUserOrgService.listVisibleByUserId(userId));
    }

}
