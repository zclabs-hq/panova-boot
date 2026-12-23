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
import cn.zclabs.panova.modules.system.application.dto.tenant.*;
import cn.zclabs.panova.modules.system.application.service.SysTenantCreationService;
import cn.zclabs.panova.modules.system.application.service.SysTenantService;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantAggregateVO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/**
 * 平台租户管理接口，完整创建由 {@link SysTenantCreationService} 执行，状态和归档单独处理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@RestController
@Validated
@RequiredArgsConstructor
@Tag(name = "租户管理")
@RequestMapping("/sys/tenant")
public class SysTenantController
    extends AbstractController<SysTenantVO, SysTenantQueryDTO, SysTenantCreateDTO, SysTenantUpdateDTO, SysTenantService> {

    private final SysTenantCreationService sysTenantCreationService;
    private final SysTenantService sysTenantService;

    @Override
    protected SysTenantService service() {
        return sysTenantService;
    }

    /**
     * 详情同时返回配额与用量，租户工作区只能读取自身
     *
     * @param id 租户 ID
     * @return {@link R} 租户详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @Override
    @GetMapping("/{id}")
    @SaCheckPermission(value = {"sys:tenant:detail", "sys:tenant-usage:mine"}, mode = SaMode.OR)
    @Operation(summary = "查询租户详情", description = "返回租户资料、配额与用量；平台需租户详情权限，租户成员需订阅用量权限且只能读取当前租户")
    public R<SysTenantVO> getById(@Parameter(description = "租户 ID") @PathVariable Long id) {
        return R.ok(sysTenantService.getById(id));
    }

    /**
     * 新建租户并完成初始化，覆盖父类 CRUD 默认 create
     * 在同一事务中创建租户、所有者成员关系和内置角色，并按套餐开通菜单，任一步失败全部回滚
     *
     * @param createDTO 创建请求对象
     * @return {@link R} 新建租户ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @Override
    @PostMapping
    @SaCheckPermission("sys:tenant:create")
    @Operation(summary = "创建并初始化租户", description = "创建租户及所有者成员关系，初始化租户管理员角色和默认安全策略；任一环节失败时不保留未完成的租户数据")
    public R<Long> create(@Valid @RequestBody SysTenantCreateDTO createDTO) {
        return R.ok(sysTenantCreationService.createWithInitialization(createDTO));
    }

    /**
     * 查询租户基本信息、启用成员数和管理员（所有者）摘要，供平台后台展示租户详情
     *
     * @param id 租户ID
     * @return {@link R} 租户聚合详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @GetMapping("/{id}/aggregate")
    @SaCheckPermission("sys:tenant:detail")
    @Operation(summary = "查询租户概览", description = "仅平台可用，返回租户基本资料、配额与用量、启用成员数量及所有者信息")
    public R<SysTenantAggregateVO> getAggregate(@PathVariable Long id) {
        return R.ok(sysTenantService.getAggregateById(id));
    }

    /**
     * 切换租户生命周期状态：0-禁用 / 1-启用 / 2-归档；归档为终态不可再变更，禁用后禁止登录与新增数据
     *
     * @param id        租户ID
     * @param updateDTO 状态更新请求对象
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @PatchMapping("/{id}/status")
    @SaCheckPermission("sys:tenant:status")
    @Operation(summary = "更新租户状态", description = "启用租户可恢复正常使用，禁用租户将阻止成员登录和新增数据，归档为不可逆操作且必须校验租户版本")
    public R<Void> updateStatus(@PathVariable Long id, @Valid @RequestBody SysTenantStatusUpdateDTO updateDTO) {
        sysTenantService.updateStatus(id, updateDTO.getStatus(), updateDTO.getVersion());
        return R.ok();
    }

    /**
     * 平台调整租户单独配额
     *
     * @param id  租户 ID
     * @param dto 配额与版本
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @PutMapping("/{id}/quota")
    @SaCheckPermission("sys:tenant:update")
    @Operation(summary = "调整租户配额",
        description = "仅平台可用，更新租户配额覆盖值，未设置的配额继承套餐；提交时校验租户版本，已归档租户不可修改")
    public R<Void> updateQuota(@Parameter(description = "租户 ID") @PathVariable Long id,
                               @Valid @RequestBody SysTenantQuotaUpdateDTO dto) {
        sysTenantService.updateQuotas(id, dto);
        return R.ok();
    }
}
