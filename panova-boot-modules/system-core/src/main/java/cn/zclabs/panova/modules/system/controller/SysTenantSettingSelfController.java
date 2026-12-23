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
import cn.zclabs.panova.modules.system.application.dto.setting.SysSettingValueRestoreDTO;
import cn.zclabs.panova.modules.system.application.dto.setting.SysSettingValueSaveDTO;
import cn.zclabs.panova.modules.system.application.service.SysTenantSettingSelfService;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysSettingViewVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/**
 * 租户自助设置控制器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@RestController
@Validated
@RequiredArgsConstructor
@Tag(name = "租户自助设置")
@RequestMapping("/sys/tenant-setting/self")
public class SysTenantSettingSelfController {

    private final SysTenantSettingSelfService sysTenantSettingSelfService;

    /**
     * @return {@link R} 当前租户生效设置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @GetMapping
    @SaCheckPermission("sys:tenant-setting:read")
    @Operation(summary = "查询当前租户设置", description = "返回当前租户逐字段合并后的设置；平台专属字段会标记为不可见")
    public R<SysSettingViewVO> getSettings() {
        return R.ok(sysTenantSettingSelfService.getSettings());
    }

    /**
     * @param saveDTO 设置组保存请求
     * @return {@link R} 设置值 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @PutMapping
    @SaCheckPermission("sys:tenant-setting:update")
    @Operation(summary = "保存当前租户设置组", description = "按 settingKey 保存当前租户可配置字段；只读及平台专属字段不会被覆盖")
    public R<Long> save(@Valid @RequestBody SysSettingValueSaveDTO saveDTO) {
        return R.ok(sysTenantSettingSelfService.save(saveDTO));
    }

    /**
     * @param restoreDTO 设置组编码及预期覆盖记录 ID 和版本
     * @return {@link R} 是否发生变化
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @DeleteMapping
    @SaCheckPermission("sys:tenant-setting:update")
    @Operation(summary = "恢复当前租户设置组继承", description = "校验原覆盖记录 ID 和版本后清除当前租户可配置字段值，使其重新继承平台值")
    public R<Boolean> removeValue(@Valid @RequestBody SysSettingValueRestoreDTO restoreDTO) {
        return R.ok(sysTenantSettingSelfService.removeValue(restoreDTO.settingKey(), restoreDTO.id(),
            restoreDTO.version()));
    }
}
