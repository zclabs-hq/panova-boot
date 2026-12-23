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

package cn.zclabs.panova.modules.sales.infrastructure.approval;

import cn.zclabs.panova.common.context.BackgroundIdentity;
import cn.zclabs.panova.modules.sales.domain.model.SalesOrderApprovalCandidate;
import cn.zclabs.panova.modules.sales.domain.repository.SalesOrderRepository;
import cn.zclabs.panova.modules.system.api.approval.SysApprovalApi;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 销售模块装配后补写卸载期间已终止的订单审批结果
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-10-31
 */
@Component
@RequiredArgsConstructor
public class SalesOrderApprovalSynchronizer implements ApplicationRunner {

    /**
     * 单批扫描的待审核订单数
     */
    private static final int BATCH_SIZE = 200;

    /**
     * 同步订单时使用的后台身份
     */
    private static final String JOB_NAME = "sales-order-approval-sync";

    private final SalesOrderRepository repository;

    private final ObjectProvider<SysApprovalApi> approvalProvider;

    @Override
    public void run(@NonNull ApplicationArguments args) {
        SysApprovalApi approval = approvalProvider.getIfAvailable();
        if (approval != null) {
            BackgroundIdentity.runAsPlatform(JOB_NAME, () -> syncPendingOrders(approval));
        }
    }

    /**
     * 按订单 ID 分页扫描，审批查询和写回订单都在订单所属租户内执行
     *
     * @param approval 当前部署的审批服务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-31
     */
    private void syncPendingOrders(SysApprovalApi approval) {
        Long afterId = null;
        List<SalesOrderApprovalCandidate> batch;
        do {
            batch = repository.findPendingApprovals(afterId, BATCH_SIZE);
            if (batch.isEmpty()) {
                return;
            }
            batch.stream().collect(Collectors.groupingBy(SalesOrderApprovalCandidate::tenantId))
                .forEach((tenantId, orders) -> BackgroundIdentity.runInWorkspace(JOB_NAME, tenantId, () -> {
                    Set<Long> terminated = approval.filterTerminatedDocuments("sales.order.confirm",
                        orders.stream().map(SalesOrderApprovalCandidate::id).toList());
                    if (!terminated.isEmpty()) {
                        repository.rejectTerminatedApprovals(orders.stream().filter(order -> terminated.contains(order.id())).toList());
                    }
                }));
            afterId = batch.getLast().id();
        } while (batch.size() == BATCH_SIZE);
    }
}
