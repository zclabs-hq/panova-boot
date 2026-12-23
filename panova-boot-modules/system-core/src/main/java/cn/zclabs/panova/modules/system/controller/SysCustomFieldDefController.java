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
import cn.zclabs.panova.common.dto.IdVersionDTO;
import cn.zclabs.panova.modules.system.application.dto.customfield.SysCustomFieldDefCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.customfield.SysCustomFieldDefQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.customfield.SysCustomFieldDefStatusDTO;
import cn.zclabs.panova.modules.system.application.dto.customfield.SysCustomFieldDefUpdateDTO;
import cn.zclabs.panova.modules.system.application.service.SysCustomFieldDefService;
import cn.zclabs.panova.modules.system.controller.vo.customfield.SysCustomFieldDefVO;
import cn.zclabs.panova.modules.system.controller.vo.customfield.SysCustomFieldEntityVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 租户自定义字段定义管理接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Validated
@RestController
@RequiredArgsConstructor
@Tag(name = "自定义字段管理")
@RequestMapping("/sys/custom-field-def")
public class SysCustomFieldDefController {

    private final SysCustomFieldDefService sysCustomFieldDefService;

    /**
     * 分页查询当前租户的自定义字段定义
     *
     * @param queryDTO 分页查询条件
     * @return {@link R} 自定义字段分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @PostMapping("/page")
    @SaCheckPermission("sys:custom-field:page")
    @Operation(summary = "分页查询自定义字段", description = "按实体编码与筛选条件分页查询当前租户的自定义字段定义")
    public R<RPage<SysCustomFieldDefVO>> page(@RequestBody SysCustomFieldDefQueryDTO queryDTO) {
        return R.ok(sysCustomFieldDefService.page(queryDTO));
    }

    /**
     * 按 ID 查询自定义字段详情
     *
     * @param id 主键 ID
     * @return {@link R} 自定义字段定义详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @GetMapping("/{id:\\d+}")
    @SaCheckPermission("sys:custom-field:page")
    @Operation(summary = "查询自定义字段详情", description = "按主键查询当前租户下的自定义字段定义")
    public R<SysCustomFieldDefVO> getById(@PathVariable Long id) {
        return R.ok(sysCustomFieldDefService.getById(id));
    }

    /**
     * 新增自定义字段定义
     *
     * @param createDTO 新增请求
     * @return {@link R} 新建字段定义 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @PostMapping
    @SaCheckPermission("sys:custom-field:create")
    @Operation(summary = "新增自定义字段", description = "在当前租户下为已注册业务实体新增自定义字段")
    public R<Long> create(@Valid @RequestBody SysCustomFieldDefCreateDTO createDTO) {
        return R.ok(sysCustomFieldDefService.create(createDTO));
    }

    /**
     * 更新自定义字段定义
     *
     * @param updateDTO 更新请求
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @PutMapping
    @SaCheckPermission("sys:custom-field:update")
    @Operation(summary = "更新自定义字段", description = "修改自定义字段定义配置，字段键创建后不可修改")
    public R<Void> update(@Valid @RequestBody SysCustomFieldDefUpdateDTO updateDTO) {
        sysCustomFieldDefService.update(updateDTO);
        return R.ok();
    }

    /**
     * 按 ID 与版本号批量删除自定义字段定义
     *
     * @param items 待删除主键与版本列表
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @DeleteMapping
    @SaCheckPermission("sys:custom-field:delete")
    @Operation(summary = "删除自定义字段", description = "按主键与预期版本批量逻辑删除当前租户的自定义字段定义")
    public R<Void> remove(
        @NotEmpty(message = "{system.custom-field.validation.ids.required}")
        @Size(max = 100, message = "{system.custom-field.validation.ids.size}")
        @RequestBody List<@Valid @NotNull(message = "{system.custom-field.validation.id-item.required}") IdVersionDTO> items) {
        sysCustomFieldDefService.removeWithVersions(items);
        return R.ok();
    }

    /**
     * 按预期版本切换自定义字段启用或停用状态
     *
     * @param id        字段定义 ID
     * @param updateDTO 状态与版本号更新请求
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @PatchMapping("/{id}/status")
    @SaCheckPermission("sys:custom-field:status")
    @Operation(summary = "更新自定义字段状态", description = "按预期版本号启用或停用指定自定义字段定义")
    public R<Void> updateStatus(@PathVariable Long id, @Valid @RequestBody SysCustomFieldDefStatusDTO updateDTO) {
        sysCustomFieldDefService.updateStatus(id, updateDTO);
        return R.ok();
    }

    /**
     * 查询已注册支持自定义字段的业务实体下拉列表
     *
     * @return {@link R} 已注册实体列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @GetMapping("/entities")
    @SaCheckPermission("sys:custom-field:page")
    @Operation(summary = "自定义字段实体列表", description = "返回已注册支持自定义字段的业务实体编码、名称与字段权限支持标识")
    public R<List<SysCustomFieldEntityVO>> listEntities() {
        return R.ok(sysCustomFieldDefService.listEntities());
    }
}
