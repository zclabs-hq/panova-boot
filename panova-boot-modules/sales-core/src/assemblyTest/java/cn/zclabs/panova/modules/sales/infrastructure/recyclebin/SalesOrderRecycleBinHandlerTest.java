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

import cn.zclabs.panova.common.context.DataScopeContext;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.sales.domain.constants.SalesFileTypes;
import cn.zclabs.panova.modules.sales.domain.entity.SalesOrder;
import cn.zclabs.panova.modules.sales.domain.repository.SalesOrderRepository;
import cn.zclabs.panova.modules.system.api.file.SysFileApi;
import cn.zclabs.panova.modules.system.api.file.dto.FileRecordDTO;
import cn.zclabs.panova.modules.system.api.org.SysOrgAffiliationApi;
import cn.zclabs.panova.modules.system.api.recyclebin.dto.RecycleBinRestoreCheckDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 校验销售订单回收站处理器的恢复前校验、逻辑删除还原与彻底清理关联附件逻辑
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
class SalesOrderRecycleBinHandlerTest {

    /**
     * 销售订单仓储替身
     */
    private SalesOrderRepository salesOrderRepository;

    /**
     * 组织归属接口替身
     */
    private SysOrgAffiliationApi sysOrgAffiliationApi;

    /**
     * 文件接口替身
     */
    private SysFileApi sysFileApi;

    /**
     * 绑定订单业务类型的文件接口替身
     */
    private SysFileApi orderFileApi;

    /**
     * 待测处理器
     */
    private SalesOrderRecycleBinHandler handler;

    @BeforeEach
    void setUp() {
        salesOrderRepository = mock(SalesOrderRepository.class);
        sysOrgAffiliationApi = mock(SysOrgAffiliationApi.class);
        sysFileApi = mock(SysFileApi.class);
        orderFileApi = mock(SysFileApi.class);
        when(sysFileApi.module(SalesFileTypes.ORDER)).thenReturn(orderFileApi);

        handler = new SalesOrderRecycleBinHandler(salesOrderRepository, sysOrgAffiliationApi, sysFileApi);
        DataScopeContextHolder.set(DataScopeContext.scoped());
        WorkspaceTestSupport.bindUser(UserContext.builder()
            .userId(10L)
            .account("sales")
            .realName("销售管理员")
            .timeZone("Asia/Shanghai")
            .build());
        WorkspaceTestSupport.enter(2L);
    }

    @AfterEach
    void tearDown() {
        DataScopeContextHolder.clear();
        UserContextHolder.clear();
    }

    @Test
    void checkRestoreRejectsWhenOrgInvalidOrBillNoConflicts() {
        SalesOrder deleted = deletedOrder(1001L, "SO202612060001");
        when(salesOrderRepository.findDeletedById(1001L)).thenReturn(deleted);

        doThrow(BizException.i18n("system.org.enabled.required")).when(sysOrgAffiliationApi).assertDeptInOrg(1L, 2L);
        RecycleBinRestoreCheckDTO orgInvalid = handler.checkRestore(1001L);
        assertThat(orgInvalid.restorable()).isFalse();
        assertThat(orgInvalid.messageKey()).isEqualTo("system.recycle-bin.restore.org-invalid");

        SysOrgAffiliationApi healthyOrgApi = mock(SysOrgAffiliationApi.class);
        SalesOrderRecycleBinHandler conflictHandler = new SalesOrderRecycleBinHandler(
            salesOrderRepository, healthyOrgApi, sysFileApi);
        when(salesOrderRepository.existsActiveBillNo("SO202612060001", 1001L)).thenReturn(true);

        RecycleBinRestoreCheckDTO conflict = conflictHandler.checkRestore(1001L);
        assertThat(conflict.restorable()).isFalse();
        assertThat(conflict.messageKey()).isEqualTo("system.recycle-bin.restore.unique-conflict");
        assertThat(conflict.messageArgs()).containsExactly("SO202612060001");
    }

    @Test
    void checkRestoreAndRestoreSucceedForValidDeletedOrder() {
        SalesOrder deleted = deletedOrder(1002L, "SO202612060002");
        when(salesOrderRepository.findDeletedById(1002L)).thenReturn(deleted);
        when(salesOrderRepository.existsActiveBillNo("SO202612060002", 1002L)).thenReturn(false);
        when(salesOrderRepository.restoreDeleted(eq(1002L), any(), eq(10L), eq("销售管理员"))).thenReturn(true);

        assertThat(handler.checkRestore(1002L).restorable()).isTrue();
        handler.restore(1002L);
        verify(salesOrderRepository).restoreDeleted(eq(1002L), any(), eq(10L), eq("销售管理员"));
    }

    @Test
    void restoreThrowsConcurrentUpdateWhenNoRowAffected() {
        when(salesOrderRepository.restoreDeleted(eq(1003L), any(), eq(10L), eq("销售管理员"))).thenReturn(false);

        assertThatThrownBy(() -> handler.restore(1003L))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getCode())
            .isEqualTo(ResultCode.CONCURRENT_UPDATE.getCode());
    }

    @Test
    void purgeDeletesOrderRowAndRemovesLinkedAttachments() {
        SalesOrder deleted = deletedOrder(1004L, "SO202612060004");
        when(salesOrderRepository.findDeletedById(1004L)).thenReturn(deleted);
        when(salesOrderRepository.purgeDeleted(1004L)).thenReturn(true);
        FileRecordDTO attachment = mock(FileRecordDTO.class);
        when(attachment.id()).thenReturn(9001L);
        when(orderFileApi.list(1004L)).thenReturn(List.of(attachment));

        handler.purge(1004L);

        verify(salesOrderRepository).purgeDeleted(1004L);
        verify(orderFileApi).remove(List.of(9001L));
    }

    @Test
    void purgeSkipsAttachmentsWhenDeletedOrderIsAbsent() {
        when(salesOrderRepository.findDeletedById(1005L)).thenReturn(null);

        handler.purge(1005L);

        verify(salesOrderRepository, never()).purgeDeleted(1005L);
        verifyNoInteractions(orderFileApi);
    }

    @Test
    void purgeRejectsOutOfScopeOrderWithoutDeletingAttachments() {
        SalesOrder outOfScope = deletedOrder(1006L, "SO202612060006");
        when(salesOrderRepository.findDeletedById(1006L)).thenAnswer(_ ->
            DataScopeContextHolder.get().isWriteScoped() ? null : outOfScope);

        assertThatThrownBy(() -> handler.purge(1006L))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getMessageKey())
            .isEqualTo("common.row.not-accessible");
        verify(salesOrderRepository, never()).purgeDeleted(1006L);
        verifyNoInteractions(orderFileApi);
    }

    private static SalesOrder deletedOrder(Long id, String billNo) {
        SalesOrder order = new SalesOrder();
        order.setId(id);
        order.setBillNo(billNo);
        order.setOrgId(1L);
        order.setDeptId(2L);
        return order;
    }
}
