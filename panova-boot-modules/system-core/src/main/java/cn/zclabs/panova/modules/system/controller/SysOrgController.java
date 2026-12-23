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
import cn.zclabs.panova.modules.system.application.dto.org.SysOrgCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.org.SysOrgQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.org.SysOrgUpdateDTO;
import cn.zclabs.panova.modules.system.application.service.SysOrgService;
import cn.zclabs.panova.modules.system.controller.vo.org.SysOrgStatusImpactVO;
import cn.zclabs.panova.modules.system.controller.vo.org.SysOrgTreeVO;
import cn.zclabs.panova.modules.system.controller.vo.org.SysOrgVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 组织管理控制器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@RestController
@Validated
@RequiredArgsConstructor
@Tag(name = "组织管理")
@RequestMapping("/sys/org")
public class SysOrgController {

    private final SysOrgService sysOrgService;

    /**
     * 查询组织详情
     *
     * @param id 组织 ID
     * @return {@link R} 组织详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @GetMapping("/{id}")
    @SaCheckPermission("sys:org:detail")
    @Operation(summary = "查询组织详情", description = "按组织 ID 查询组织详情")
    public R<SysOrgVO> getById(@PathVariable Long id) {
        return R.ok(sysOrgService.getById(id));
    }

    /**
     * 创建组织
     *
     * @param createDTO 创建参数
     * @return {@link R} 新组织 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @PostMapping
    @SaCheckPermission("sys:org:create")
    @Operation(summary = "创建组织", description = "创建一个新的组织")
    public R<Long> create(@Valid @RequestBody SysOrgCreateDTO createDTO) {
        return R.ok(sysOrgService.create(createDTO));
    }

    /**
     * 更新组织
     *
     * @param updateDTO 更新参数
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @PutMapping
    @SaCheckPermission("sys:org:update")
    @Operation(summary = "更新组织", description = "按组织 ID 更新组织信息")
    public R<Void> update(@Valid @RequestBody SysOrgUpdateDTO updateDTO) {
        sysOrgService.update(updateDTO);
        return R.ok();
    }

    /**
     * 查询停用组织时需要一并停用的下级
     * <p>
     * 编辑抽屉保存停用前调用，权限与更新一致
     *
     * @param id 组织 ID
     * @return {@link R} 启用的下级组织和部门数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @GetMapping("/{id}/disable-impact")
    @SaCheckPermission("sys:org:update")
    @Operation(summary = "查询组织停用影响", description = "统计停用组织时需要一并停用的启用下级组织和部门数量")
    public R<SysOrgStatusImpactVO> getDisableImpact(@PathVariable Long id) {
        return R.ok(sysOrgService.getStatusImpact(id, CommonStatus.DISABLED));
    }

    /**
     * 查询启用组织时可以一并启用的下级
     * <p>
     * 编辑抽屉保存启用前调用，权限与更新一致
     *
     * @param id 组织 ID
     * @return {@link R} 停用的下级组织和部门数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @GetMapping("/{id}/enable-impact")
    @SaCheckPermission("sys:org:update")
    @Operation(summary = "查询组织启用影响", description = "统计启用组织时可以一并启用的停用下级组织和部门数量")
    public R<SysOrgStatusImpactVO> getEnableImpact(@PathVariable Long id) {
        return R.ok(sysOrgService.getStatusImpact(id, CommonStatus.ENABLED));
    }

    /**
     * 批量删除组织
     *
     * @param ids 组织 ID 列表
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @DeleteMapping
    @SaCheckPermission("sys:org:delete")
    @Operation(summary = "批量删除组织", description = "按组织 ID 列表批量删除组织")
    public R<Void> remove(@RequestBody List<Long> ids) {
        sysOrgService.remove(ids);
        return R.ok();
    }

    /**
     * 查询组织树
     *
     * @param queryDTO 查询条件
     * @return {@link R} 组织树节点列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @PostMapping("/tree")
    @SaCheckPermission("sys:org:tree")
    @Operation(summary = "查询组织树", description = "按组织名称或编码筛选，并以层级结构返回匹配的组织")
    public R<List<SysOrgTreeVO>> getTree(@RequestBody SysOrgQueryDTO queryDTO) {
        return R.ok(sysOrgService.getTree(queryDTO));
    }
}
