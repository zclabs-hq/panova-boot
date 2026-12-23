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

import cn.zclabs.panova.common.context.DataScopeContext;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionRegistry;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.sensitive.UnmaskAuthorizer;
import cn.zclabs.panova.infrastructure.web.jackson.JacksonConfiguration;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterCompiler;
import cn.zclabs.panova.modules.sales.SalesOrderTestSupport;
import cn.zclabs.panova.modules.sales.api.enums.SalesOrderStatus;
import cn.zclabs.panova.modules.sales.application.assembler.SalesOrderAssembler;
import cn.zclabs.panova.modules.sales.application.assembler.SalesOrderAssemblerImpl;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderCreateDTO;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderUpdateDTO;
import cn.zclabs.panova.modules.sales.controller.vo.order.SalesOrderVO;
import cn.zclabs.panova.modules.sales.domain.constants.SalesDataResources;
import cn.zclabs.panova.modules.sales.domain.constants.SalesTableKeys;
import cn.zclabs.panova.modules.sales.domain.entity.SalesOrder;
import cn.zclabs.panova.modules.sales.domain.repository.SalesOrderRepository;
import cn.zclabs.panova.modules.sales.infrastructure.customfield.SalesOrderCustomFieldEntityProvider;
import cn.zclabs.panova.modules.sales.infrastructure.exports.SalesOrderExporter;
import cn.zclabs.panova.modules.sales.infrastructure.persistence.dataobject.SalesOrderDO;
import cn.zclabs.panova.modules.sales.infrastructure.persistence.mapper.SalesOrderMapper;
import cn.zclabs.panova.modules.sales.infrastructure.persistence.repository.SalesOrderRepositoryImpl;
import cn.zclabs.panova.modules.system.api.coderule.SysCodeRuleApi;
import cn.zclabs.panova.modules.system.api.customfield.SysCustomFieldApi;
import cn.zclabs.panova.modules.system.api.dict.SysDictApi;
import cn.zclabs.panova.modules.system.domain.entity.SysCustomFieldDef;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleFieldRule;
import cn.zclabs.panova.modules.system.domain.repository.SysCustomFieldDefRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleFieldRuleRepository;
import cn.zclabs.panova.modules.system.infrastructure.customfield.CustomFieldEntityRegistry;
import cn.zclabs.panova.modules.system.infrastructure.exports.ExportModelBuilder;
import cn.zclabs.panova.modules.system.infrastructure.fieldpermission.FieldPermissionCatalog;
import cn.zclabs.panova.modules.system.infrastructure.fieldpermission.RoleBasedFieldPermissionAuthorizer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.context.support.StaticMessageSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证销售订单自定义字段的保存、JSONB 读写和导出数据
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
class SalesOrderCustomFieldTest {

    /**
     * 订单仓储替身
     */
    private SalesOrderRepository repository;

    /**
     * 真实订单 MapStruct 转换器
     */
    private SalesOrderAssembler assembler;

    /**
     * 自定义字段对外接口替身
     */
    private SysCustomFieldApi customFieldApi;

    /**
     * 编码规则接口替身
     */
    private SysCodeRuleApi codeRuleApi;

    /**
     * 被测销售订单服务
     */
    private SalesOrderService service;

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        source.setDefaultEncoding("UTF-8");
        new I18nUtils(source);
        DataScopeContextHolder.set(DataScopeContext.scoped());

        repository = mock(SalesOrderRepository.class);
        assembler = new SalesOrderAssemblerImpl();
        customFieldApi = mock(SysCustomFieldApi.class);
        codeRuleApi = mock(SysCodeRuleApi.class);
        service = SalesOrderTestSupport.serviceBuilder(repository)
            .assembler(assembler)
            .codeRuleApi(codeRuleApi)
            .customFieldApi(customFieldApi)
            .build();
    }

    @AfterEach
    void tearDown() {
        DataScopeContextHolder.clear();
        UserContextHolder.clear();
    }

    @Test
    void editPassesOrderIdAndVersionToWriteInterceptors() {
        SalesOrderMapper mapper = mock(SalesOrderMapper.class);
        var orders = new SalesOrderRepositoryImpl(mapper, assembler, mock(TableFilterCompiler.class));
        SalesOrder patch = new SalesOrder();
        patch.setId(18L);
        patch.setDeptId(32L);
        patch.setExtFields(Map.of("qty", 0));

        orders.updateEditable(patch, 0);

        ArgumentCaptor<SalesOrderDO> saved = ArgumentCaptor.forClass(SalesOrderDO.class);
        verify(mapper).update(saved.capture(), any());
        assertThat(saved.getValue().getId()).isEqualTo(18L);
        assertThat(saved.getValue().getVersion()).isZero();
        assertThat(saved.getValue().getDeptId()).isEqualTo(32L);
        assertThat(saved.getValue().getAmount()).isNull();
        assertThat(saved.getValue().getExtFields()).isEqualTo("{\"qty\":0}");
    }

    @Test
    void preservesNumericCustomFieldsFromHttpInputThroughStorageAndDisplay() {
        // 1. 用 Web 接口的 Jackson 配置读取新增和编辑请求
        JsonMapper.Builder builder = JsonMapper.builder();
        new JacksonConfiguration().jsonMapperBuilderCustomizer(
            new StaticListableBeanFactory().getBeanProvider(UnmaskAuthorizer.class)).customize(builder);
        JsonMapper mapper = builder.build();
        String value = "12345678901234567890.123456789012345678";
        String body = """
            {"extFields":{"ratio":%s,"quantity":9007199254740993,"enabled":true},"billType":"STANDARD"}
            """.formatted(value);
        SalesOrderCreateDTO create = mapper.readValue(body, SalesOrderCreateDTO.class);
        SalesOrderUpdateDTO update = mapper.readValue(body, SalesOrderUpdateDTO.class);
        assertThat(create.getBillType()).isEqualTo("STANDARD");
        assertThat(update.getExtFields()).isEqualTo(create.getExtFields());
        assertThat(create.getExtFields()).containsEntry("ratio", new BigDecimal(value))
            .containsEntry("quantity", 9007199254740993L).containsEntry("enabled", true);

        // 2. 数据库存储和导出模型保留数值类型，HTTP 响应使用能保留精度的文本
        SalesOrderDO stored = assembler.toDO(assembler.toCreateEntity(create));
        SalesOrderVO display = assembler.toVO(stored);
        assertThat(display.getExtFields()).isEqualTo(create.getExtFields());
        JsonNode jsonFields = mapper.readTree(mapper.writeValueAsString(display)).path("extFields");
        assertThat(jsonFields.path("ratio").isString()).isTrue();
        assertThat(jsonFields.path("ratio").asString()).isEqualTo(value);
        assertThat(jsonFields.path("quantity").isString()).isTrue();
        assertThat(jsonFields.path("quantity").asString()).isEqualTo("9007199254740993");
        assertThat(jsonFields.path("enabled").isBoolean()).isTrue();
        assertThat(assembler.toVO(assembler.toEntity(stored)).getExtFields()).isEqualTo(create.getExtFields());
    }

    @Test
    void registersBeforeRepositoryAndChecksHistoricalKeysAcrossTheCurrentTenant() {
        try (var context = new AnnotationConfigApplicationContext(
            CustomFieldEntityRegistry.class, SalesOrderCustomFieldEntityProvider.class)) {
            var provider = context.getBean(CustomFieldEntityRegistry.class)
                .findByEntityCode(SalesDataResources.ORDER).orElseThrow();
            assertThat(provider.labelKey()).isEqualTo("data-resource.sales.order");
            assertThat(provider.tableKey()).isEqualTo(SalesTableKeys.ORDER);
            assertThat(provider.supportsCustomFieldImport()).isFalse();

            // 注册表初始化完成后才提供仓储，避免筛选编译器反向依赖注册表
            context.getBeanFactory().registerSingleton("salesOrderRepository", repository);
            when(repository.existsExtFieldKey(7L, "secret_cost")).thenAnswer(_ -> {
                assertThat(DataScopeContextHolder.get().isUnscoped()).isTrue();
                assertThat(UserContextHolder.tenantId()).isEqualTo(7L);
                return true;
            });
            assertThat(UserContextHolder.callInWorkspace(7L, () -> provider.hasStoredFieldValue("secret_cost"))).isTrue();
            assertThat(DataScopeContextHolder.get()).isEqualTo(DataScopeContext.scoped());
            assertThat(UserContextHolder.callInWorkspace(8L, () -> provider.hasStoredFieldValue("secret_cost"))).isFalse();
            assertThatThrownBy(() -> UserContextHolder.runInPlatform(() -> provider.hasStoredFieldValue("secret_cost")))
                .isInstanceOf(BizException.class);
        }
    }

    @Test
    void createAndUpdateNormalizeExtFieldsAndRoundTripThroughAssembler() {
        Map<String, Object> rawCreate = Map.of("season", "SPRING", "qty", "10", "extra", "drop");
        Map<String, Object> normalizedCreate = Map.of("season", "SPRING", "qty", 10L);
        when(customFieldApi.validateForCreate(SalesDataResources.ORDER, rawCreate)).thenReturn(normalizedCreate);
        when(codeRuleApi.next(any(), any())).thenReturn("SO-2026-1001");

        SalesOrderCreateDTO createDTO = SalesOrderCreateDTO.builder()
            .orgId(1L)
            .deptId(2L)
            .billType("STANDARD")
            .amount(new BigDecimal("180.00"))
            .extFields(rawCreate)
            .build();
        service.create(createDTO);

        ArgumentCaptor<SalesOrder> savedCaptor = ArgumentCaptor.forClass(SalesOrder.class);
        verify(repository).save(savedCaptor.capture());
        SalesOrder savedOrder = savedCaptor.getValue();
        assertThat(savedOrder.getExtFields()).isEqualTo(normalizedCreate);

        // 验证 Assembler JSONB 双向转换
        SalesOrderDO dataObject = assembler.toDO(savedOrder);
        assertThat(dataObject.getExtFields()).contains("\"season\":\"SPRING\"").contains("\"qty\":10");
        SalesOrderVO vo = assembler.toVO(dataObject);
        assertThat(vo.getExtFields()).containsEntry("season", "SPRING").containsEntry("qty", 10);

        // 验证编辑时按提交键增量合并，显式传空 map 不清空已有列
        SalesOrder existing = new SalesOrder();
        existing.setId(50L);
        existing.setBillNo("SO-2026-1001");
        existing.setBillType("STANDARD");
        existing.setAmount(new BigDecimal("180.00"));
        existing.setStatus(SalesOrderStatus.DRAFT);
        existing.setVersion(0);
        existing.setExtFields(normalizedCreate);
        when(repository.findById(50L)).thenReturn(existing);
        when(repository.updateEditable(any(), eq(0))).thenReturn(true);

        SalesOrderUpdateDTO emptyPatchDTO = new SalesOrderUpdateDTO();
        emptyPatchDTO.setId(50L);
        emptyPatchDTO.setVersion(0);
        emptyPatchDTO.setOrgId(1L);
        emptyPatchDTO.setDeptId(2L);
        emptyPatchDTO.setBillType("STANDARD");
        emptyPatchDTO.setAmount(new BigDecimal("180.00"));
        emptyPatchDTO.setExtFields(Map.of());
        service.update(emptyPatchDTO);

        ArgumentCaptor<SalesOrder> updatedCaptor = ArgumentCaptor.forClass(SalesOrder.class);
        verify(repository).updateEditable(updatedCaptor.capture(), eq(0));
        assertThat(assembler.toDO(updatedCaptor.getValue()).getExtFields()).isNull();

        // 显式传 extFields=null 时拒绝清空整列
        existing.setVersion(1);
        SalesOrderUpdateDTO nullPatchDTO = new SalesOrderUpdateDTO();
        nullPatchDTO.setId(50L);
        nullPatchDTO.setVersion(1);
        nullPatchDTO.setOrgId(1L);
        nullPatchDTO.setDeptId(2L);
        nullPatchDTO.setBillType("STANDARD");
        nullPatchDTO.setAmount(new BigDecimal("180.00"));
        nullPatchDTO.setExtFields(null);
        assertThatThrownBy(() -> service.update(nullPatchDTO))
            .isInstanceOfSatisfying(BizException.class, ex -> {
                assertThat(ex.getResultCode()).isEqualTo(ResultCode.BAD_REQUEST);
                assertThat(ex.getMessageKey()).isEqualTo("sales.order.ext-fields.null-not-allowed");
            });

        // 提交部分键时调用 mergeForUpdate，保留未提交键
        Map<String, Object> patch = Map.of("season", "WINTER");
        Map<String, Object> merged = Map.of("season", "WINTER", "qty", 10L);
        when(customFieldApi.mergeForUpdate(SalesDataResources.ORDER, normalizedCreate, patch)).thenReturn(merged);
        when(repository.updateEditable(any(), eq(1))).thenReturn(true);
        SalesOrderUpdateDTO partialDTO = new SalesOrderUpdateDTO();
        partialDTO.setId(50L);
        partialDTO.setVersion(1);
        partialDTO.setOrgId(1L);
        partialDTO.setDeptId(2L);
        partialDTO.setBillType("STANDARD");
        partialDTO.setAmount(new BigDecimal("180.00"));
        partialDTO.setExtFields(patch);
        service.update(partialDTO);

        verify(repository).updateEditable(updatedCaptor.capture(), eq(1));
        assertThat(assembler.toDO(updatedCaptor.getValue()).getExtFields())
            .contains("\"season\":\"WINTER\"").contains("\"qty\":10");

        // 未提交 extFields 时不校验也不改写该列，原有自定义字段值保持不变
        existing.setVersion(2);
        when(repository.updateEditable(any(), eq(2))).thenReturn(true);
        SalesOrderUpdateDTO keepDTO = new SalesOrderUpdateDTO();
        keepDTO.setId(50L);
        keepDTO.setVersion(2);
        keepDTO.setOrgId(1L);
        keepDTO.setDeptId(2L);
        keepDTO.setBillType("STANDARD");
        keepDTO.setAmount(new BigDecimal("180.00"));
        service.update(keepDTO);

        verify(repository).updateEditable(updatedCaptor.capture(), eq(2));
        assertThat(assembler.toDO(updatedCaptor.getValue()).getExtFields()).isNull();
        verify(customFieldApi, times(1)).mergeForUpdate(eq(SalesDataResources.ORDER), any(), any());
    }

    @Test
    void voJsonSerializationAndExporterStripHiddenExtFields() {
        FieldPermissionAuthorizer authorizer = new FieldPermissionAuthorizer() {
            @Override
            public Map<String, FieldPermissionLevel> getResourceLevels(String resourceCode) {
                return Map.of("ext.secret_cost", FieldPermissionLevel.HIDDEN,
                    "ext.season", FieldPermissionLevel.READ_ONLY, "billType", FieldPermissionLevel.HIDDEN,
                    "amount", FieldPermissionLevel.HIDDEN, "remark", FieldPermissionLevel.READ_ONLY);
            }
        };
        JsonMapper.Builder builder = JsonMapper.builder();
        JacksonConfiguration config = new JacksonConfiguration();
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();
        beanFactory.addBean("fieldPermissionAuthorizer", authorizer);
        config.jsonMapperBuilderCustomizer(beanFactory.getBeanProvider(UnmaskAuthorizer.class)).customize(builder);
        config.fieldPermissionJsonMapperBuilderCustomizer(
            beanFactory.getBeanProvider(FieldPermissionAuthorizer.class)).customize(builder);
        JsonMapper mapper = builder.build();

        SalesOrderVO vo = SalesOrderVO.builder()
            .id(12L)
            .billNo("SO-2026-0012")
            .billType("STANDARD").amount(BigDecimal.TEN).remark("可见")
            .extFields(Map.of("season", "SPRING", "secret_cost", new BigDecimal("99.50")))
            .build();
        JsonNode extJson = mapper.readTree(mapper.writeValueAsString(vo)).path("extFields");
        assertThat(extJson.has("season")).isTrue();
        assertThat(extJson.has("secret_cost")).isFalse();

        SalesOrderService orderService = SalesOrderTestSupport.serviceBuilder(repository).authorizer(authorizer).build();
        when(repository.findVOByIds(List.of(12L))).thenReturn(List.of(vo));
        SalesOrderExporter exporter = new SalesOrderExporter(orderService, repository, authorizer);
        List<SalesOrderVO> loaded = exporter.load(List.of(12L));
        assertThat(loaded).singleElement().satisfies(item -> {
            assertThat(item.getBillType()).isNull();
            assertThat(item.getAmount()).isNull();
            assertThat(item.getRemark()).isEqualTo("可见");
            assertThat(item.getExtFields()).containsOnlyKeys("season");
        });
    }

    @Test
    void exportBatchSharesPermissionsWithSerializationAndRefreshesThemForTheNextBatch() {
        UserContextHolder.set(UserContext.builder().userId(7L).roleIds(List.of(11L)).roleCodes(List.of("STAFF"))
            .timeZone(TimeZones.DEFAULT_ID).session(UserContext.Session.workspace(8L)).build());
        var fieldRepository = mock(SysCustomFieldDefRepository.class);
        var rules = mock(SysRoleFieldRuleRepository.class);
        String code = SalesDataResources.ORDER;
        var qty = new SysCustomFieldDef();
        qty.setFieldKey("qty");
        qty.setPermissionControlled(true);
        var season = new SysCustomFieldDef();
        season.setFieldKey("season");
        when(fieldRepository.findEnabledByEntityCode(code)).thenReturn(List.of(season, qty));
        when(rules.findByRoleIdsAndResource(List.of(11L), code)).thenReturn(List.of())
            .thenReturn(List.of(SysRoleFieldRule.of(11L, code, "ext.qty", "HIDDEN")));

        var beans = new StaticListableBeanFactory();
        var provider = new SalesOrderCustomFieldEntityProvider(beans.getBeanProvider(SalesOrderRepository.class));
        var catalog = new FieldPermissionCatalog(new FieldPermissionRegistry(List.of(SalesOrderVO.class)),
            new CustomFieldEntityRegistry(List.of(provider)), fieldRepository);
        var authorizer = new RoleBasedFieldPermissionAuthorizer(rules, catalog);
        beans.addBean("authorizer", authorizer);
        var json = JsonMapper.builder();
        new JacksonConfiguration().fieldPermissionJsonMapperBuilderCustomizer(
            beans.getBeanProvider(FieldPermissionAuthorizer.class)).customize(json);
        var modelBuilder = new ExportModelBuilder(mock(SysDictApi.class), json.build(), new StaticMessageSource(),
            catalog, authorizer);
        var orderService = SalesOrderTestSupport.serviceBuilder(repository).authorizer(authorizer).build();
        var exporter = new SalesOrderExporter(orderService, repository, authorizer);
        List<Long> ids = LongStream.rangeClosed(1L, 100L).boxed().toList();
        when(repository.findVOByIds(ids)).thenAnswer(_ -> ids.stream().map(id -> SalesOrderVO.builder()
            .id(id).billNo("SO-" + id).orgId(1L).deptId(2L)
            .extFields(Map.of("season", "AUTUMN", "qty", 5, "disabled", "OLD")).build()).toList());

        // 整批 100 行只查一次目录和角色规则
        var records = modelBuilder.buildRecords(exporter, ids, ZoneOffset.UTC);
        assertThat(records).hasSize(100).allSatisfy(record -> {
            var fields = (Map<?, ?>) record.model().get("order");
            assertThat(fields.get("extFields")).isEqualTo(Map.of("season", "AUTUMN", "qty", 5));
        });
        verify(fieldRepository).findEnabledByEntityCode(code);
        verify(rules).findByRoleIdsAndResource(List.of(11L), code);

        // 同一线程开始下一批前收紧权限，不得沿用上一批的可见键
        var next = modelBuilder.buildRecords(exporter, ids, ZoneOffset.UTC);
        assertThat(next).hasSize(100).allSatisfy(record -> {
            var fields = (Map<?, ?>) record.model().get("order");
            assertThat(fields.get("extFields")).isEqualTo(Map.of("season", "AUTUMN"));
        });
        verify(fieldRepository, times(2)).findEnabledByEntityCode(code);
        verify(rules, times(2)).findByRoleIdsAndResource(List.of(11L), code);
    }

    @Test
    void createBatchValidatesCustomFieldsEvenWhenExtFieldsIsNull() {
        when(customFieldApi.validateBatchForCreate(eq(SalesDataResources.ORDER), any()))
            .thenThrow(BizException.i18n("system.custom-field.value.required", "季节"));

        SalesOrderCreateDTO missingExt = SalesOrderCreateDTO.builder()
            .orgId(1L)
            .deptId(2L)
            .billType("STANDARD")
            .amount(new BigDecimal("100.00"))
            .extFields(null)
            .build();

        assertThatThrownBy(() -> service.createBatch(List.of(missingExt)))
            .isInstanceOf(BizException.class);
        verify(customFieldApi).assertImportable(SalesDataResources.ORDER);
        verify(customFieldApi).validateBatchForCreate(SalesDataResources.ORDER, Collections.singletonList(null));
        verify(codeRuleApi, never()).next(any(), any());
        verify(repository, never()).saveAll(any());
    }
}
