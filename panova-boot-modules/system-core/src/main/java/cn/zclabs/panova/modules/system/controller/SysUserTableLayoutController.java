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
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.modules.system.application.dto.user.SysUserTableLayoutResetDTO;
import cn.zclabs.panova.modules.system.application.dto.user.SysUserTableLayoutSaveDTO;
import cn.zclabs.panova.modules.system.application.service.SysUserTableLayoutService;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserTableLayoutVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/**
 * 当前用户表格列布局控制器
 * <p>
 * 仅提供当前工作区的单表布局保存与重置接口；读取统一由 {@code POST /sys/table/initialize} 下发
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-28
 */
@RestController
@Validated
@RequiredArgsConstructor
@Tag(name = "用户表格列布局")
@RequestMapping("/sys/user/me/table-layouts")
public class SysUserTableLayoutController {

    private final SysUserTableLayoutService sysUserTableLayoutService;

    /**
     * 保存当前登录用户在当前工作区下指定表格的列布局
     *
     * @param saveDTO 表格标识、版本号与列状态
     * @return {@link R} 保存后的列布局与新版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-28
     */
    @PutMapping
    @SaCheckLogin
    @Operation(summary = "保存我的表格列布局", description = "按当前工作区保存单表列布局并返回最新版本号，首次创建需显式传入 null 版本")
    public R<SysUserTableLayoutVO> saveLayout(@Valid @RequestBody SysUserTableLayoutSaveDTO saveDTO) {
        return R.ok(sysUserTableLayoutService.saveCurrentUserLayout(saveDTO));
    }

    /**
     * 重置当前登录用户在当前工作区下指定表格的列布局
     *
     * @param resetDTO 表格标识与已确认版本号
     * @return {@link R} 重置后的空布局与新版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-28
     */
    @DeleteMapping
    @SaCheckLogin
    @Operation(summary = "重置我的表格列布局", description = "清空当前工作区指定表格的列布局，保留行记录并返回最新版本号")
    public R<SysUserTableLayoutVO> removeLayout(@Valid @RequestBody SysUserTableLayoutResetDTO resetDTO) {
        return R.ok(sysUserTableLayoutService.removeCurrentUserLayout(resetDTO));
    }
}
