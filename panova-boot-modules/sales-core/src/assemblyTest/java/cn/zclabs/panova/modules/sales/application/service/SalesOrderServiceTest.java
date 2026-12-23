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
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.dto.IdVersionDTO;
import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import cn.zclabs.panova.common.enums.OperationType;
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
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderCreateDTO;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderUpdateDTO;
import cn.zclabs.panova.modules.sales.domain.constants.SalesDataResources;
import cn.zclabs.panova.modules.sales.domain.constants.SalesFileTypes;
import cn.zclabs.panova.modules.sales.domain.entity.SalesOrder;
import cn.zclabs.panova.modules.sales.domain.repository.SalesOrderRepository;
import cn.zclabs.panova.modules.system.api.coderule.CodeRules;
import cn.zclabs.panova.modules.system.api.coderule.CodeVariables;
import cn.zclabs.panova.modules.system.api.coderule.SysCodeRuleApi;
import cn.zclabs.panova.modules.system.api.customfield.SysCustomFieldApi;
import cn.zclabs.panova.modules.system.api.file.SysFileApi;
import cn.zclabs.panova.modules.system.api.org.SysOrgAffiliationApi;
import cn.zclabs.panova.modules.system.api.recyclebin.SysRecycleBinApi;
import cn.zclabs.panova.plugins.log.storage.api.dto.OperationLogEventDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 销售订单写入、取号与操作日志类型测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-06
 */
@ExtendWith(MockitoExtension.class)
class SalesOrderServiceTest {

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
    private final OperationLogRecorder operationLog = OperationLogTestSupport.recorder(logDispatcher);

    @Spy
    private final FieldPermissionWriteGuard fieldPermissionWriteGuard =
        new FieldPermissionWriteGuard(FieldPermissionAuthorizer.ALLOW_ALL, new FieldPermissionRegistry(List.of()));

    @Spy
    private final FieldPermissionAuthorizer fieldPermissionAuthorizer = new AllowAllAuthorizer();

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
    }

    @AfterEach
    void tearDown() {
        DataScopeContextHolder.clear();
        UserContextHolder.clear();
    }

    @Test
    void removeNotifiesFileModuleWithTheOrderType() {
        SysFileApi orderFiles = mock(SysFileApi.class);
        when(sysFileApi.module(SalesFileTypes.ORDER)).thenReturn(orderFiles);
        SalesOrder second = currentOrder();
        second.setId(2L);
        SalesOrder first = currentOrder();
        first.setId(1L);
        when(salesOrderRepository.findByIds(List.of(1L, 2L))).thenReturn(List.of(first, second));
        when(salesOrderRepository.removeEditable(1L, 0)).thenReturn(true);
        when(salesOrderRepository.removeEditable(2L, 0)).thenReturn(true);

        salesOrderService.removeWithVersions(List.of(new IdVersionDTO(1L, 0), new IdVersionDTO(2L, 0)));

        verify(salesOrderRepository).removeEditable(1L, 0);
        verify(salesOrderRepository).removeEditable(2L, 0);
        verify(orderFiles).onBusinessRemoved(List.of(1L, 2L));
    }

    @Test
    void removeRejectsLegacyUnversionedCall() {
        BizException ex = assertThrows(BizException.class, () -> salesOrderService.remove(List.of(1L)));
        assertEquals(ResultCode.BAD_REQUEST, ex.getResultCode());
        assertEquals("common.version.required", ex.getMessageKey());
    }

    @Test
    void removeRecordsOneDeleteOperationPerConditionallyDeletedOrder() {
        SysFileApi orderFiles = mock(SysFileApi.class);
        when(sysFileApi.module(SalesFileTypes.ORDER)).thenReturn(orderFiles);
        SalesOrder first = currentOrder();
        first.setBillNo("SO-1");
        SalesOrder second = currentOrder();
        second.setId(101L);
        second.setBillNo("SO-2");
        when(salesOrderRepository.findByIds(List.of(100L, 101L))).thenAnswer(_ -> {
            assertTrue(DataScopeContextHolder.get().isWriteScoped());
            return List.of(first, second);
        });
        when(salesOrderRepository.removeEditable(100L, 0)).thenReturn(true);
        when(salesOrderRepository.removeEditable(101L, 0)).thenReturn(true);

        salesOrderService.removeWithVersions(List.of(new IdVersionDTO(100L, 0), new IdVersionDTO(101L, 0)));

        verify(salesOrderRepository).removeEditable(100L, 0);
        verify(salesOrderRepository).removeEditable(101L, 0);
        List<OperationLogEventDTO> events = OperationLogTestSupport.dispatched(logDispatcher);
        assertEquals(List.of("100", "101"), events.stream().map(OperationLogEventDTO::bizId).toList());
        assertEquals(List.of("SO-1", "SO-2"), events.stream().map(OperationLogEventDTO::bizNo).toList());
        assertTrue(events.stream().allMatch(event -> event.operationType() == OperationType.DELETE
            && "删除销售订单".equals(event.content())));
    }

    @Test
    void createGeneratesBillNumberFromTheCodeRuleThenSaves() {
        SalesOrderCreateDTO dto = createRequest();
        SalesOrder order = currentOrder();
        when(salesOrderAssembler.toCreateEntity(dto)).thenReturn(order);
        when(sysCodeRuleApi.next(CodeRules.SALES_ORDER, Map.of(CodeVariables.BILL_TYPE, "STANDARD")))
            .thenReturn("SO202610110001");

        assertEquals(100L, salesOrderService.create(dto));

        assertEquals("SO202610110001", order.getBillNo());
        verify(sysOrgAffiliationApi).assertDeptInOrg(10L, 20L);
        verify(salesOrderRepository).save(order);
        assertSingleLog(OperationType.CREATE, "SO202610110001", "创建销售订单");
    }

    @Test
    void batchSavesImportedOrdersWithAffiliationLeftForInsertFill() {
        var dto = SalesOrderCreateDTO.builder().billType("STANDARD").build();
        var order = new SalesOrder();
        order.setId(100L);
        when(salesOrderAssembler.toCreateEntity(dto)).thenReturn(order);
        when(sysCodeRuleApi.nextBatch(CodeRules.SALES_ORDER, List.of(Map.of(CodeVariables.BILL_TYPE, "STANDARD"))))
            .thenReturn(List.of("SO-1"));

        when(sysCustomFieldApi.validateBatchForCreate(eq(SalesDataResources.ORDER), any()))
            .thenReturn(List.of(Map.of()));
        salesOrderService.createBatch(List.of(dto));

        verify(salesOrderRepository).saveAll(List.of(order));
        verifyNoInteractions(sysOrgAffiliationApi);
        assertNull(order.getOrgId());
        assertNull(order.getDeptId());
    }

    @Test
    void invalidAffiliationStopsBeforeNumberingAndPersistence() {
        doThrow(BizException.i18n("system.dept.enabled.required"))
            .when(sysOrgAffiliationApi).assertDeptInOrg(10L, 20L);

        assertThrows(BizException.class, () -> salesOrderService.create(createRequest()));

        verifyNoInteractions(salesOrderRepository, operationLog, sysCodeRuleApi);
    }

    @Test
    void billTypeOutsideTheEnumIsRejectedBeforeNumbering() {
        SalesOrderCreateDTO request = createRequest();
        request.setBillType("WHOLESALE");

        BizException exception = assertThrows(BizException.class, () -> salesOrderService.create(request));

        assertEquals("sales.order.bill-type.invalid", exception.getMessageKey());
        verifyNoInteractions(salesOrderRepository, operationLog, sysCodeRuleApi);
    }

    @Test
    void failedNumberingDoesNotSaveTheOrder() {
        SalesOrderCreateDTO dto = createRequest();
        when(salesOrderAssembler.toCreateEntity(dto)).thenReturn(currentOrder());
        when(sysCodeRuleApi.next(CodeRules.SALES_ORDER, Map.of(CodeVariables.BILL_TYPE, "STANDARD")))
            .thenThrow(BizException.i18n("code.rule.disabled", CodeRules.SALES_ORDER));

        BizException exception = assertThrows(BizException.class, () -> salesOrderService.create(dto));

        assertEquals("code.rule.disabled", exception.getMessageKey());
        verify(salesOrderRepository, never()).save(any());
        verifyNoInteractions(operationLog);
    }

    @Test
    void updateKeepsTheBillNumberAndNeverTakesANewOne() {
        SalesOrderUpdateDTO dto = updateRequest();
        SalesOrder current = currentOrder();
        when(salesOrderAssembler.toUpdateEntity(dto)).thenReturn(current);
        when(salesOrderRepository.updateEditable(current, 0)).thenReturn(true);
        SalesOrder stored = currentOrder();
        stored.setBillNo("SO-1");
        when(salesOrderRepository.findById(100L)).thenReturn(stored);

        salesOrderService.update(dto);

        InOrder order = inOrder(salesOrderRepository);
        order.verify(salesOrderRepository).findById(100L);
        order.verify(salesOrderRepository).updateEditable(current, 0);

        verify(sysOrgAffiliationApi).assertDeptInOrg(10L, 20L);
        verifyNoInteractions(sysCodeRuleApi);
        assertSingleLog(OperationType.UPDATE, "SO-1", "修改销售订单");
        assertNull(current.getBillNo());
    }

    @Test
    void staleUpdateAfterReadIsReportedAsConcurrent() {
        SalesOrderUpdateDTO dto = updateRequest();
        SalesOrder current = currentOrder();
        when(salesOrderAssembler.toUpdateEntity(dto)).thenReturn(current);
        when(salesOrderRepository.updateEditable(current, 0)).thenReturn(false);
        when(salesOrderRepository.findById(100L)).thenReturn(currentOrder());

        BizException exception = assertThrows(BizException.class, () -> salesOrderService.update(dto));

        assertEquals(ResultCode.CONCURRENT_UPDATE, exception.getResultCode());
        verifyNoInteractions(operationLog);
    }

    @Test
    void createBatchValidatesBillTypeDeduplicatesOrgDeptAndNormalizesExtFields() {
        SalesOrderCreateDTO first = createRequest();
        first.setExtFields(Map.of("season", "SPRING"));
        SalesOrderCreateDTO second = createRequest();
        SalesOrderCreateDTO invalid = createRequest();
        invalid.setBillType("INVALID_TYPE");

        // 存在非法单据类型时整批拒绝，不保存且不取号
        assertThrows(BizException.class, () -> salesOrderService.createBatch(List.of(first, invalid)));
        verify(salesOrderRepository, never()).saveAll(any());

        List<Map<String, Object>> rows = Arrays.asList(first.getExtFields(), null);
        when(sysCustomFieldApi.validateBatchForCreate(SalesDataResources.ORDER, rows))
            .thenReturn(List.of(first.getExtFields(), Map.of()));
        var variables = Map.of(CodeVariables.BILL_TYPE, "STANDARD");
        when(sysCodeRuleApi.nextBatch(CodeRules.SALES_ORDER, List.of(variables, variables)))
            .thenReturn(List.of("SO-10", "SO-11"));
        when(salesOrderAssembler.toCreateEntity(any())).thenAnswer(_ -> new SalesOrder());

        salesOrderService.createBatch(List.of(first, second));

        // 两行同一组织部门归属仅校验一次，两行均会触发自定义字段校验（含 extFields 为 null 的行）
        verify(sysOrgAffiliationApi, times(1)).assertDeptInOrg(10L, 20L);
        verify(sysCustomFieldApi).validateBatchForCreate(SalesDataResources.ORDER, rows);
        verify(salesOrderRepository, times(1)).saveAll(any());
    }

    /**
     * 创建归属为组织 10、部门 20 的请求
     *
     * @return {@link SalesOrderCreateDTO} 创建请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-06
     */
    private static SalesOrderCreateDTO createRequest() {
        SalesOrderCreateDTO dto = new SalesOrderCreateDTO();
        dto.setOrgId(10L);
        dto.setDeptId(20L);
        dto.setBillType("STANDARD");
        return dto;
    }

    /**
     * 更新订单 100，默认保留原归属
     *
     * @return {@link SalesOrderUpdateDTO} 更新请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-06
     */
    private static SalesOrderUpdateDTO updateRequest() {
        SalesOrderUpdateDTO dto = new SalesOrderUpdateDTO();
        dto.setId(100L);
        dto.setVersion(0);
        dto.setOrgId(10L);
        dto.setDeptId(20L);
        dto.setBillType("STANDARD");
        return dto;
    }

    /**
     * 订单由用户 7 创建，归属组织 10、部门 20，处于草稿
     *
     * @return {@link SalesOrder} 已有订单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-06
     */
    private static SalesOrder currentOrder() {
        SalesOrder order = new SalesOrder();
        order.setId(100L);
        order.setCreatedBy(7L);
        order.setOrgId(10L);
        order.setDeptId(20L);
        order.setStatus(SalesOrderStatus.DRAFT);
        order.setApprovalSubmitted(false);
        order.setVersion(0);
        return order;
    }

    /**
     * 核对只写入了一条订单 100 的操作日志
     *
     * @param type 操作类型
     * @param billNo 单号
     * @param content 简体中文的操作内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-06
     */
    private void assertSingleLog(OperationType type, String billNo, String content) {
        List<OperationLogEventDTO> events = OperationLogTestSupport.dispatched(logDispatcher);
        assertEquals(1, events.size());
        assertEquals(type, events.getFirst().operationType());
        assertEquals("100", events.getFirst().bizId());
        assertEquals(billNo, events.getFirst().bizNo());
        assertEquals(content, events.getFirst().content());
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
