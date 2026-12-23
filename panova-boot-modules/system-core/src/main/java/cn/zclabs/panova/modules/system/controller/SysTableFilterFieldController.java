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
import cn.zclabs.panova.modules.system.api.dict.SysDictApi;
import cn.zclabs.panova.modules.system.api.dict.dto.DictItemDTO;
import cn.zclabs.panova.modules.system.application.dto.SysEnableStatusUpdateDTO;
import cn.zclabs.panova.modules.system.application.dto.dict.SysDictQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.table.filter.SysTableFilterFieldCandidateQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.table.filter.SysTableFilterFieldCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.table.filter.SysTableFilterFieldUpdateDTO;
import cn.zclabs.panova.modules.system.application.service.SysDictService;
import cn.zclabs.panova.modules.system.application.service.SysTableFilterFieldService;
import cn.zclabs.panova.modules.system.controller.vo.dict.SysDictVO;
import cn.zclabs.panova.modules.system.controller.vo.table.filter.SysTableFilterCandidateFieldVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 当前表格的筛选字段设置入口
 * <p>
 * 只操作请求中的 tableKey，不再提供跨表格配置清单
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-07
 */
@RestController
@Validated
@RequiredArgsConstructor
@Tag(name = "筛选字段配置")
@RequestMapping("/sys/table-filter-field")
public class SysTableFilterFieldController {

    private final SysDictService sysDictService;
    private final SysTableFilterFieldService sysTableFilterFieldService;

    private final SysDictApi sysDictApi;

    /**
     * 查询一个表格的候选字段
     *
     * @param queryDTO 表格标识
     * @return {@link R} 候选字段及已有配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    @PostMapping("/candidates")
    @SaCheckPermission("sys:table-filter-field:page")
    @Operation(summary = "查询候选字段", description = "查询一个表格的候选字段及已有配置")
    public R<List<SysTableFilterCandidateFieldVO>> listCandidateFields(
        @Valid @RequestBody SysTableFilterFieldCandidateQueryDTO queryDTO) {
        return R.ok(sysTableFilterFieldService.listCandidateFields(queryDTO.getTableKey()));
    }

    /**
     * 分页查询设置页可选的数据字典
     *
     * @param queryDTO 字典查询条件
     * @return {@link R} 已启用字典分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    @PostMapping("/dictionaries/page")
    @SaCheckPermission("sys:table-filter-field:page")
    @Operation(summary = "分页查询字典", description = "分页查询设置页可选的数据字典")
    public R<RPage<SysDictVO>> pageDictionaries(@Valid @RequestBody SysDictQueryDTO queryDTO) {
        return R.ok(sysDictService.page(queryDTO));
    }

    /**
     * 查询设置页所选字典的已启用选项
     *
     * @param dictCode 字典编码
     * @return {@link R} 已启用字典项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    @GetMapping("/dictionaries/items")
    @SaCheckPermission("sys:table-filter-field:page")
    @Operation(summary = "查询字典项", description = "查询设置页所选字典的已启用选项")
    public R<List<DictItemDTO>> listDictionaryItems(@RequestParam @NotBlank @Size(max = 128) String dictCode) {
        return R.ok(sysDictApi.listByCode(dictCode));
    }

    /**
     * 从候选能力中启用一个筛选字段
     *
     * @param createDTO 字段配置
     * @return {@link R} 新配置 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    @PostMapping
    @SaCheckPermission("sys:table-filter-field:create")
    @Operation(summary = "启用筛选字段", description = "从候选能力中启用一个筛选字段")
    public R<Long> create(@Valid @RequestBody SysTableFilterFieldCreateDTO createDTO) {
        return R.ok(sysTableFilterFieldService.create(createDTO));
    }

    /**
     * 更新字段的展示和操作符配置
     *
     * @param id        配置 ID
     * @param updateDTO 字段配置
     * @return {@link R} 空响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    @PutMapping("/{id}")
    @SaCheckPermission("sys:table-filter-field:update")
    @Operation(summary = "更新筛选字段", description = "更新字段的展示和操作符配置")
    public R<Void> update(@PathVariable Long id, @Valid @RequestBody SysTableFilterFieldUpdateDTO updateDTO) {
        sysTableFilterFieldService.update(id, updateDTO);
        return R.ok();
    }

    /**
     * 启用或停用筛选字段
     *
     * @param id        配置 ID
     * @param updateDTO 启停参数
     * @return {@link R} 空响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    @PutMapping("/{id}/status")
    @SaCheckPermission("sys:table-filter-field:update")
    @Operation(summary = "启用或停用筛选字段", description = "根据配置 ID 启用或停用筛选字段")
    public R<Void> updateFilterActive(@PathVariable Long id, @Valid @RequestBody SysEnableStatusUpdateDTO updateDTO) {
        sysTableFilterFieldService.updateFilterActive(id, updateDTO.getStatus());
        return R.ok();
    }
}
