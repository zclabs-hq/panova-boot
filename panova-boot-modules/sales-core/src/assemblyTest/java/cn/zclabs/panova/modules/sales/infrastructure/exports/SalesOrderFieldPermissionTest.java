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

package cn.zclabs.panova.modules.sales.infrastructure.exports;

import cn.zclabs.panova.common.context.DataScopeContext;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.sensitive.UnmaskAuthorizer;
import cn.zclabs.panova.infrastructure.web.jackson.JacksonConfiguration;
import cn.zclabs.panova.modules.sales.SalesOrderTestSupport;
import cn.zclabs.panova.modules.sales.api.enums.SalesOrderStatus;
import cn.zclabs.panova.modules.sales.application.assembler.SalesOrderAssembler;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderCreateDTO;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderQueryDTO;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderUpdateDTO;
import cn.zclabs.panova.modules.sales.application.service.SalesOrderService;
import cn.zclabs.panova.modules.sales.controller.vo.order.SalesOrderApprovalPreparationVO;
import cn.zclabs.panova.modules.sales.controller.vo.order.SalesOrderVO;
import cn.zclabs.panova.modules.sales.domain.constants.SalesDataResources;
import cn.zclabs.panova.modules.sales.domain.entity.SalesOrder;
import cn.zclabs.panova.modules.sales.domain.repository.SalesOrderRepository;
import cn.zclabs.panova.modules.system.api.dict.SysDictApi;
import cn.zclabs.panova.modules.system.infrastructure.exports.ExportModelBuilder;
import cn.zclabs.panova.modules.system.infrastructure.fieldpermission.FieldPermissionCatalog;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.context.support.StaticMessageSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 销售订单字段级权限端到端验证：VO 响应隐藏、更新写保护防篡改与导出模型剔除隐藏字段
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
class SalesOrderFieldPermissionTest {

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        messages.setDefaultEncoding("UTF-8");
        new I18nUtils(messages);
        DataScopeContextHolder.set(DataScopeContext.scoped());
    }

    @AfterEach
    void tearDown() {
        DataScopeContextHolder.clear();
    }

    @Test
    void salesOrderVoSerializationHidesHiddenFieldsAndKeepsReadOnlyReadable() {
        FieldPermissionAuthorizer authorizer = resourceCode -> SalesDataResources.ORDER.equals(resourceCode)
            ? Map.of(
                "billType", FieldPermissionLevel.READ_ONLY,
                "amount", FieldPermissionLevel.HIDDEN,
                "remark", FieldPermissionLevel.HIDDEN)
            : Map.of();
        JsonMapper mapper = configuredMapper(authorizer);

        SalesOrderVO order = SalesOrderVO.builder()
            .id(100L)
            .billNo("SO-2026-001")
            .billType("STANDARD")
            .amount(new BigDecimal("8800.00"))
            .remark("机密备注")
            .status("DRAFT")
            .build();

        JsonNode json = mapper.readTree(mapper.writeValueAsString(order));
        assertThat(json.get("billNo").asString()).isEqualTo("SO-2026-001");
        assertThat(json.get("billType").asString()).isEqualTo("STANDARD");
        assertThat(json.get("amount").isNull()).isTrue();
        assertThat(json.get("remark").isNull()).isTrue();
    }

    @Test
    void serializesLargePageWithoutFilteringRowsInServiceOrSharingAccessAcrossResponses() {
        FieldPermissionAuthorizer authorizer = mock(FieldPermissionAuthorizer.class);
        when(authorizer.getLevel(SalesDataResources.ORDER, "amount")).thenReturn(FieldPermissionLevel.HIDDEN);
        when(authorizer.visibleCustomFieldKeys(SalesDataResources.ORDER))
            .thenReturn(Optional.of(Set.of("cost", "urgent", "count", "batch"))).thenReturn(Optional.of(Set.of()));
        SalesOrderRepository repository = mock(SalesOrderRepository.class);
        SalesOrderService service = SalesOrderTestSupport.serviceBuilder(repository).authorizer(authorizer).build();
        JsonMapper mapper = configuredMapper(authorizer);
        Map<String, Object> values = Map.of("cost", new BigDecimal("987654321012345.6789"),
            "urgent", false, "count", 0, "batch", new BigInteger("9007199254740993"), "retired", "OLD");
        List<SalesOrderVO> rows = LongStream.rangeClosed(1, 500)
            .<SalesOrderVO>mapToObj(id -> SalesOrderVO.builder()
                .id(id).amount(BigDecimal.TEN).extFields(values).build()).toList();
        when(repository.findPage(any())).thenReturn(RPage.of(1, rows.size(), rows.size(), rows));

        RPage<SalesOrderVO> page = service.page(new SalesOrderQueryDTO());
        verifyNoInteractions(authorizer);
        JsonNode data = mapper.readTree(mapper.writeValueAsString(page)).path("data");
        assertThat(data.size()).isEqualTo(500);
        for (JsonNode row : data) {
            assertThat(row.path("amount").isNull()).isTrue();
            JsonNode ext = row.path("extFields");
            assertThat(ext.size()).isEqualTo(4);
            assertThat(ext.has("retired")).isFalse();
            assertThat(ext.path("batch").isString()).isTrue();
            assertThat(ext.path("batch").asString()).isEqualTo("9007199254740993");
            assertThat(ext.path("cost").isString()).isTrue();
            assertThat(ext.path("cost").asString()).isEqualTo("987654321012345.6789");
            assertThat(ext.path("urgent").isBoolean()).isTrue();
            assertThat(ext.path("urgent").booleanValue()).isFalse();
            assertThat(ext.path("count").isNumber()).isTrue();
            assertThat(ext.path("count").intValue()).isZero();
        }
        verify(authorizer).visibleCustomFieldKeys(SalesDataResources.ORDER);
        verify(authorizer).getLevel(SalesDataResources.ORDER, "amount");
        assertThat(rows).allSatisfy(row -> assertThat(row.getExtFields()).isSameAs(values));

        // 同一订单再次用于审批详情时，要按本次响应的权限输出
        var approval = SalesOrderApprovalPreparationVO.builder().document(rows.getFirst()).build();
        JsonNode document = mapper.readTree(mapper.writeValueAsString(approval)).path("document");
        assertThat(document.path("extFields").isEmpty()).isTrue();
        verify(authorizer, times(2)).visibleCustomFieldKeys(SalesDataResources.ORDER);
    }

    @Test
    void salesOrderUpdateRejectsTamperingProtectedFieldsAndAllowsEditableUpdate() {
        SalesOrderRepository repository = mock(SalesOrderRepository.class);
        SalesOrderAssembler assembler = mock(SalesOrderAssembler.class);
        FieldPermissionAuthorizer authorizer = resourceCode -> Map.of(
            "billType", FieldPermissionLevel.EDITABLE,
            "amount", FieldPermissionLevel.READ_ONLY,
            "remark", FieldPermissionLevel.HIDDEN);
        SalesOrderService service = SalesOrderTestSupport.serviceBuilder(repository)
            .assembler(assembler)
            .authorizer(authorizer)
            .fieldPermissionTypes(SalesOrderVO.class)
            .build();

        SalesOrder existing = storedOrder();
        when(repository.findById(100L)).thenReturn(existing);

        // 篡改 READ_ONLY 的 amount 必须被拦截
        SalesOrderUpdateDTO tamperAmount = baseUpdateDTO();
        tamperAmount.setAmount(new BigDecimal("9999.00"));
        assertThatThrownBy(() -> service.update(tamperAmount))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> assertThat(((BizException) ex).getResultCode())
                .isEqualTo(ResultCode.DATA_PERMISSION_DENIED));
        verify(repository, never()).updateEditable(any(), any());

        // 篡改 HIDDEN 的 remark 必须被拦截
        SalesOrderUpdateDTO tamperRemark = baseUpdateDTO();
        tamperRemark.setRemark("越权修改备注");
        assertThatThrownBy(() -> service.update(tamperRemark))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> assertThat(((BizException) ex).getResultCode())
                .isEqualTo(ResultCode.DATA_PERMISSION_DENIED));
        verify(repository, never()).updateEditable(any(), any());

        // 仅修改 EDITABLE 的 billType，且 amount 数值等价（1200 与 1200.00）、HIDDEN 的 remark 未传时正常保存
        SalesOrderUpdateDTO allowed = baseUpdateDTO();
        allowed.setBillType("SAMPLE");
        allowed.setAmount(new BigDecimal("1200"));
        allowed.setRemark(null);
        SalesOrder updated = storedOrder();
        when(assembler.toUpdateEntity(allowed)).thenReturn(updated);
        when(repository.updateEditable(updated, 0)).thenReturn(true);

        service.update(allowed);

        verify(repository).updateEditable(updated, 0);
    }

    @Test
    void salesOrderUpdateAllowsNullHiddenProtectedFieldsWithoutTriggeringWriteGuard() {
        SalesOrderRepository repository = mock(SalesOrderRepository.class);
        SalesOrderAssembler assembler = mock(SalesOrderAssembler.class);
        FieldPermissionAuthorizer authorizer = resourceCode -> Map.of(
            "billType", FieldPermissionLevel.HIDDEN,
            "amount", FieldPermissionLevel.HIDDEN,
            "remark", FieldPermissionLevel.HIDDEN);
        SalesOrderService service = SalesOrderTestSupport.serviceBuilder(repository)
            .assembler(assembler)
            .authorizer(authorizer)
            .fieldPermissionTypes(SalesOrderVO.class)
            .build();

        SalesOrderUpdateDTO hiddenOmitted = baseUpdateDTO();
        hiddenOmitted.setBillType(null);
        hiddenOmitted.setAmount(null);
        hiddenOmitted.setRemark(null);

        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            assertThat(factory.getValidator().validate(hiddenOmitted)).isEmpty();
        }

        SalesOrder existing = storedOrder();
        SalesOrder patch = new SalesOrder();
        patch.setId(100L);
        patch.setVersion(0);
        when(repository.findById(100L)).thenReturn(existing);
        when(assembler.toUpdateEntity(hiddenOmitted)).thenReturn(patch);
        when(repository.updateEditable(patch, 0)).thenReturn(true);

        service.update(hiddenOmitted);

        verify(repository).updateEditable(patch, 0);
    }

    @Test
    @SuppressWarnings("unchecked")
    void exporterAndModelBuilderStripHiddenFieldsForBothDictAndNumericColumns() {
        SalesOrderService orderService = mock(SalesOrderService.class);
        SalesOrderRepository orderRepository = mock(SalesOrderRepository.class);
        SysDictApi dictApi = mock(SysDictApi.class);
        when(dictApi.getLabel("sales_order_status", "DRAFT")).thenReturn("草稿");

        SalesOrderVO row = SalesOrderVO.builder()
            .id(100L)
            .billNo("SO-2026-009")
            .billType("STANDARD")
            .amount(new BigDecimal("6600.00"))
            .remark("内部底价备注")
            .status("DRAFT")
            .orgName("华东公司")
            .deptName("销售一部")
            .createdAt(Instant.parse("2026-12-06T08:00:00Z"))
            .build();
        when(orderService.listExportRows(List.of(100L))).thenReturn(List.of(row));

        FieldPermissionAuthorizer authorizer = resourceCode -> Map.of(
            "billType", FieldPermissionLevel.HIDDEN,
            "amount", FieldPermissionLevel.HIDDEN,
            "remark", FieldPermissionLevel.READ_ONLY);
        SalesOrderExporter exporter = new SalesOrderExporter(orderService, orderRepository, authorizer);
        ExportModelBuilder modelBuilder = new ExportModelBuilder(dictApi, configuredMapper(authorizer),
            new StaticMessageSource(), mock(FieldPermissionCatalog.class), authorizer);

        List<ExportModelBuilder.ExportRecord> records = modelBuilder.buildRecords(exporter, List.of(100L), ZoneOffset.UTC);

        assertThat(records).hasSize(1);
        Map<String, Object> fields = (Map<String, Object>) records.getFirst().model().get("order");
        assertThat(fields.get("billNo")).isEqualTo("SO-2026-009");
        assertThat(fields.get("status")).isEqualTo("草稿");
        assertThat(fields.get("billType")).isNull();
        assertThat(fields.get("amount")).isNull();
        assertThat(fields.get("remark")).isEqualTo("内部底价备注");
    }

    @Test
    void exportReusesCompleteMapsAndFiltersIncompleteRowsWithoutSerializingEveryOrder() {
        FieldPermissionAuthorizer authorizer = mock(FieldPermissionAuthorizer.class, CALLS_REAL_METHODS);
        when(authorizer.getResourceLevels(SalesDataResources.ORDER))
            .thenReturn(Map.of("amount", FieldPermissionLevel.HIDDEN));
        when(authorizer.visibleCustomFieldKeys(SalesDataResources.ORDER))
            .thenReturn(Optional.of(Set.of("season", "qty")));
        JsonMapper mapper = spy(configuredMapper(authorizer));
        var builder = new ExportModelBuilder(mock(SysDictApi.class), mapper, new StaticMessageSource(),
            mock(FieldPermissionCatalog.class), authorizer);
        var service = mock(SalesOrderService.class);
        var exporter = new SalesOrderExporter(service, mock(SalesOrderRepository.class), authorizer);
        List<Long> ids = LongStream.rangeClosed(1L, 500L).boxed().toList();
        Map<String, Object> complete = Map.of("season", "SUMMER", "qty", 0);
        when(service.listExportRows(ids)).thenReturn(ids.stream()
            .<SalesOrderVO>map(id -> SalesOrderVO.builder().id(id).billNo("SO-" + id).amount(BigDecimal.TEN)
                .extFields(id == 1 ? Map.of("season", "WINTER", "retired", "OLD") : complete).build())
            .toList());

        var records = builder.buildRecords(exporter, ids, ZoneOffset.UTC);
        var first = (Map<?, ?>) records.getFirst().model().get("order");
        assertThat(first.containsKey("amount")).isFalse();
        var fields = (Map<?, ?>) first.get("extFields");
        assertThat(fields.keySet()).isEqualTo(Set.of("season", "qty"));
        assertThat(fields.get("qty")).isNull();
        var last = (Map<?, ?>) records.getLast().model().get("order");
        assertThat(last.get("extFields")).isSameAs(complete);
        verify(mapper, never()).valueToTree(any());
        verify(authorizer).getResourceLevels(SalesDataResources.ORDER);
        verify(authorizer).visibleCustomFieldKeys(SalesDataResources.ORDER);
    }

    @Test
    void createBatchCreateImportAndFilterQueriesEnforceFieldPermissions() {
        SalesOrderRepository repository = mock(SalesOrderRepository.class);
        SalesOrderAssembler assembler = mock(SalesOrderAssembler.class);
        FieldPermissionAuthorizer authorizer = resourceCode -> Map.of(
            "billType", FieldPermissionLevel.HIDDEN,
            "amount", FieldPermissionLevel.READ_ONLY);
        SalesOrderService service = SalesOrderTestSupport.serviceBuilder(repository)
            .assembler(assembler)
            .authorizer(authorizer)
            .fieldPermissionTypes(SalesOrderVO.class)
            .build();

        // 新增与批量新增提交非 EDITABLE 字段必须拦截
        SalesOrderCreateDTO blockedCreate = SalesOrderCreateDTO.builder()
            .orgId(10L)
            .deptId(20L)
            .billType("STANDARD")
            .amount(new BigDecimal("100.00"))
            .build();
        assertThatThrownBy(() -> service.create(blockedCreate))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> assertThat(((BizException) ex).getMessageKey())
                .isEqualTo("common.field-permission.not-editable"));
        assertThatThrownBy(() -> service.createBatch(List.of(blockedCreate)))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> assertThat(((BizException) ex).getMessageKey())
                .isEqualTo("common.field-permission.not-editable"));
        verify(repository, never()).save(any());
        verify(repository, never()).saveAll(any());

        // 导入前校验拦截无权写入导入必填受控字段的角色
        assertThatThrownBy(service::assertImportable)
            .isInstanceOf(BizException.class)
            .satisfies(ex -> assertThat(((BizException) ex).getMessageKey())
                .isEqualTo("common.field-permission.not-editable"));

        // 分页查询在 billType=HIDDEN 时清除请求里的 billType 条件，避免通过筛选反推枚举值
        when(repository.findPage(any())).thenReturn(RPage.of(1, 20, 0, List.of()));
        SalesOrderQueryDTO queryDTO = new SalesOrderQueryDTO();
        queryDTO.setBillType("STANDARD");
        queryDTO.setOrgId(10L);
        service.page(queryDTO);
        org.mockito.ArgumentCaptor<SalesOrderQueryDTO> pageCaptor =
            org.mockito.ArgumentCaptor.forClass(SalesOrderQueryDTO.class);
        verify(repository).findPage(pageCaptor.capture());
        assertThat(pageCaptor.getValue().getBillType()).isNull();
        assertThat(pageCaptor.getValue().getOrgId()).isEqualTo(10L);
        assertThat(queryDTO.getBillType()).isEqualTo("STANDARD");

        // 导出 count / listIds 在 billType=HIDDEN 时同样清除 billType 筛选条件
        SalesOrderExporter exporter = new SalesOrderExporter(service, repository, authorizer);
        when(repository.countMatching(any())).thenReturn(0L);
        when(repository.findMatchingIds(any(), org.mockito.ArgumentMatchers.anyLong())).thenReturn(List.of());
        exporter.count(Map.of("billType", "SAMPLE", "orgId", 10L));
        exporter.listIds(Map.of("billType", "SAMPLE", "orgId", 10L), 10);
        org.mockito.ArgumentCaptor<SalesOrderQueryDTO> exportCaptor =
            org.mockito.ArgumentCaptor.forClass(SalesOrderQueryDTO.class);
        verify(repository).countMatching(exportCaptor.capture());
        assertThat(exportCaptor.getValue().getBillType()).isNull();
        verify(repository).findMatchingIds(exportCaptor.capture(), org.mockito.ArgumentMatchers.eq(11L));
        assertThat(exportCaptor.getValue().getBillType()).isNull();
    }

    private static JsonMapper configuredMapper(FieldPermissionAuthorizer authorizer) {
        JacksonConfiguration config = new JacksonConfiguration();
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();
        beanFactory.addBean("fieldPermissionAuthorizer", authorizer);
        ObjectProvider<UnmaskAuthorizer> unmaskProvider = beanFactory.getBeanProvider(UnmaskAuthorizer.class);
        ObjectProvider<FieldPermissionAuthorizer> fieldProvider = beanFactory.getBeanProvider(FieldPermissionAuthorizer.class);
        JsonMapper.Builder builder = JsonMapper.builder();
        config.jsonMapperBuilderCustomizer(unmaskProvider).customize(builder);
        config.fieldPermissionJsonMapperBuilderCustomizer(fieldProvider).customize(builder);
        return builder.build();
    }

    private static SalesOrder storedOrder() {
        SalesOrder order = new SalesOrder();
        order.setId(100L);
        order.setBillNo("SO-2026-001");
        order.setOrgId(10L);
        order.setDeptId(20L);
        order.setBillType("STANDARD");
        order.setAmount(new BigDecimal("1200.00"));
        order.setRemark("原始备注");
        order.setStatus(SalesOrderStatus.DRAFT);
        order.setApprovalSubmitted(false);
        order.setVersion(0);
        return order;
    }

    private static SalesOrderUpdateDTO baseUpdateDTO() {
        SalesOrderUpdateDTO dto = new SalesOrderUpdateDTO();
        dto.setId(100L);
        dto.setVersion(0);
        dto.setOrgId(10L);
        dto.setDeptId(20L);
        dto.setBillType("STANDARD");
        dto.setAmount(new BigDecimal("1200.00"));
        dto.setRemark("原始备注");
        return dto;
    }
}
