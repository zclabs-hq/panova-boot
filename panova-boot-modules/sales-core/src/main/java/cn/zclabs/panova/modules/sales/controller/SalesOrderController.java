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

package cn.zclabs.panova.modules.sales.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.dto.IdVersionDTO;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.infrastructure.idempotent.Idempotent;
import cn.zclabs.panova.infrastructure.idempotent.IdempotentMode;
import cn.zclabs.panova.infrastructure.tablefilter.FilterableTable;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderApprovalSubmitDTO;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderCreateDTO;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderQueryDTO;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderUpdateDTO;
import cn.zclabs.panova.modules.sales.application.service.SalesOrderService;
import cn.zclabs.panova.modules.sales.controller.vo.order.SalesOrderApprovalPreparationVO;
import cn.zclabs.panova.modules.sales.controller.vo.order.SalesOrderDashboardSummaryVO;
import cn.zclabs.panova.modules.sales.controller.vo.order.SalesOrderVO;
import cn.zclabs.panova.modules.sales.domain.constants.SalesTableKeys;
import cn.zclabs.panova.modules.system.api.approval.SysApprovalApi;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 销售订单控制器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-06
 */
@RestController
@Validated
@Tag(name = "销售订单")
@RequestMapping("/sls/order")
@RequiredArgsConstructor
public class SalesOrderController {

    private final SalesOrderService salesOrderService;

    /**
     * 分页查询销售订单，权限码定位菜单，tableKey 关联高级筛选与数据权限元数据
     *
     * @param queryDTO 查询条件
     * @return {@link R} 分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-06
     */
    @PostMapping("/page")
    @SaCheckPermission("sls:order:page")
    @FilterableTable(tableKey = SalesTableKeys.ORDER, workspace = WorkspaceType.TENANT)
    @Operation(summary = "分页查询销售订单", description = "分页返回当前租户可见的销售订单")
    public R<RPage<SalesOrderVO>> page(@Validated @RequestBody SalesOrderQueryDTO queryDTO) {
        return R.ok(salesOrderService.page(queryDTO));
    }

    /**
     * 查询销售订单详情
     *
     * @param id 订单 ID
     * @return {@link R} 订单详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-06
     */
    @GetMapping("/{id}")
    @SaCheckPermission("sls:order:detail")
    @Operation(summary = "查询详情", description = "按唯一标识查询销售订单详情")
    public R<SalesOrderVO> getById(@PathVariable Long id) {
        return R.ok(salesOrderService.getById(id));
    }

    /**
     * 新增销售订单
     *
     * @param createDTO 创建请求
     * @return {@link R} 新订单 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-06
     */
    @PostMapping
    @SaCheckPermission("sls:order:create")
    @Operation(summary = "新增", description = "创建销售订单")
    public R<Long> create(@Valid @RequestBody SalesOrderCreateDTO createDTO) {
        return R.ok(salesOrderService.create(createDTO));
    }

    /**
     * 更新销售订单
     *
     * @param updateDTO 更新请求
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-06
     */
    @PutMapping
    @SaCheckPermission("sls:order:update")
    @Operation(summary = "更新", description = "按乐观锁版本条件更新可编辑状态的销售订单")
    public R<Void> update(@Valid @RequestBody SalesOrderUpdateDTO updateDTO) {
        salesOrderService.update(updateDTO);
        return R.ok();
    }

    /**
     * 按 ID 与乐观锁版本批量删除销售订单
     *
     * @param items 待删除订单的 ID 与版本列表
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    @DeleteMapping
    @SaCheckPermission("sls:order:delete")
    @Operation(summary = "批量删除", description = "按打开快照的 ID 与版本批量删除可编辑状态的销售订单，任一项过期则整批回滚")
    public R<Void> remove(@RequestBody List<@Valid @NotNull(message = "{common.validation.value.required}") IdVersionDTO> items) {
        salesOrderService.removeWithVersions(items);
        return R.ok();
    }

    /**
     * 提交审批
     *
     * @param id  订单 ID
     * @param dto 提交审批请求（必传订单版本，可选自选审批人与抄送人）
     * @return {@link R} 提交结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-31
     */
    @PostMapping("/{id}/submit-approval")
    @SaCheckPermission("sls:order:audit")
    @Idempotent(prefix = "sls:order:submit", timeoutSeconds = 5, mode = IdempotentMode.TOKEN)
    @Operation(summary = "提交审批", description = "仅草稿和已拒绝的订单可提交，须携带当前订单版本与可选选人结果。")
    public R<SysApprovalApi.Result> submitApproval(@PathVariable Long id,
                                                   @Valid @RequestBody SalesOrderApprovalSubmitDTO dto) {
        return R.ok(salesOrderService.submitApproval(id, dto));
    }

    /**
     * 提交审批前读取订单摘要并试算审批路径
     *
     * @param id 订单 ID
     * @return {@link R} 订单摘要，以及审批节点、预计办理人和上次提交的选择
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-31
     */
    @GetMapping("/{id}/approval-preparation")
    @SaCheckPermission("sls:order:audit")
    @Operation(summary = "准备提交审批", description = "提交审批弹窗使用，按修改数据范围读取一次订单，返回订单摘要和按当前数据试算的审批节点、预计办理人")
    public R<SalesOrderApprovalPreparationVO> getApprovalPreparation(@PathVariable Long id) {
        return R.ok(salesOrderService.getApprovalPreparation(id));
    }

    /**
     * 查询当前用户可见范围内的销售订单工作台概览
     *
     * @return {@link R} 销售订单工作台概览
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @GetMapping("/dashboard-summary")
    @SaCheckPermission("sls:order:page")
    @Operation(summary = "查询销售订单工作台概览", description = "按当前租户与数据权限范围返回各状态订单计数、本月新建订单金额及近 7 日下单趋势。")
    public R<SalesOrderDashboardSummaryVO> getDashboardSummary() {
        return R.ok(salesOrderService.getDashboardSummary());
    }
}
