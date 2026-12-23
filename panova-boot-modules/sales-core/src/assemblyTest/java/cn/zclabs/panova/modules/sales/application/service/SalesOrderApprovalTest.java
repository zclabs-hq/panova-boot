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

package cn.zclabs.panova.modules.sales.application.service;

import cn.zclabs.panova.modules.system.api.approval.SysApprovalApi;

import cn.zclabs.panova.common.context.DataScopeContext;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.dto.IdVersionDTO;
import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionRegistry;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionWriteGuard;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.LogDispatcher;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.log.OperationLogTestSupport;
import cn.zclabs.panova.modules.sales.api.enums.SalesOrderStatus;
import cn.zclabs.panova.modules.sales.application.assembler.SalesOrderAssembler;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderApprovalSubmitDTO;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderUpdateDTO;
import cn.zclabs.panova.modules.sales.controller.vo.order.SalesOrderApprovalPreparationVO;
import cn.zclabs.panova.modules.sales.controller.vo.order.SalesOrderVO;
import cn.zclabs.panova.modules.sales.domain.constants.SalesFileTypes;
import cn.zclabs.panova.modules.sales.domain.entity.SalesOrder;
import cn.zclabs.panova.modules.sales.domain.repository.SalesOrderRepository;
import cn.zclabs.panova.modules.system.api.coderule.SysCodeRuleApi;
import cn.zclabs.panova.modules.system.api.customfield.SysCustomFieldApi;
import cn.zclabs.panova.modules.system.api.file.SysFileApi;
import cn.zclabs.panova.modules.system.api.org.SysOrgAffiliationApi;
import cn.zclabs.panova.modules.system.api.recyclebin.SysRecycleBinApi;
import cn.zclabs.panova.plugins.log.storage.api.dto.OperationLogEventDTO;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 销售订单接入审批：提交审批及其结果、接收审批结果、加载单据，以及待审核和已审核时的编辑删除锁定
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-10-31
 */
@ExtendWith(MockitoExtension.class)
class SalesOrderApprovalTest {

    /**
     * 订单 ID
     */
    private static final Long ORDER_ID = 100L;

    /**
     * 构造提交审批请求（无发起人选人）
     *
     * @param version 乐观锁版本号
     * @return {@link SalesOrderApprovalSubmitDTO} 提交审批请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private static SalesOrderApprovalSubmitDTO submitRequest(Integer version) {
        SalesOrderApprovalSubmitDTO dto = new SalesOrderApprovalSubmitDTO();
        dto.setVersion(version);
        return dto;
    }

    @Mock
    private SalesOrderRepository salesOrderRepository;

    @Mock
    private SalesOrderAssembler salesOrderAssembler;

    @Mock
    private SysOrgAffiliationApi sysOrgAffiliationApi;

    @Mock
    private SysCodeRuleApi sysCodeRuleApi;

    @Mock
    private SysCustomFieldApi sysCustomFieldApi;

    /**
     * 接收操作日志的分发器，测试从中读取写入的日志
     */
    private final LogDispatcher logDispatcher = mock(LogDispatcher.class);

    @Spy
    private OperationLogRecorder operationLog = OperationLogTestSupport.recorder(logDispatcher);

    @Spy
    private FieldPermissionWriteGuard fieldPermissionWriteGuard =
        new FieldPermissionWriteGuard(FieldPermissionAuthorizer.ALLOW_ALL, new FieldPermissionRegistry(List.of()));

    @Spy
    private FieldPermissionAuthorizer fieldPermissionAuthorizer = new AllowAllAuthorizer();

    @Mock
    private SysFileApi sysFileApi;

    @Mock
    private SysRecycleBinApi sysRecycleBinApi;

    @Mock
    private SysApprovalApi flowApprovalApi;

    @Mock
    private ObjectProvider<SysApprovalApi> flowApprovalApiProvider;

    @InjectMocks
    private SalesOrderService salesOrderService;

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        source.setDefaultEncoding("UTF-8");
        new I18nUtils(source);
        DataScopeContextHolder.set(DataScopeContext.scoped());
        lenient().when(flowApprovalApiProvider.getIfAvailable()).thenAnswer(_ -> flowApprovalApi);
    }

    @AfterEach
    void tearDown() {
        DataScopeContextHolder.clear();
    }

    @Test
    void submitClaimsPendingBeforeStartingFlow() {
        stubOrder(SalesOrderStatus.DRAFT);
        when(flowApprovalApi.submit(any())).thenReturn(SysApprovalApi.Result.STARTED);
        when(salesOrderRepository.updateStatus(ORDER_ID, SalesOrderStatus.EDITABLE, SalesOrderStatus.PENDING, 0))
            .thenReturn(true);

        assertThat(salesOrderService.submitApproval(ORDER_ID, submitRequest(0)))
            .isEqualTo(SysApprovalApi.Result.STARTED);

        // 先按预期版本条件推进为待审核，再调用审批引擎
        InOrder order = inOrder(salesOrderRepository, flowApprovalApi);
        ArgumentCaptor<SysApprovalApi.Command> captor = ArgumentCaptor.forClass(SysApprovalApi.Command.class);
        order.verify(salesOrderRepository).findById(ORDER_ID);
        order.verify(salesOrderRepository).updateStatus(ORDER_ID, SalesOrderStatus.EDITABLE, SalesOrderStatus.PENDING, 0);
        order.verify(flowApprovalApi).submit(captor.capture());
        verify(salesOrderRepository, times(1)).updateStatus(anyLong(), any(), any(), any());
        SysApprovalApi.Command command = captor.getValue();
        assertThat(command.matter()).isEqualTo("sales.order.confirm");
        assertThat(command.businessId()).isEqualTo(ORDER_ID);
        assertThat(command.billNo()).isEqualTo("SO-1");
        assertThat(command.orgId()).isEqualTo(10L);
        assertThat(command.deptId()).isEqualTo(20L);
        assertThat(command.variables())
            .containsExactlyInAnyOrderEntriesOf(Map.of("amount", new BigDecimal("12800.00"), "billType", "STANDARD"));
        List<OperationLogEventDTO> events = OperationLogTestSupport.dispatched(logDispatcher);
        assertThat(events).hasSize(1);
        assertThat(events.getFirst().bizNo()).isEqualTo("SO-1");
    }

    @Test
    void rejectedOrderCanBeSubmittedAgain() {
        stubOrder(SalesOrderStatus.REJECTED);
        when(flowApprovalApi.submit(any())).thenReturn(SysApprovalApi.Result.STARTED);
        when(salesOrderRepository.updateStatus(ORDER_ID, SalesOrderStatus.EDITABLE, SalesOrderStatus.PENDING, 0))
            .thenReturn(true);

        salesOrderService.submitApproval(ORDER_ID, submitRequest(0));

        verify(flowApprovalApi).submit(any());
    }

    @Test
    void fullyAutoApprovedSubmitEndsApproved() {
        stubOrder(SalesOrderStatus.DRAFT);
        when(flowApprovalApi.submit(any())).thenReturn(SysApprovalApi.Result.AUTO_APPROVED);
        when(salesOrderRepository.updateStatus(ORDER_ID, SalesOrderStatus.EDITABLE, SalesOrderStatus.PENDING, 0))
            .thenReturn(true);
        when(salesOrderRepository.updateStatus(ORDER_ID, SalesOrderStatus.IN_APPROVAL, SalesOrderStatus.APPROVED, 1))
            .thenReturn(true);

        assertThat(salesOrderService.submitApproval(ORDER_ID, submitRequest(0)))
            .isEqualTo(SysApprovalApi.Result.AUTO_APPROVED);

        InOrder order = inOrder(salesOrderRepository, flowApprovalApi);
        order.verify(salesOrderRepository).updateStatus(ORDER_ID, SalesOrderStatus.EDITABLE, SalesOrderStatus.PENDING, 0);
        order.verify(flowApprovalApi).submit(any());
        order.verify(salesOrderRepository).updateStatus(ORDER_ID, SalesOrderStatus.IN_APPROVAL, SalesOrderStatus.APPROVED, 1);
        assertThat(OperationLogTestSupport.dispatched(logDispatcher).getFirst().content()).doesNotContain("无需审批");
    }

    @Test
    void submitWithoutAvailableFlowApprovesTheOrderAndLogsTheReason() {
        stubOrder(SalesOrderStatus.DRAFT);
        when(flowApprovalApi.submit(any())).thenReturn(SysApprovalApi.Result.NO_FLOW);
        when(salesOrderRepository.updateStatus(ORDER_ID, SalesOrderStatus.EDITABLE, SalesOrderStatus.PENDING, 0))
            .thenReturn(true);
        when(salesOrderRepository.updateStatus(ORDER_ID, SalesOrderStatus.IN_APPROVAL, SalesOrderStatus.APPROVED, 1))
            .thenReturn(true);

        assertThat(salesOrderService.submitApproval(ORDER_ID, submitRequest(0)))
            .isEqualTo(SysApprovalApi.Result.NO_FLOW);

        InOrder order = inOrder(salesOrderRepository, flowApprovalApi);
        order.verify(salesOrderRepository).updateStatus(ORDER_ID, SalesOrderStatus.EDITABLE, SalesOrderStatus.PENDING, 0);
        order.verify(flowApprovalApi).submit(any());
        order.verify(salesOrderRepository).updateStatus(ORDER_ID, SalesOrderStatus.IN_APPROVAL, SalesOrderStatus.APPROVED, 1);
        List<OperationLogEventDTO> events = OperationLogTestSupport.dispatched(logDispatcher);
        assertThat(events).hasSize(1);
        assertThat(events.getFirst().content()).contains("无需审批");
    }

    @Test
    void submitIsRejectedForLockedOrMissingOrders() {
        for (SalesOrderStatus status : List.of(SalesOrderStatus.PENDING, SalesOrderStatus.APPROVED)) {
            stubOrder(status);
            assertBizKey(() -> salesOrderService.submitApproval(ORDER_ID, submitRequest(0)), "sales.order.status.locked");
        }
        doReturn(null).when(salesOrderRepository).findById(ORDER_ID);
        assertBizKey(() -> salesOrderService.submitApproval(ORDER_ID, submitRequest(0)), "common.row.not-accessible");

        verify(flowApprovalApi, never()).submit(any());
    }

    @Test
    void submitStopsWithoutCallingEngineWhenClaimFailsConcurrently() {
        stubOrder(SalesOrderStatus.DRAFT);
        when(salesOrderRepository.updateStatus(ORDER_ID, SalesOrderStatus.EDITABLE, SalesOrderStatus.PENDING, 0))
            .thenReturn(false);

        BizException ex = catchThrowableOfType(BizException.class,
            () -> salesOrderService.submitApproval(ORDER_ID, submitRequest(0)));

        assertThat(ex.getResultCode()).isEqualTo(ResultCode.CONCURRENT_UPDATE);
        verify(flowApprovalApi, never()).submit(any());
        assertThat(OperationLogTestSupport.dispatched(logDispatcher)).isEmpty();
    }

    @Test
    void submitRejectsMissingNegativeOrStaleVersionBeforeCallingEngine() {
        SalesOrder fresh = order(SalesOrderStatus.DRAFT);
        fresh.setVersion(2);
        stubRead(fresh);

        assertThatThrownBy(() -> salesOrderService.submitApproval(ORDER_ID, submitRequest(null)))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> assertThat(((BizException) ex).getResultCode()).isEqualTo(ResultCode.BAD_REQUEST));
        assertThatThrownBy(() -> salesOrderService.submitApproval(ORDER_ID, submitRequest(-1)))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> assertThat(((BizException) ex).getResultCode()).isEqualTo(ResultCode.BAD_REQUEST));

        BizException stale = catchThrowableOfType(BizException.class,
            () -> salesOrderService.submitApproval(ORDER_ID, submitRequest(1)));
        assertThat(stale.getResultCode()).isEqualTo(ResultCode.CONCURRENT_UPDATE);
        verify(flowApprovalApi, never()).submit(any());
    }

    @Test
    void requiredApprovalRejectionPropagatesWithoutLog() {
        stubOrder(SalesOrderStatus.DRAFT);
        when(salesOrderRepository.updateStatus(ORDER_ID, SalesOrderStatus.EDITABLE, SalesOrderStatus.PENDING, 0))
            .thenReturn(true);
        BizException rejection = BizException.i18n("sales.order.approval.unavailable");
        doAnswer(_ -> {
            throw rejection;
        }).when(flowApprovalApi).submit(any());

        assertThatThrownBy(() -> salesOrderService.submitApproval(ORDER_ID, submitRequest(0))).isSameAs(rejection);

        verify(salesOrderRepository, never()).updateStatus(ORDER_ID, SalesOrderStatus.IN_APPROVAL, SalesOrderStatus.APPROVED, 1);
        assertThat(OperationLogTestSupport.dispatched(logDispatcher)).isEmpty();
    }

    @Test
    void engineFailureOnSubmitPropagatesWithoutLog() {
        stubOrder(SalesOrderStatus.DRAFT);
        when(salesOrderRepository.updateStatus(ORDER_ID, SalesOrderStatus.EDITABLE, SalesOrderStatus.PENDING, 0))
            .thenReturn(true);
        BizException failure = BizException.i18n("sales.order.approval.unavailable");
        doAnswer(_ -> {
            throw failure;
        }).when(flowApprovalApi).submit(any());

        assertThatThrownBy(() -> salesOrderService.submitApproval(ORDER_ID, submitRequest(0))).isSameAs(failure);

        verify(salesOrderRepository, never()).updateStatus(ORDER_ID, SalesOrderStatus.IN_APPROVAL, SalesOrderStatus.APPROVED, 1);
        assertThat(OperationLogTestSupport.dispatched(logDispatcher)).isEmpty();
    }

    @Test
    void approvalResultsMoveOnlyFromPending() {
        salesOrderService.confirmApproval(new SysApprovalApi.Event(ORDER_ID, SysApprovalApi.Status.APPROVED));
        salesOrderService.confirmApproval(new SysApprovalApi.Event(ORDER_ID, SysApprovalApi.Status.REJECTED));
        salesOrderService.confirmApproval(new SysApprovalApi.Event(ORDER_ID, SysApprovalApi.Status.TERMINATED));
        salesOrderService.confirmApproval(new SysApprovalApi.Event(ORDER_ID, SysApprovalApi.Status.BACK_TO_INITIATOR));

        InOrder order = inOrder(salesOrderRepository);
        order.verify(salesOrderRepository).updateStatus(ORDER_ID, SalesOrderStatus.IN_APPROVAL, SalesOrderStatus.APPROVED);
        order.verify(salesOrderRepository, times(2))
            .updateStatus(ORDER_ID, SalesOrderStatus.IN_APPROVAL, SalesOrderStatus.REJECTED);
        order.verify(salesOrderRepository).updateStatus(ORDER_ID, SalesOrderStatus.IN_APPROVAL, SalesOrderStatus.DRAFT);
    }

    @Test
    void inProgressResultLeavesTheOrderUnchanged() {
        salesOrderService.confirmApproval(new SysApprovalApi.Event(ORDER_ID, SysApprovalApi.Status.IN_PROGRESS));

        verify(salesOrderRepository, never()).updateStatus(anyLong(), any(), any());
    }

    @Test
    void documentLoaderFillsOrgAndDeptNames() {
        SalesOrderVO vo = SalesOrderVO.builder().id(ORDER_ID).orgId(10L).deptId(20L).build();
        when(salesOrderRepository.findVOById(ORDER_ID)).thenReturn(vo);
        when(sysOrgAffiliationApi.mapOrgNames(List.of(10L))).thenReturn(Map.of(10L, "华东公司"));
        when(sysOrgAffiliationApi.mapDeptNames(List.of(20L))).thenReturn(Map.of(20L, "销售一部"));

        SalesOrderVO loaded = salesOrderService.loadApprovalDocument(ORDER_ID);

        assertThat(loaded).isSameAs(vo);
        assertThat(loaded.getOrgName()).isEqualTo("华东公司");
        assertThat(loaded.getDeptName()).isEqualTo("销售一部");
    }

    @Test
    void preparationReadsTheOrderOnceForSummaryAndPreview() {
        // 摘要和试算取自同一次 WRITE 范围读取，不再另按 READ 范围读详情
        SalesOrder order = order(SalesOrderStatus.DRAFT);
        doAnswer(_ -> {
            assertThat(DataScopeContextHolder.get().isWriteScoped()).isTrue();
            return order;
        }).when(salesOrderRepository).findById(ORDER_ID);
        SalesOrderVO vo = SalesOrderVO.builder().id(ORDER_ID).orgId(10L).deptId(20L).amount(order.getAmount()).build();
        when(salesOrderAssembler.toVO(order)).thenReturn(vo);
        when(sysOrgAffiliationApi.mapOrgNames(List.of(10L))).thenReturn(Map.of(10L, "华东公司"));
        when(sysOrgAffiliationApi.mapDeptNames(List.of(20L))).thenReturn(Map.of(20L, "销售一部"));
        Object preview = new Object();
        ArgumentCaptor<SysApprovalApi.Command> captor = ArgumentCaptor.forClass(SysApprovalApi.Command.class);
        when(flowApprovalApi.preview(captor.capture())).thenReturn(preview);

        SalesOrderApprovalPreparationVO prepared = salesOrderService.getApprovalPreparation(ORDER_ID);

        assertThat(prepared.document()).isSameAs(vo);
        assertThat(prepared.document().getOrgName()).isEqualTo("华东公司");
        assertThat(prepared.document().getDeptName()).isEqualTo("销售一部");
        assertThat(prepared.preview()).isSameAs(preview);
        assertThat(captor.getValue().variables()).containsEntry("amount", new BigDecimal("12800.00"));
        verify(salesOrderRepository, times(1)).findById(ORDER_ID);
        verify(salesOrderRepository, never()).findVOById(any());
    }

    @Test
    void preparationRejectsLockedOrdersWithoutPreview() {
        doReturn(order(SalesOrderStatus.PENDING)).when(salesOrderRepository).findById(ORDER_ID);

        assertBizKey(() -> salesOrderService.getApprovalPreparation(ORDER_ID), "sales.order.status.locked");

        verify(flowApprovalApi, never()).preview(any());
    }

    @Test
    void submitReadsTheOrderInWriteScopeAndUsesItsAmount() {
        SalesOrder latest = order(SalesOrderStatus.DRAFT);
        latest.setAmount(new BigDecimal("100000.00"));
        stubRead(latest);
        when(flowApprovalApi.submit(any())).thenReturn(SysApprovalApi.Result.STARTED);
        when(salesOrderRepository.updateStatus(ORDER_ID, SalesOrderStatus.EDITABLE, SalesOrderStatus.PENDING, 0))
            .thenReturn(true);

        salesOrderService.submitApproval(ORDER_ID, submitRequest(0));

        InOrder order = inOrder(salesOrderRepository, flowApprovalApi);
        ArgumentCaptor<SysApprovalApi.Command> captor = ArgumentCaptor.forClass(SysApprovalApi.Command.class);
        order.verify(salesOrderRepository).findById(ORDER_ID);
        order.verify(salesOrderRepository).updateStatus(ORDER_ID, SalesOrderStatus.EDITABLE, SalesOrderStatus.PENDING, 0);
        order.verify(flowApprovalApi).submit(captor.capture());
        assertThat(captor.getValue().variables()).containsEntry("amount", new BigDecimal("100000.00"));
    }

    @Test
    void editAfterACommittedSubmitIsRejected() {
        stubOrder(SalesOrderStatus.PENDING);
        SalesOrderUpdateDTO dto = new SalesOrderUpdateDTO();
        dto.setId(ORDER_ID);
        dto.setVersion(0);

        assertBizKey(() -> salesOrderService.update(dto), "sales.order.status.locked");

        verify(salesOrderRepository, never()).updateEditable(any(), any());
    }

    @Test
    void submitAfterADeleteFindsNothingToSubmit() {
        doReturn(null).when(salesOrderRepository).findById(ORDER_ID);

        assertBizKey(() -> salesOrderService.submitApproval(ORDER_ID, submitRequest(0)), "common.row.not-accessible");

        verify(flowApprovalApi, never()).submit(any());
        verify(salesOrderRepository, never()).updateStatus(anyLong(), any(), any(), any());
    }

    @Test
    void deleteAfterAFirstSubmitOrDirectApprovalIsRejected() {
        for (SalesOrderStatus status : List.of(SalesOrderStatus.PENDING, SalesOrderStatus.APPROVED)) {
            when(salesOrderRepository.findByIds(List.of(ORDER_ID))).thenReturn(List.of(order(status)));

            assertBizKey(() -> salesOrderService.removeWithVersions(List.of(new IdVersionDTO(ORDER_ID, 0))),
                "sales.order.status.locked");
        }

        verify(flowApprovalApi, never()).cancel(any(), any());
        verify(salesOrderRepository, never()).removeEditable(anyLong(), any());
    }

    @Test
    void deleteStopsWhenAnyOrderIsMissingOrOutOfScope() {
        when(salesOrderRepository.findByIds(List.of(ORDER_ID, 101L))).thenReturn(List.of(order(SalesOrderStatus.DRAFT)));

        assertBizKey(() -> salesOrderService.removeWithVersions(List.of(
            new IdVersionDTO(101L, 0), new IdVersionDTO(ORDER_ID, 0))), "common.row.not-accessible");

        verify(flowApprovalApi, never()).cancel(any(), any());
        verify(salesOrderRepository, never()).removeEditable(anyLong(), any());
    }

    @Test
    void documentLoaderReturnsNullForADeletedOrder() {
        assertThat(salesOrderService.loadApprovalDocument(ORDER_ID)).isNull();
        verify(sysOrgAffiliationApi, never()).mapOrgNames(any());
    }

    @Test
    void pendingAndApprovedOrdersCannotBeEdited() {
        for (SalesOrderStatus status : List.of(SalesOrderStatus.PENDING, SalesOrderStatus.APPROVED)) {
            stubOrder(status);
            SalesOrderUpdateDTO dto = new SalesOrderUpdateDTO();
            dto.setId(ORDER_ID);
            dto.setVersion(0);

            assertBizKey(() -> salesOrderService.update(dto), "sales.order.status.locked");
        }

        verify(salesOrderRepository, never()).updateEditable(any(), any());
    }

    @Test
    void pendingAndApprovedOrdersCannotBeDeleted() {
        for (SalesOrderStatus status : List.of(SalesOrderStatus.PENDING, SalesOrderStatus.APPROVED)) {
            SalesOrder draft = order(SalesOrderStatus.DRAFT);
            SalesOrder locked = order(status);
            locked.setId(101L);
            when(salesOrderRepository.findByIds(List.of(ORDER_ID, 101L))).thenReturn(List.of(draft, locked));

            assertBizKey(() -> salesOrderService.removeWithVersions(List.of(
                new IdVersionDTO(ORDER_ID, 0), new IdVersionDTO(101L, 0))), "sales.order.status.locked");
        }

        verify(flowApprovalApi, never()).cancel(any(), any());
        verify(salesOrderRepository, never()).removeEditable(anyLong(), any());
    }

    @Test
    void deleteRejectsDuplicateIdsAndConditionallyDeletesAscendingBeforeCanceling() {
        assertThatThrownBy(() -> salesOrderService.removeWithVersions(List.of(
            new IdVersionDTO(101L, 0), new IdVersionDTO(101L, 0))))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> {
                BizException biz = (BizException) ex;
                assertThat(biz.getResultCode()).isEqualTo(ResultCode.BAD_REQUEST);
                assertThat(biz.getMessageKey()).isEqualTo("common.id.duplicate");
            });

        SysFileApi orderFiles = mock(SysFileApi.class);
        when(sysFileApi.module(SalesFileTypes.ORDER)).thenReturn(orderFiles);
        SalesOrder draft = order(SalesOrderStatus.DRAFT);
        SalesOrder rejected = order(SalesOrderStatus.REJECTED);
        rejected.setId(101L);
        when(salesOrderRepository.findByIds(List.of(ORDER_ID, 101L))).thenAnswer(_ -> {
            assertThat(DataScopeContextHolder.get().isWriteScoped()).isTrue();
            return List.of(draft, rejected);
        });
        when(salesOrderRepository.removeEditable(ORDER_ID, 0)).thenReturn(true);
        when(salesOrderRepository.removeEditable(101L, 0)).thenReturn(true);

        salesOrderService.removeWithVersions(List.of(new IdVersionDTO(101L, 0), new IdVersionDTO(ORDER_ID, 0)));

        InOrder order = inOrder(flowApprovalApi, salesOrderRepository);
        order.verify(salesOrderRepository).findByIds(List.of(ORDER_ID, 101L));
        order.verify(salesOrderRepository).removeEditable(ORDER_ID, 0);
        order.verify(salesOrderRepository).removeEditable(101L, 0);
        order.verify(flowApprovalApi).cancel("sales.order.confirm", ORDER_ID);
        order.verify(flowApprovalApi).cancel("sales.order.confirm", 101L);
    }

    @Test
    void deleteStopsWhenTheFlowCannotBeCancelled() {
        when(salesOrderRepository.findByIds(List.of(ORDER_ID))).thenReturn(List.of(order(SalesOrderStatus.DRAFT)));
        when(salesOrderRepository.removeEditable(ORDER_ID, 0)).thenReturn(true);
        BizException failure = BizException.i18n("sales.order.approval.unavailable");
        doAnswer(_ -> {
            throw failure;
        }).when(flowApprovalApi).cancel("sales.order.confirm", ORDER_ID);

        assertThatThrownBy(() -> salesOrderService.removeWithVersions(List.of(new IdVersionDTO(ORDER_ID, 0))))
            .isSameAs(failure);
    }

    /**
     * 按 WRITE 范围查询时返回指定状态的订单
     *
     * @param status 订单状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-31
     */
    private void stubOrder(SalesOrderStatus status) {
        stubRead(order(status));
    }

    /**
     * 按 WRITE 范围查询订单 100 时返回指定订单
     *
     * @param order 读取到的订单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-31
     */
    private void stubRead(SalesOrder order) {
        doAnswer(_ -> {
            assertThat(DataScopeContextHolder.get().isWriteScoped()).isTrue();
            return order;
        }).when(salesOrderRepository).findById(ORDER_ID);
    }

    /**
     * 订单 100，归属组织 10、部门 20，金额 12800.00，标准单
     *
     * @param status 订单状态
     * @return {@link SalesOrder} 订单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-31
     */
    private static SalesOrder order(SalesOrderStatus status) {
        SalesOrder order = new SalesOrder();
        order.setId(ORDER_ID);
        order.setBillNo("SO-1");
        order.setOrgId(10L);
        order.setDeptId(20L);
        order.setAmount(new BigDecimal("12800.00"));
        order.setBillType("STANDARD");
        order.setStatus(status);
        order.setVersion(0);
        return order;
    }

    /**
     * 确认调用被拒绝且提示键符合预期
     *
     * @param action 调用
     * @param key    提示键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-31
     */
    private static void assertBizKey(ThrowingCallable action, String key) {
        assertThatThrownBy(action).isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getMessageKey()).isEqualTo(key);
    }

    /**
     * 放行全部受控字段的测试替身（避免 Mockito 对 Lambda 类无法创建 Spy）
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static class AllowAllAuthorizer implements FieldPermissionAuthorizer {

        @Override
        public Map<String, FieldPermissionLevel> getResourceLevels(String resourceCode) {
            return Map.of();
        }
    }
}
