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
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.modules.system.application.dto.dept.SysDeptCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.dept.SysDeptQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.dept.SysDeptUpdateDTO;
import cn.zclabs.panova.modules.system.application.service.SysDeptService;
import cn.zclabs.panova.modules.system.controller.vo.dept.SysDeptStatusImpactVO;
import cn.zclabs.panova.modules.system.controller.vo.dept.SysDeptTreeVO;
import cn.zclabs.panova.modules.system.controller.vo.dept.SysDeptVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 部门管理控制器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@RestController
@Validated
@RequiredArgsConstructor
@Tag(name = "部门管理")
@RequestMapping("/sys/dept")
public class SysDeptController {

    private final SysDeptService sysDeptService;

    /**
     * 查询部门详情
     *
     * @param id 部门 ID
     * @return {@link R} 部门详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @GetMapping("/{id}")
    @SaCheckPermission("sys:dept:detail")
    @Operation(summary = "查询部门详情", description = "按部门 ID 查询部门详情")
    public R<SysDeptVO> getById(@PathVariable Long id) {
        return R.ok(sysDeptService.getById(id));
    }

    /**
     * 创建部门
     *
     * @param createDTO 创建参数
     * @return {@link R} 新部门 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @PostMapping
    @SaCheckPermission("sys:dept:create")
    @Operation(summary = "创建部门", description = "创建一个新的部门")
    public R<Long> create(@Valid @RequestBody SysDeptCreateDTO createDTO) {
        return R.ok(sysDeptService.create(createDTO));
    }

    /**
     * 更新部门
     *
     * @param updateDTO 更新参数
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @PutMapping
    @SaCheckPermission("sys:dept:update")
    @Operation(summary = "更新部门", description = "按部门 ID 更新部门信息")
    public R<Void> update(@Valid @RequestBody SysDeptUpdateDTO updateDTO) {
        sysDeptService.update(updateDTO);
        return R.ok();
    }

    /**
     * 查询停用部门时需要一并停用的下级
     * <p>
     * 编辑抽屉保存停用前调用，权限与更新一致
     *
     * @param id 部门 ID
     * @return {@link R} 启用的下级部门数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @GetMapping("/{id}/disable-impact")
    @SaCheckPermission("sys:dept:update")
    @Operation(summary = "查询部门停用影响", description = "统计停用部门时需要一并停用的启用下级部门数量")
    public R<SysDeptStatusImpactVO> getDisableImpact(@PathVariable Long id) {
        return R.ok(sysDeptService.getStatusImpact(id, CommonStatus.DISABLED));
    }

    /**
     * 查询启用部门时可以一并启用的下级
     * <p>
     * 编辑抽屉保存启用前调用，权限与更新一致
     *
     * @param id 部门 ID
     * @return {@link R} 停用的下级部门数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @GetMapping("/{id}/enable-impact")
    @SaCheckPermission("sys:dept:update")
    @Operation(summary = "查询部门启用影响", description = "统计启用部门时可以一并启用的停用下级部门数量")
    public R<SysDeptStatusImpactVO> getEnableImpact(@PathVariable Long id) {
        return R.ok(sysDeptService.getStatusImpact(id, CommonStatus.ENABLED));
    }

    /**
     * 批量删除部门
     *
     * @param ids 部门 ID 列表
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @DeleteMapping
    @SaCheckPermission("sys:dept:delete")
    @Operation(summary = "批量删除部门", description = "按部门 ID 列表批量删除部门")
    public R<Void> remove(@RequestBody List<Long> ids) {
        sysDeptService.remove(ids);
        return R.ok();
    }

    /**
     * 查询部门树
     *
     * @param queryDTO 查询条件
     * @return {@link R} 部门树节点列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @GetMapping("/tree")
    @SaCheckPermission("sys:dept:tree")
    @Operation(summary = "查询部门树", description = "按组织、部门名称或编码筛选，并以层级结构返回匹配的部门")
    public R<List<SysDeptTreeVO>> getTree(SysDeptQueryDTO queryDTO) {
        return R.ok(sysDeptService.getTree(queryDTO));
    }

}
