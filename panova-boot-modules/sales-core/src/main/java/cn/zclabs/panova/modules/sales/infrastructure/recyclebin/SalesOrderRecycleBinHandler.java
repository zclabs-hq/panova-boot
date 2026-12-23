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

package cn.zclabs.panova.modules.sales.infrastructure.recyclebin;

import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.modules.sales.domain.constants.SalesDataResources;
import cn.zclabs.panova.modules.sales.domain.constants.SalesFileTypes;
import cn.zclabs.panova.modules.sales.domain.entity.SalesOrder;
import cn.zclabs.panova.modules.sales.domain.repository.SalesOrderRepository;
import cn.zclabs.panova.modules.system.api.file.SysFileApi;
import cn.zclabs.panova.modules.system.api.file.dto.FileRecordDTO;
import cn.zclabs.panova.modules.system.api.org.SysOrgAffiliationApi;
import cn.zclabs.panova.modules.system.api.recyclebin.dto.RecycleBinRestoreCheckDTO;
import cn.zclabs.panova.modules.system.api.recyclebin.spi.RecycleBinHandler;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

/**
 * 销售订单回收站处理器：恢复前校验所属组织、部门与单号唯一，恢复时还原逻辑删除标记，彻底删除时一并清理附件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Component
@RequiredArgsConstructor
public class SalesOrderRecycleBinHandler implements RecycleBinHandler {

    /**
     * 销售订单回收站业务类型编码
     */
    public static final String BIZ_TYPE = "sales.order";

    private final SalesOrderRepository salesOrderRepository;

    private final SysOrgAffiliationApi sysOrgAffiliationApi;
    private final SysFileApi sysFileApi;

    @Override
    public String bizType() {
        return BIZ_TYPE;
    }

    @Override
    public String labelI18nKey() {
        return "sales.recycle-bin.type.order";
    }

    @Override
    public WorkspaceType supportedWorkspace() {
        return WorkspaceType.TENANT;
    }

    @Override
    public String fieldPermissionResourceCode() {
        return SalesDataResources.ORDER;
    }

    @Override
    public String dataResourceCode() {
        return SalesDataResources.ORDER;
    }

    @Override
    public RecycleBinRestoreCheckDTO checkRestore(Long bizId) {
        // 1. 按 WRITE 数据权限范围查询已逻辑删除的订单，越权或已被清理时拒绝恢复
        SalesOrder deleted = DataScopeContextHolder.callWithWriteRules(() -> salesOrderRepository.findDeletedById(bizId));
        if (deleted == null) {
            return RecycleBinRestoreCheckDTO.reject("system.recycle-bin.restore.record-missing");
        }

        // 2. 校验订单所属组织和部门的归属关系仍然有效
        try {
            sysOrgAffiliationApi.assertDeptInOrg(deleted.getOrgId(), deleted.getDeptId());
        } catch (BizException ex) {
            return RecycleBinRestoreCheckDTO.reject("system.recycle-bin.restore.org-invalid");
        }

        // 3. 防御性校验同租户下是否存在同单据号的未删除订单
        boolean conflict = DataScopeContextHolder.callUnscoped(
            () -> salesOrderRepository.existsActiveBillNo(deleted.getBillNo(), bizId));
        if (conflict) {
            return RecycleBinRestoreCheckDTO.reject("system.recycle-bin.restore.unique-conflict", deleted.getBillNo());
        }

        return RecycleBinRestoreCheckDTO.ok();
    }

    @Override
    public void restore(Long bizId) {
        UserContext context = UserContextHolder.get();
        boolean restored = salesOrderRepository.restoreDeleted(
            bizId, Instant.now(), context.userId(), context.displayName());
        VersionChecks.assertUpdated(restored);
    }

    @Override
    public void purge(Long bizId) {
        // 1. 人工操作受 WRITE 数据权限约束，后台任务处于 UNSCOPED 上下文可直接清理目标租户行
        SalesOrder scopedDeleted = DataScopeContextHolder.callWithWriteRules(() -> salesOrderRepository.findDeletedById(bizId));
        if (scopedDeleted == null) {
            SalesOrder anyDeleted = DataScopeContextHolder.callUnscoped(() -> salesOrderRepository.findDeletedById(bizId));
            if (anyDeleted != null) {
                throw BizException.i18n("common.row.not-accessible");
            }
            return;
        }
        salesOrderRepository.purgeDeleted(bizId);

        // 2. 清理该订单关联的有效业务附件（逻辑删除后由文件对象清理任务回收底层对象）
        SysFileApi orderFiles = sysFileApi.module(SalesFileTypes.ORDER);
        List<FileRecordDTO> attachments = orderFiles.list(bizId);
        if (ObjectUtils.isNotEmpty(attachments)) {
            orderFiles.remove(attachments.stream().map(FileRecordDTO::id).toList());
        }
    }
}
