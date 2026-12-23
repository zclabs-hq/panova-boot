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

package cn.zclabs.panova.modules.sales.infrastructure.access;

import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.security.BizAccessProvider;
import cn.zclabs.panova.modules.sales.domain.constants.SalesFileTypes;
import cn.zclabs.panova.modules.sales.domain.entity.SalesOrder;
import cn.zclabs.panova.modules.sales.domain.repository.SalesOrderRepository;
import cn.zclabs.panova.modules.system.api.approval.SysApprovalApi;
import cn.zclabs.panova.modules.system.api.file.spi.FileAccessProvider;
import cn.zclabs.panova.modules.system.api.file.spi.FileBusinessType;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 销售订单附件和操作记录共用的访问校验，仅适用于租户会话
 * 读取要求订单在 {@code READ} 数据范围内，或当前用户有权查看该订单的审批记录
 * 上传和删除附件按 {@code WRITE} 数据范围校验
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-05
 */
@Component
@RequiredArgsConstructor
public class SalesOrderAccessProvider implements FileAccessProvider, BizAccessProvider {

    private final SalesOrderRepository salesOrderRepository;

    private final ObjectProvider<SysApprovalApi> flowApprovalApiProvider;

    @Override
    public FileBusinessType businessType() {
        return SalesFileTypes.ORDER;
    }

    @Override
    public boolean canRead(Long bizId) {
        if (bizId == null) {
            return false;
        }

        // 订单归属租户，先确认会话处于租户工作区，再判断订单和审批的读取权限
        if (!UserContextHolder.session().isTenant()) {
            return false;
        }

        // 按审批详情加载订单的规则，允许有审批查看权限的用户读取订单；缺失审批模块时不放宽读取权限
        if (salesOrderRepository.findById(bizId) != null) {
            return true;
        }
        SysApprovalApi flowApprovalApi = flowApprovalApiProvider.getIfAvailable();
        return flowApprovalApi != null && flowApprovalApi.canViewDocument("sales.order.confirm", bizId);
    }

    @Override
    public Set<Long> filterReadable(Collection<Long> bizIds) {
        // 1. 把可读取的订单限定在租户会话中
        if (!UserContextHolder.session().isTenant()) {
            return Set.of();
        }

        // 2. 批量查询 READ 数据范围内的订单
        Set<Long> readable = salesOrderRepository.findByIds(bizIds).stream()
            .map(SalesOrder::getId)
            .collect(Collectors.toCollection(HashSet::new));

        // 3. 批量检查其余订单的审批查看权限，与 canRead 的规则一致；缺失审批模块时不再回退放行
        SysApprovalApi flowApprovalApi = flowApprovalApiProvider.getIfAvailable();
        if (flowApprovalApi == null) {
            return readable;
        }
        List<Long> others = bizIds.stream().filter(bizId -> !readable.contains(bizId)).toList();
        if (ObjectUtils.isNotEmpty(others)) {
            readable.addAll(flowApprovalApi.filterViewableDocuments("sales.order.confirm", others));
        }
        return readable;
    }

    @Override
    public boolean canWrite(Long bizId) {
        return bizId != null
            && UserContextHolder.session().isTenant()
            && DataScopeContextHolder.callWithWriteRules(() -> salesOrderRepository.findById(bizId)) != null;
    }
}
