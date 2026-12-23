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
import cn.dev33.satoken.annotation.SaMode;
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.infrastructure.scaffold.AbstractController;
import cn.zclabs.panova.modules.system.application.dto.tenant.plan.SysTenantPlanCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.tenant.plan.SysTenantPlanQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.tenant.plan.SysTenantPlanUpdateDTO;
import cn.zclabs.panova.modules.system.application.service.SysTenantPlanService;
import cn.zclabs.panova.modules.system.controller.vo.tenant.plan.SysTenantPlanVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 平台套餐管理接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-08
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "租户套餐")
@RequestMapping("/sys/tenant-plan")
public class SysTenantPlanController extends AbstractController<SysTenantPlanVO, SysTenantPlanQueryDTO,
    SysTenantPlanCreateDTO, SysTenantPlanUpdateDTO, SysTenantPlanService> {

    private final SysTenantPlanService sysTenantPlanService;

    @Override
    protected SysTenantPlanService service() {
        return sysTenantPlanService;
    }

    /**
     * 查询可分配套餐
     *
     * @param currentId 当前已分配的套餐 ID，编辑时保留停用套餐
     * @return {@link R} 套餐列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    @GetMapping("/options")
    @SaCheckPermission(value = {"sys:tenant:create", "sys:tenant:update", "sys:tenant-plan:page"}, mode = SaMode.OR)
    @Operation(summary = "查询可分配套餐", description = "仅平台可用，返回启用套餐；传入 currentId 时同时返回该套餐，即使已停用，供编辑租户时回显")
    public R<List<SysTenantPlanVO>> options(@Parameter(description = "当前已分配的套餐 ID，传入后保留该套餐的停用选项")
                                            @RequestParam(required = false) Long currentId) {
        return R.ok(sysTenantPlanService.listOptions(currentId));
    }

}
