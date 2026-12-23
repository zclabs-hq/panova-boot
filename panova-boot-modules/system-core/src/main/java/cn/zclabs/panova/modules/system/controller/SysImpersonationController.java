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
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.application.dto.auth.SysImpersonationQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.auth.SysImpersonationStartDTO;
import cn.zclabs.panova.modules.system.application.service.SysImpersonationSessionService;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysImpersonationCurrentVO;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysImpersonationSessionVO;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysImpersonationTokenVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 平台代入控制器：发起 / 退出 / 强制结束 / 审计查询共用 {@code /platform/impersonate} 前缀，仅供平台后台调用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-22
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "平台代入审计")
@RequestMapping("/platform/impersonate")
public class SysImpersonationController {

    private final SysImpersonationSessionService sysImpersonationSessionService;

    /**
     * 平台管理员以目标租户中的指定用户身份进入系统
     *
     * @param startDTO 发起请求（目标租户 / 目标用户 / 理由必填）
     * @return {@link R} 专用代入令牌和顶部提示条所需信息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @PostMapping("/start")
    @SaCheckPermission("platform:impersonate:start")
    @Operation(summary = "进入租户用户视角", description = "平台管理员以指定租户成员身份进入系统处理问题，并记录操作原因和完整审计信息；不允许重复代入")
    public R<SysImpersonationTokenVO> start(@Valid @RequestBody SysImpersonationStartDTO startDTO) {
        return R.ok(sysImpersonationSessionService.start(startDTO));
    }

    /**
     * 退出代入：要求当前请求 token 为代入 token
     *
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @PostMapping("/end")
    @SaCheckLogin
    @Operation(summary = "退出租户用户视角", description = "结束当前代入会话并使代入登录立即失效")
    public R<Void> end() {
        sysImpersonationSessionService.end();
        return R.ok();
    }

    /**
     * 查询当前进行中的代入会话：供代入用户刷新页面后恢复顶部提示条
     *
     * @return {@link R} 当前进行中的代入会话；非代入或代入已结束时数据为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @GetMapping("/current")
    @SaCheckLogin
    @Operation(summary = "查询当前代入会话", description = "供代入用户刷新页面后恢复顶部提示条；当前登录不是进行中的代入时返回空")
    public R<SysImpersonationCurrentVO> current() {
        return R.ok(sysImpersonationSessionService.currentActiveSession());
    }

    /**
     * 强制结束进行中的代入会话（平台后台审计页处置）
     *
     * @param id 代入记录主键
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @PostMapping("/{id}/revoke")
    @SaCheckPermission("platform:impersonate:revoke")
    @Operation(summary = "强制结束代入会话", description = "结束指定的进行中代入会话，并使对应代入登录立即失效")
    public R<Void> revoke(@Parameter(description = "代入审计行主键") @PathVariable Long id) {
        if (!sysImpersonationSessionService.forceRevoke(id)) {
            throw BizException.i18n("system.impersonation.session.not-found");
        }
        return R.ok();
    }

    /**
     * 平台后台分页查询代入审计
     *
     * @param queryDTO 查询条件
     * @return {@link R} 分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @PostMapping("/page")
    @SaCheckPermission("platform:impersonate:page")
    @Operation(summary = "分页查询代入记录", description = "按操作人、目标用户、目标租户或会话状态筛选平台代入记录")
    public R<RPage<SysImpersonationSessionVO>> page(@RequestBody SysImpersonationQueryDTO queryDTO) {
        return R.ok(sysImpersonationSessionService.page(queryDTO));
    }
}
