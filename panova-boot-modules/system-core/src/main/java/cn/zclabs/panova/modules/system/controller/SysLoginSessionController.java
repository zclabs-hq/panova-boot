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

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.application.dto.auth.SysLoginSessionQueryDTO;
import cn.zclabs.panova.modules.system.application.service.SysLoginSessionService;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysLoginSessionVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 登录会话管理控制器；{@code /page} 和 {@code /revoke} 面向管理端在线设备，范围按登录上下文限定；
 * {@code /me} 系列供用户自助管理跨租户的自有会话，并按会话归属校验权限
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-22
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "登录会话管理")
@RequestMapping("/sys/login-session")
public class SysLoginSessionController {

    private final SysLoginSessionService sysLoginSessionService;

    /**
     * 分页查询当前上下文可见的登录会话
     *
     * @param queryDTO 查询条件
     * @return {@link R} 分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @PostMapping("/page")
    @SaCheckPermission("sys:login-session:page")
    @Operation(summary = "分页查询登录会话", description = "平台管理员查询平台会话，租户管理员仅查询当前租户会话")
    public R<RPage<SysLoginSessionVO>> page(@RequestBody SysLoginSessionQueryDTO queryDTO) {
        return R.ok(sysLoginSessionService.page(queryDTO));
    }

    /**
     * 管理员按主键撤销指定登录会话
     *
     * @param id 会话主键
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @PostMapping("/{id}/revoke")
    @SaCheckPermission("sys:login-session:revoke")
    @Operation(summary = "下线指定登录会话", description = "结束当前管理范围内的指定活跃会话，使该会话立即失效")
    public R<Void> revoke(@Parameter(description = "会话主键") @PathVariable Long id) {
        if (!sysLoginSessionService.revokeByAdmin(id)) {
            throw BizException.i18n("system.login-session.not-found");
        }
        return R.ok();
    }

    /**
     * 查询当前登录用户全部活跃会话（"我的设备"页）
     *
     * @return {@link R} 当前用户的活跃会话列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @GetMapping("/me")
    @SaCheckLogin
    @Operation(summary = "查询我的登录设备", description = "按登录时间倒序返回当前账号在平台及各租户中的全部活跃会话")
    public R<List<SysLoginSessionVO>> listMine() {
        Long userId = StpUtil.getLoginIdAsLong();
        return R.ok(sysLoginSessionService.listMySessions(userId));
    }

    /**
     * 当前登录用户自助下线指定会话
     *
     * @param id 会话主键
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @PostMapping("/me/{id}/revoke")
    @SaCheckLogin
    @Operation(summary = "下线我的登录设备", description = "结束当前账号在指定设备上的活跃会话，不能操作其他用户的会话")
    public R<Void> revokeMine(@Parameter(description = "会话主键") @PathVariable Long id) {
        Long userId = StpUtil.getLoginIdAsLong();
        if (!sysLoginSessionService.revokeBySelf(id, userId)) {
            throw BizException.i18n("system.login-session.not-owned");
        }
        return R.ok();
    }

    /**
     * 撤销当前用户的其他活跃会话，保留本次请求使用的会话
     *
     * @return {@link R} 实际撤销的会话数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-12
     */
    @PostMapping("/me/revoke-others")
    @SaCheckLogin
    @Operation(summary = "下线其他全部登录设备", description = "结束当前账号除本机外在平台及各租户中的全部活跃会话，当前设备保持在线")
    public R<Integer> revokeOtherMine() {
        Long userId = StpUtil.getLoginIdAsLong();
        return R.ok(sysLoginSessionService.revokeOthersBySelf(userId, StpUtil.getTokenValue()));
    }
}
