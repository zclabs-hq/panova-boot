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
import cn.zclabs.panova.modules.system.application.dto.dept.position.SysDeptPositionCreateDTO;
import cn.zclabs.panova.modules.system.application.service.SysDeptPositionService;
import cn.zclabs.panova.modules.system.controller.vo.dept.position.SysDeptPositionListVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/**
 * 部门岗位关联管理控制器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Validated
@RestController
@RequiredArgsConstructor
@Tag(name = "部门岗位关联管理")
@RequestMapping("/sys/dept/position")
public class SysDeptPositionController {

    private final SysDeptPositionService sysDeptPositionService;

    /**
     * 查询部门的岗位关联
     *
     * @param deptId 部门ID
     * @return {@link R} 部门版本及岗位关联列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @GetMapping("/{deptId}")
    @SaCheckPermission("sys:dept:position:list")
    @Operation(summary = "查询部门岗位关系", description = "返回指定部门的版本和与岗位的全部关联关系")
    public R<SysDeptPositionListVO> listByDeptId(@PathVariable Long deptId) {
        return R.ok(sysDeptPositionService.listByDeptId(deptId));
    }

    /**
     * 分配部门岗位关联（按差异增删）
     *
     * @param createDTO 包含 deptId、version 和 positionIds 的请求对象
     * @return {@link R} 保存后的部门版本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @PutMapping
    @SaCheckPermission("sys:dept:position:assign")
    @Operation(summary = "分配部门岗位", description = "校验部门版本后按提交的岗位列表更新指定部门的岗位分配，保留已选岗位并移除未选岗位")
    public R<Integer> assign(@Valid @RequestBody SysDeptPositionCreateDTO createDTO) {
        return R.ok(sysDeptPositionService.assign(createDTO));
    }
}
