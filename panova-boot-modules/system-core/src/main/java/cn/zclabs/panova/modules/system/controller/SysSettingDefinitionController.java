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
import cn.zclabs.panova.modules.system.application.dto.setting.SysSettingFieldAccessSaveDTO;
import cn.zclabs.panova.modules.system.application.service.SysSettingFieldAccessService;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysSettingAccessVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 设置字段访问配置控制器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@RestController
@Validated
@RequiredArgsConstructor
@Tag(name = "设置字段访问配置")
@RequestMapping("/sys/setting-definition")
public class SysSettingDefinitionController {

    private final SysSettingFieldAccessService sysSettingFieldAccessService;

    /**
     * 查询字段访问策略
     *
     * @return {@link R} 字段访问配置结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @GetMapping("/field-access")
    @SaCheckPermission("sys:setting-definition:page")
    @Operation(summary = "查询字段访问策略", description = "返回三个代码注册设置组，以及每个字段当前对租户的可见、只读或可配置策略")
    public R<List<SysSettingAccessVO>> listFieldAccess() {
        return R.ok(sysSettingFieldAccessService.listFieldAccess());
    }

    /**
     * 批量保存字段访问策略
     *
     * @param saveDTO 保存请求
     * @return {@link R} 是否保存成功
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @PutMapping("/field-access")
    @SaCheckPermission("sys:setting-definition:update")
    @Operation(summary = "保存字段访问策略", description = "完整更新三个设置组的字段访问策略；策略收紧时同步清理不再允许保留的租户字段值")
    public R<Boolean> updateFieldAccess(@Valid @RequestBody SysSettingFieldAccessSaveDTO saveDTO) {
        return R.ok(sysSettingFieldAccessService.updateFieldAccess(saveDTO));
    }
}
