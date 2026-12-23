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
import cn.zclabs.panova.common.dto.VersionDTO;
import cn.zclabs.panova.modules.system.application.dto.user.view.SysUserTableViewCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.user.view.SysUserTableViewUpdateDTO;
import cn.zclabs.panova.modules.system.application.service.SysUserTableViewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/**
 * 当前用户管理个人表格视图的入口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-21
 */
@RestController
@Validated
@RequiredArgsConstructor
@Tag(name = "用户表格视图")
@RequestMapping("/sys/user/me/table-views")
public class SysUserTableViewController {

    private final SysUserTableViewService sysUserTableViewService;

    /**
     * 保存当前筛选和排序快照
     *
     * @param createDTO 表格标识与视图内容
     * @return {@link R} 新视图 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-21
     */
    @PostMapping
    @SaCheckLogin
    @Operation(summary = "保存当前筛选和排序快照", description = "保存当前用户在指定表格下的筛选和排序快照作为新的视图")
    public R<Long> create(@RequestBody @Valid SysUserTableViewCreateDTO createDTO) {
        return R.ok(sysUserTableViewService.create(createDTO));
    }

    /**
     * 更新指定视图
     *
     * @param id        视图 ID
     * @param updateDTO 视图内容
     * @return {@link R} 空响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-21
     */
    @PutMapping("/{id}")
    @SaCheckLogin
    @Operation(summary = "更新指定视图", description = "按视图 ID 更新当前用户已保存的视图")
    public R<Void> update(@PathVariable Long id, @RequestBody @Valid SysUserTableViewUpdateDTO updateDTO) {
        sysUserTableViewService.update(id, updateDTO);
        return R.ok();
    }

    /**
     * 删除指定视图
     *
     * @param id  视图 ID
     * @param dto 乐观锁版本号
     * @return {@link R} 空响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-21
     */
    @DeleteMapping("/{id}")
    @SaCheckLogin
    @Operation(summary = "删除指定视图", description = "按视图 ID 和版本号删除当前用户已保存的视图")
    public R<Void> remove(@PathVariable Long id, @Valid @RequestBody VersionDTO dto) {
        sysUserTableViewService.remove(id, dto.version());
        return R.ok();
    }

    /**
     * 把指定视图设为当前表格的默认视图
     *
     * @param id 视图 ID
     * @return {@link R} 空响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-21
     */
    @PutMapping("/{id}/default")
    @SaCheckLogin
    @Operation(summary = "设为默认视图", description = "按视图 ID 把当前用户已保存的视图设为默认")
    public R<Void> setDefault(@PathVariable Long id) {
        sysUserTableViewService.setDefault(id);
        return R.ok();
    }
}
