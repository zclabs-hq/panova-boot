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

package cn.zclabs.panova.modules.system.application.service;

import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.dto.IdVersionDTO;
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionRegistry;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.LogDispatcher;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.log.OperationLogTestSupport;
import cn.zclabs.panova.modules.system.api.customfield.spi.CustomFieldEntityProvider;
import cn.zclabs.panova.modules.system.api.dict.SysDictApi;
import cn.zclabs.panova.modules.system.api.dict.dto.DictItemDTO;
import cn.zclabs.panova.modules.system.api.enums.CustomFieldType;
import cn.zclabs.panova.modules.system.application.assembler.SysCustomFieldDefAssembler;
import cn.zclabs.panova.modules.system.application.assembler.SysCustomFieldDefAssemblerImpl;
import cn.zclabs.panova.modules.system.application.dto.customfield.SysCustomFieldDefCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.customfield.SysCustomFieldDefStatusDTO;
import cn.zclabs.panova.modules.system.application.dto.customfield.SysCustomFieldDefUpdateDTO;
import cn.zclabs.panova.modules.system.controller.SysCustomFieldDefController;
import cn.zclabs.panova.modules.system.domain.entity.SysCustomFieldDef;
import cn.zclabs.panova.modules.system.domain.entity.SysDict;
import cn.zclabs.panova.modules.system.domain.entity.SysRole;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleFieldRule;
import cn.zclabs.panova.modules.system.domain.repository.SysCustomFieldDefRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysDictRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleFieldRuleRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleRepository;
import cn.zclabs.panova.modules.system.infrastructure.customfield.CustomFieldEntityRegistry;
import cn.zclabs.panova.modules.system.infrastructure.fieldpermission.FieldPermissionCatalog;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 自定义字段定义管理和七种字段类型的校验与转换测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
class SysCustomFieldDefServiceTest {

    /**
     * 演示实体编码
     */
    private static final String ENTITY_CODE = "sales.order";

    /**
     * 演示表格标识
     */
    private static final String TABLE_KEY = "workspace.sales.order";

    /**
     * 租户 ID 夹具
     */
    private static final Long TENANT_ID = 100L;

    /**
     * 实体注册表
     */
    private CustomFieldEntityRegistry registry;

    /**
     * 定义仓储替身
     */
    private SysCustomFieldDefRepository repository;

    /**
     * 角色字段规则仓储替身
     */
    private SysRoleFieldRuleRepository roleFieldRuleRepository;

    /**
     * 角色仓储替身
     */
    private SysRoleRepository roleRepository;

    /**
     * 字典仓储替身
     */
    private SysDictRepository dictRepository;

    /**
     * 字典对外接口替身
     */
    private SysDictApi dictApi;

    /**
     * 字段定义转换器
     */
    private SysCustomFieldDefAssembler assembler;

    /**
     * 被测自定义字段定义服务
     */
    private SysCustomFieldDefService defService;

    /**
     * 被测自定义字段对外接口实现
     */
    private SysCustomFieldApiService apiService;

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        source.setDefaultEncoding("UTF-8");
        new I18nUtils(source);

        CustomFieldEntityProvider provider = entityProvider(ENTITY_CODE, "data-resource.sales.order", TABLE_KEY);
        registry = new CustomFieldEntityRegistry(List.of(provider));
        repository = mock(SysCustomFieldDefRepository.class);
        roleFieldRuleRepository = mock(SysRoleFieldRuleRepository.class);
        roleRepository = mock(SysRoleRepository.class);
        dictRepository = mock(SysDictRepository.class);
        dictApi = mock(SysDictApi.class);
        assembler = new SysCustomFieldDefAssemblerImpl();
        OperationLogRecorder operationLog = OperationLogTestSupport.recorder(mock(LogDispatcher.class));
        FieldPermissionRegistry fieldPermissionRegistry = new FieldPermissionRegistry(List.of());
        FieldPermissionCatalog fieldPermissionCatalog = new FieldPermissionCatalog(
            fieldPermissionRegistry, registry, repository);
        defService = new SysCustomFieldDefService(
            registry, fieldPermissionRegistry, operationLog, repository, dictRepository,
            roleFieldRuleRepository, roleRepository,
            assembler, fieldPermissionCatalog);
        apiService = new SysCustomFieldApiService(
            registry, dictApi, FieldPermissionAuthorizer.ALLOW_ALL, fieldPermissionCatalog);
        WorkspaceTestSupport.enter(TENANT_ID);
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void registryRejectsDuplicateEntityCodeAndFindsByEntityOrTableKey() {
        CustomFieldEntityProvider first = entityProvider("sales.order", "data-resource.sales.order", "workspace.sales.order");
        CustomFieldEntityProvider duplicate = entityProvider("sales.order", "data-resource.sales.order", "workspace.other");

        assertThatThrownBy(() -> new CustomFieldEntityRegistry(List.of(first, duplicate)))
            .isInstanceOf(IllegalStateException.class);
        assertThat(registry.existsEntityCode(ENTITY_CODE)).isTrue();
        assertThat(registry.findByTableKey(TABLE_KEY)).isPresent();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "Season",
        "1season",
        "a",
        "season-name",
        "ext.season",
        "season'; DROP TABLE sls_order;--",
        "a_really_long_custom_field_key_exceeding_forty_nine_chars"
    })
    void createDtoValidationRejectsIllegalOrInjectionFieldKeys(String invalidFieldKey) {
        SysCustomFieldDefCreateDTO dto = validCreateDTO(invalidFieldKey, CustomFieldType.TEXT);

        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            assertThat(validator.validate(dto))
                .anySatisfy(violation -> assertThat(violation.getPropertyPath().toString()).isEqualTo("fieldKey"));
        }
    }

    @Test
    void createValidatesEntityDictSelectAndPlatformWorkspace() {
        // 平台工作区禁止维护自定义字段
        WorkspaceTestSupport.enter(null);
        SysCustomFieldDefCreateDTO dto = validCreateDTO("season", CustomFieldType.TEXT);
        assertThatThrownBy(() -> defService.create(dto))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getMessageKey())
            .isEqualTo("common.workspace.tenant-required");

        WorkspaceTestSupport.enter(TENANT_ID);
        // 未注册实体拒绝
        SysCustomFieldDefCreateDTO unknownEntity = validCreateDTO("season", CustomFieldType.TEXT);
        unknownEntity.setEntityCode("unknown.entity");
        assertThatThrownBy(() -> defService.create(unknownEntity))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getMessageKey())
            .isEqualTo("system.custom-field.entity.invalid");

        // DICT 类型字典不存在拒绝
        SysCustomFieldDefCreateDTO badDict = validCreateDTO("channel", CustomFieldType.DICT);
        badDict.setDictCode("missing_dict");
        assertThatThrownBy(() -> defService.create(badDict))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getMessageKey())
            .isEqualTo("system.custom-field.dict.invalid");

        // SELECT 类型无选项拒绝
        SysCustomFieldDefCreateDTO badSelect = validCreateDTO("level", CustomFieldType.SELECT);
        badSelect.setOptions(List.of());
        assertThatThrownBy(() -> defService.create(badSelect))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getMessageKey())
            .isEqualTo("system.custom-field.options.required");

        // 已停用字典同样拒绝关联
        when(dictRepository.findByCode("disabled_dict"))
            .thenReturn(SysDict.builder().code("disabled_dict").status(CommonStatus.DISABLED.getCode()).build());
        SysCustomFieldDefCreateDTO disabledDict = validCreateDTO("disabled_channel", CustomFieldType.DICT);
        disabledDict.setDictCode("disabled_dict");
        assertThatThrownBy(() -> defService.create(disabledDict))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getMessageKey())
            .isEqualTo("system.custom-field.dict.invalid");

        // 合法已启用 DICT 字段创建成功并清理 options
        when(dictRepository.findByCode("sales_bill_type"))
            .thenReturn(SysDict.builder().code("sales_bill_type").status(CommonStatus.ENABLED.getCode()).build());
        SysCustomFieldDefCreateDTO okDict = validCreateDTO("channel", CustomFieldType.DICT);
        okDict.setDictCode("sales_bill_type");
        okDict.setOptions(List.of("ignored"));
        defService.create(okDict);

        ArgumentCaptor<SysCustomFieldDef> saved = ArgumentCaptor.forClass(SysCustomFieldDef.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getDictCode()).isEqualTo("sales_bill_type");
        assertThat(saved.getValue().getOptions()).isNull();
        assertThat(saved.getValue().getStatus()).isEqualTo(CommonStatus.ENABLED.getCode());
    }

    @Test
    void updatePreservesImmutableFieldKeyAndClearsUnusedTypeConfig() {
        SysCustomFieldDef existing = def("season", "季节", CustomFieldType.SELECT, false);
        existing.setId(10L);
        existing.setVersion(1);
        existing.setOptions(List.of("春", "夏"));
        existing.setSort(5);
        when(repository.findById(10L)).thenReturn(existing);
        when(repository.update(any())).thenReturn(true);

        SysCustomFieldDefUpdateDTO updateDTO = new SysCustomFieldDefUpdateDTO();
        updateDTO.setId(10L);
        updateDTO.setVersion(1);
        updateDTO.setLabel("销售季节");
        updateDTO.setFieldType(CustomFieldType.TEXT);
        updateDTO.setOptions(List.of("残留选项"));
        updateDTO.setDictCode("sales_bill_type");
        updateDTO.setRequired(true);
        updateDTO.setShowInTable(true);
        updateDTO.setFilterable(true);
        defService.update(updateDTO);

        ArgumentCaptor<SysCustomFieldDef> updated = ArgumentCaptor.forClass(SysCustomFieldDef.class);
        verify(repository).update(updated.capture());
        assertThat(updated.getValue().getEntityCode()).isEqualTo(ENTITY_CODE);
        assertThat(updated.getValue().getFieldKey()).isEqualTo("season");
        assertThat(updated.getValue().getDictCode()).isNull();
        assertThat(updated.getValue().getOptions()).isNull();
    }

    @Test
    void validateForCreateConvertsAllSevenTypesAndRejectsUnknownKeys() {
        SysCustomFieldDef textDef = def("note", "备注", CustomFieldType.TEXT, true);
        SysCustomFieldDef numberDef = def("qty", "数量", CustomFieldType.NUMBER, true);
        SysCustomFieldDef decimalDef = def("rate", "折扣率", CustomFieldType.DECIMAL, false);
        SysCustomFieldDef dateDef = def("delivery_date", "交货日期", CustomFieldType.DATE, true);
        SysCustomFieldDef boolDef = def("is_urgent", "加急", CustomFieldType.BOOLEAN, false);
        SysCustomFieldDef selectDef = def("season", "季节", CustomFieldType.SELECT, true);
        selectDef.setOptions(List.of("SPRING", "AUTUMN"));
        SysCustomFieldDef dictDef = def("channel", "渠道", CustomFieldType.DICT, true);
        dictDef.setDictCode("sales_channel");

        when(repository.findEnabledByEntityCode(ENTITY_CODE))
            .thenReturn(List.of(textDef, numberDef, decimalDef, dateDef, boolDef, selectDef, dictDef));
        DictItemDTO enabledItem = new DictItemDTO();
        enabledItem.setValue("ONLINE");
        when(dictApi.listByCode("sales_channel")).thenReturn(List.of(enabledItem));

        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("note", "定制包装");
        raw.put("qty", "42");
        raw.put("rate", "0.85");
        raw.put("delivery_date", LocalDate.of(2026, 12, 20));
        raw.put("is_urgent", "true");
        raw.put("season", "SPRING");
        raw.put("channel", "ONLINE");

        Map<String, Object> normalized = apiService.validateForCreate(ENTITY_CODE, raw);

        assertThat(normalized).containsOnlyKeys("note", "qty", "rate", "delivery_date", "is_urgent", "season", "channel");
        assertThat(normalized.get("note")).isEqualTo("定制包装");
        assertThat(normalized.get("qty")).isEqualTo(42L);
        assertThat(normalized.get("rate")).isEqualTo(new BigDecimal("0.85"));
        assertThat(normalized.get("delivery_date")).isEqualTo("2026-12-20");
        assertThat(normalized.get("is_urgent")).isEqualTo(Boolean.TRUE);
        assertThat(normalized.get("season")).isEqualTo("SPRING");
        assertThat(normalized.get("channel")).isEqualTo("ONLINE");

        raw.put("unknown_key", "x");
        assertThatThrownBy(() -> apiService.validateForCreate(ENTITY_CODE, raw))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getResultCode()).isEqualTo(ResultCode.DATA_PERMISSION_DENIED));
    }

    @Test
    void validateForCreateRejectsMissingRequiredAndInvalidTypeValues() {
        // 必填缺失
        SysCustomFieldDef requiredText = def("customer_code", "客户编码", CustomFieldType.TEXT, true);
        when(repository.findEnabledByEntityCode(ENTITY_CODE)).thenReturn(List.of(requiredText));
        assertThatThrownBy(() -> apiService.validateForCreate(ENTITY_CODE, Map.of("customer_code", "   ")))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getMessageKey())
            .isEqualTo("system.custom-field.value.required");

        // TEXT 超长
        assertThatThrownBy(() -> apiService.validateForCreate(
            ENTITY_CODE, Map.of("customer_code", "x".repeat(SysCustomFieldDef.MAX_TEXT_LENGTH + 1))))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getMessageKey())
            .isEqualTo("system.custom-field.value.text-too-long");

        // NUMBER 拒绝小数
        when(repository.findEnabledByEntityCode(ENTITY_CODE))
            .thenReturn(List.of(def("qty", "数量", CustomFieldType.NUMBER, false)));
        assertThatThrownBy(() -> apiService.validateForCreate(ENTITY_CODE, Map.of("qty", "12.5")))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getMessageKey())
            .isEqualTo("system.custom-field.value.invalid");

        // DECIMAL 拒绝非数字及超大指数/精度文本
        when(repository.findEnabledByEntityCode(ENTITY_CODE))
            .thenReturn(List.of(def("rate", "折扣", CustomFieldType.DECIMAL, false)));
        assertThatThrownBy(() -> apiService.validateForCreate(ENTITY_CODE, Map.of("rate", "not-a-number")))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getMessageKey())
            .isEqualTo("system.custom-field.value.invalid");
        assertThatThrownBy(() -> apiService.validateForCreate(ENTITY_CODE, Map.of("rate", "1e999999")))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getMessageKey())
            .isEqualTo("system.custom-field.value.invalid");
        assertThatThrownBy(() -> apiService.validateForCreate(ENTITY_CODE, Map.of("rate", "1e-999999")))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getMessageKey())
            .isEqualTo("system.custom-field.value.invalid");
        assertThatThrownBy(() -> apiService.validateForCreate(ENTITY_CODE, Map.of("rate", "9".repeat(70))))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getMessageKey())
            .isEqualTo("system.custom-field.value.invalid");

        // DATE 拒绝非法日期
        when(repository.findEnabledByEntityCode(ENTITY_CODE))
            .thenReturn(List.of(def("delivery_date", "交货日", CustomFieldType.DATE, false)));
        assertThatThrownBy(() -> apiService.validateForCreate(ENTITY_CODE, Map.of("delivery_date", "2026/12/06")))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getMessageKey())
            .isEqualTo("system.custom-field.value.invalid");

        // BOOLEAN 拒绝非布尔文本
        when(repository.findEnabledByEntityCode(ENTITY_CODE))
            .thenReturn(List.of(def("is_urgent", "加急", CustomFieldType.BOOLEAN, false)));
        assertThatThrownBy(() -> apiService.validateForCreate(ENTITY_CODE, Map.of("is_urgent", "yes")))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getMessageKey())
            .isEqualTo("system.custom-field.value.invalid");

        // SELECT 拒绝未预设选项
        SysCustomFieldDef selectDef = def("season", "季节", CustomFieldType.SELECT, false);
        selectDef.setOptions(List.of("SPRING", "SUMMER"));
        when(repository.findEnabledByEntityCode(ENTITY_CODE)).thenReturn(List.of(selectDef));
        assertThatThrownBy(() -> apiService.validateForCreate(ENTITY_CODE, Map.of("season", "WINTER")))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getMessageKey())
            .isEqualTo("system.custom-field.value.invalid");

        // DICT 拒绝未启用或不存在字典项
        SysCustomFieldDef dictDef = def("channel", "渠道", CustomFieldType.DICT, false);
        dictDef.setDictCode("sales_channel");
        when(repository.findEnabledByEntityCode(ENTITY_CODE)).thenReturn(List.of(dictDef));
        when(dictApi.listByCode("sales_channel")).thenReturn(List.of());
        assertThatThrownBy(() -> apiService.validateForCreate(ENTITY_CODE, Map.of("channel", "OFFLINE")))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getMessageKey())
            .isEqualTo("system.custom-field.value.invalid");
    }

    @Test
    void reusesEmptyValuesForOptionalColumnsAndStillChecksRequiredFields() {
        List<Map<String, Object>> rows = Collections.nCopies(500, null);
        when(repository.findEnabledByEntityCode(ENTITY_CODE))
            .thenReturn(List.of(def("memo", "备注", CustomFieldType.TEXT, false)));
        var normalized = apiService.validateBatchForCreate(ENTITY_CODE, rows);
        assertThat(normalized.getFirst()).isEmpty();
        assertThat(normalized).hasSize(500).allSatisfy(row -> assertThat(row).isSameAs(normalized.getFirst()));
        verify(repository).findEnabledByEntityCode(ENTITY_CODE);

        when(repository.findEnabledByEntityCode(ENTITY_CODE))
            .thenReturn(List.of(def("memo", "备注", CustomFieldType.TEXT, true)));
        assertThatThrownBy(() -> apiService.validateBatchForCreate(ENTITY_CODE, rows))
            .isInstanceOfSatisfying(BizException.class, ex ->
                assertThat(ex.getMessageKey()).isEqualTo("system.custom-field.value.required"));
    }

    @Test
    void validatesBatchWithOneDefinitionReadAndOneReadPerDictionary() {
        SysCustomFieldDef field = def("channel", "渠道", CustomFieldType.DICT, true);
        field.setDictCode("sales_channel");
        when(repository.findEnabledByEntityCode(ENTITY_CODE)).thenReturn(List.of(field));
        DictItemDTO item = new DictItemDTO();
        item.setValue("ONLINE");
        when(dictApi.listByCode("sales_channel")).thenReturn(List.of(item));

        List<Map<String, Object>> rows = Collections.nCopies(100, Map.of("channel", "ONLINE"));
        assertThat(apiService.validateBatchForCreate(ENTITY_CODE, rows)).isEqualTo(rows);
        verify(repository).findEnabledByEntityCode(ENTITY_CODE);
        verify(dictApi).listByCode("sales_channel");

        assertThatThrownBy(() -> apiService.validateBatchForCreate(ENTITY_CODE, Arrays.asList(rows.getFirst(), null)))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getMessageKey())
            .isEqualTo("system.custom-field.value.required");
    }

    @Test
    void mergeForUpdatePreservesUntouchedAndRejectsRestrictedOrUnknownKeys() {
        SysCustomFieldDef editableOpt = def("project_no", "项目编号", CustomFieldType.TEXT, false);
        editableOpt.setPermissionControlled(true);
        SysCustomFieldDef editableReq = def("contract_type", "合同类型", CustomFieldType.TEXT, true);
        editableReq.setPermissionControlled(true);
        SysCustomFieldDef readOnlyDef = def("channel_tag", "渠道标签", CustomFieldType.TEXT, false);
        readOnlyDef.setPermissionControlled(true);
        SysCustomFieldDef hiddenDef = def("purchase_cost", "采购成本", CustomFieldType.DECIMAL, false);
        hiddenDef.setPermissionControlled(true);

        when(repository.findEnabledByEntityCode(ENTITY_CODE))
            .thenReturn(List.of(editableOpt, editableReq, readOnlyDef, hiddenDef));
        FieldPermissionRegistry fpRegistry = new FieldPermissionRegistry(List.of());
        FieldPermissionCatalog catalog = new FieldPermissionCatalog(fpRegistry, registry, repository);
        FieldPermissionAuthorizer authorizer = resource -> Map.of(
            "ext.project_no", FieldPermissionLevel.EDITABLE,
            "ext.contract_type", FieldPermissionLevel.EDITABLE,
            "ext.channel_tag", FieldPermissionLevel.READ_ONLY,
            "ext.purchase_cost", FieldPermissionLevel.HIDDEN);
        SysCustomFieldApiService securedApi = new SysCustomFieldApiService(registry, dictApi, authorizer, catalog);

        Map<String, Object> existing = new LinkedHashMap<>();
        existing.put("project_no", "P-1");
        existing.put("contract_type", "STD");
        existing.put("channel_tag", "VIP");
        existing.put("purchase_cost", new BigDecimal("99.50"));
        existing.put("disabled_legacy", "OLD");

        // 显式 null 仅清空可编辑的可选键，其余只读、隐藏与历史值完整保留
        Map<String, Object> patch = new LinkedHashMap<>();
        patch.put("project_no", null);
        Map<String, Object> merged = securedApi.mergeForUpdate(ENTITY_CODE, existing, patch);
        assertThat(merged)
            .doesNotContainKey("project_no")
            .containsEntry("contract_type", "STD")
            .containsEntry("channel_tag", "VIP")
            .containsEntry("purchase_cost", new BigDecimal("99.50"))
            .containsEntry("disabled_legacy", "OLD");
        assertThat(existing).containsKey("project_no");

        // 必填键不能清空
        Map<String, Object> clearReq = new LinkedHashMap<>();
        clearReq.put("contract_type", null);
        assertThatThrownBy(() -> securedApi.mergeForUpdate(ENTITY_CODE, existing, clearReq))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getMessageKey())
            .isEqualTo("system.custom-field.value.required");

        // 提交隐藏键（含显式 null）或未知键均拒绝，且错误提示不回显隐藏字段名称
        for (String blockedKey : List.of("purchase_cost", "channel_tag", "disabled_legacy", "unknown_key")) {
            Map<String, Object> blockedPatch = new LinkedHashMap<>();
            blockedPatch.put(blockedKey, null);
            assertThatThrownBy(() -> securedApi.mergeForUpdate(ENTITY_CODE, existing, blockedPatch))
                .isInstanceOf(BizException.class)
                .satisfies(ex -> {
                    BizException biz = (BizException) ex;
                    assertThat(biz.getResultCode()).isEqualTo(ResultCode.DATA_PERMISSION_DENIED);
                    assertThat(biz.getMessageKey()).isEqualTo("system.custom-field.value.not-editable");
                });
        }
    }

    @Test
    void createAndUpdateRejectEveryUnwritableKeyEvenWhenNull() {
        SysCustomFieldDef hidden = def("secret", "成本", CustomFieldType.TEXT, false);
        SysCustomFieldDef missing = def("missing", "缺少权限的字段", CustomFieldType.TEXT, false);
        SysCustomFieldDef readOnly = def("summary", "摘要", CustomFieldType.TEXT, false);
        List<SysCustomFieldDef> defs = List.of(hidden, missing, readOnly);
        defs.forEach(def -> def.setPermissionControlled(true));
        when(repository.findEnabledByEntityCode(ENTITY_CODE)).thenReturn(defs);
        FieldPermissionCatalog catalog = new FieldPermissionCatalog(
            new FieldPermissionRegistry(List.of()), registry, repository);
        SysCustomFieldApiService secured = new SysCustomFieldApiService(registry, dictApi,
            resource -> Map.of("ext.secret", FieldPermissionLevel.HIDDEN, "ext.summary", FieldPermissionLevel.READ_ONLY),
            catalog);

        for (String key : List.of("missing", "summary", "secret", "unknown")) {
            Map<String, Object> values = new LinkedHashMap<>();
            values.put(key, null);
            assertThatThrownBy(() -> secured.validateForCreate(ENTITY_CODE, values))
                .isInstanceOfSatisfying(BizException.class, ex ->
                    assertThat(ex.getResultCode()).isEqualTo(ResultCode.DATA_PERMISSION_DENIED));
            assertThatThrownBy(() -> secured.mergeForUpdate(ENTITY_CODE, Map.of(), values))
                .isInstanceOf(BizException.class);
        }
        when(repository.findEnabledByEntityCode(ENTITY_CODE)).thenReturn(List.of());
        assertThatThrownBy(() -> secured.validateBatchForCreate(ENTITY_CODE, List.of(Map.of("unknown", "x"))))
            .isInstanceOf(BizException.class);
    }

    @Test
    void blankTextCannotClearAnExistingValue() {
        when(repository.findEnabledByEntityCode(ENTITY_CODE))
            .thenReturn(List.of(def("memo", "备注", CustomFieldType.TEXT, false)));
        Map<String, Object> existing = Map.of("memo", "原值");
        assertThatThrownBy(() -> apiService.mergeForUpdate(ENTITY_CODE, existing, Map.of("memo", "   ")))
            .isInstanceOfSatisfying(BizException.class, ex ->
                assertThat(ex.getMessageKey()).isEqualTo("system.custom-field.value.invalid"));
        assertThat(apiService.mergeForUpdate(ENTITY_CODE, existing, Map.of())).isEqualTo(existing);
    }

    @Test
    void importGuardStillBlocksWhenRequiredFieldIsNotWritableForSupportedEntity() {
        CustomFieldEntityProvider importableProvider = new CustomFieldEntityProvider() {
            @Override
            public String entityCode() {
                return "test.importable";
            }

            @Override
            public String labelKey() {
                return "test.importable.label";
            }

            @Override
            public String tableKey() {
                return "test.importable.table";
            }

            @Override
            public boolean supportsCustomFieldImport() {
                return true;
            }
        };
        CustomFieldEntityRegistry importableRegistry = new CustomFieldEntityRegistry(List.of(importableProvider));
        SysCustomFieldDef requiredDef = def("cost_center", "成本中心", CustomFieldType.TEXT, true);
        requiredDef.setEntityCode("test.importable");
        requiredDef.setPermissionControlled(true);
        when(repository.findEnabledByEntityCode("test.importable")).thenReturn(List.of(requiredDef));

        FieldPermissionRegistry fpRegistry = new FieldPermissionRegistry(List.of());
        FieldPermissionCatalog catalog = new FieldPermissionCatalog(fpRegistry, importableRegistry, repository);
        FieldPermissionAuthorizer readOnlyAuth = resource -> Map.of("ext.cost_center", FieldPermissionLevel.READ_ONLY);
        SysCustomFieldApiService securedApi = new SysCustomFieldApiService(
            importableRegistry, dictApi, readOnlyAuth, catalog);

        assertThatThrownBy(() -> securedApi.assertImportable("test.importable"))
            .isInstanceOfSatisfying(BizException.class, ex ->
                assertThat(ex.getMessageKey()).isEqualTo("system.custom-field.import.required-unsupported"));
    }

    @Test
    void validatesOptionsBoundsAndRemoveIdsConstraints() throws Exception {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            SysCustomFieldDefCreateDTO createDTO = validCreateDTO("options_field", CustomFieldType.SELECT);
            createDTO.setOptions(IntStream.range(0, 101).mapToObj(i -> "opt" + i).toList());
            assertThat(validator.validate(createDTO))
                .extracting(ConstraintViolation::getMessageTemplate)
                .contains("{system.custom-field.validation.options.size}");

            SysCustomFieldDefUpdateDTO updateDTO = new SysCustomFieldDefUpdateDTO();
            updateDTO.setId(1L);
            updateDTO.setVersion(0);
            updateDTO.setLabel("选项");
            updateDTO.setFieldType(CustomFieldType.SELECT);
            updateDTO.setOptions(List.of("x".repeat(129)));
            updateDTO.setRequired(false);
            updateDTO.setShowInTable(true);
            updateDTO.setFilterable(true);
            updateDTO.setSort(0);
            assertThat(validator.validate(updateDTO))
                .extracting(ConstraintViolation::getMessageTemplate)
                .contains("{system.custom-field.validation.option.size}");

            SysCustomFieldDefController controller = new SysCustomFieldDefController(defService);
            Method removeMethod = SysCustomFieldDefController.class.getMethod("remove", List.class);
            assertThat(validator.forExecutables()
                .validateParameters(controller, removeMethod, new Object[]{List.of()}))
                .extracting(ConstraintViolation::getMessageTemplate)
                .contains("{system.custom-field.validation.ids.required}");
            assertThat(validator.forExecutables()
                .validateParameters(controller, removeMethod, new Object[]{Arrays.asList(new IdVersionDTO(1L, 0), null)}))
                .extracting(ConstraintViolation::getMessageTemplate)
                .contains("{system.custom-field.validation.id-item.required}");
            Set<ConstraintViolation<SysCustomFieldDefController>> tooManyIds = validator.forExecutables()
                .validateParameters(controller, removeMethod,
                    new Object[]{IntStream.range(0, 101).mapToObj(i -> new IdVersionDTO((long) i, 0)).toList()});
            assertThat(tooManyIds)
                .extracting(ConstraintViolation::getMessageTemplate)
                .contains("{system.custom-field.validation.ids.size}");
        }
    }

    @Test
    void enforcesPermissionControlledSwitchLifecycleGuardsAndHistoricalKeyReuse() {
        String permissionEntity = "test.custom-field.permission";
        String permissionTable = "test.custom-field.permission.table";
        CustomFieldEntityProvider historicalProvider = new CustomFieldEntityProvider() {
            @Override
            public String entityCode() {
                return permissionEntity;
            }

            @Override
            public String labelKey() {
                return "data-resource.sales.order";
            }

            @Override
            public String tableKey() {
                return permissionTable;
            }

            @Override
            public boolean hasStoredFieldValue(String fieldKey) {
                return "legacy_cost".equals(fieldKey);
            }
        };
        CustomFieldEntityRegistry customRegistry = new CustomFieldEntityRegistry(List.of(historicalProvider));
        FieldPermissionRegistry unsupportedRegistry = new FieldPermissionRegistry(List.of());
        FieldPermissionRegistry supportedRegistry = new FieldPermissionRegistry(
            List.of(PermissionSupportedVO.class));
        OperationLogRecorder operationLog = OperationLogTestSupport.recorder(mock(LogDispatcher.class));

        // 1. 实体未接入字段权限时禁止开启开关，同时阻止复用有历史值的字段键
        SysCustomFieldDefService unsupportedService = new SysCustomFieldDefService(
            customRegistry, unsupportedRegistry, operationLog, repository, dictRepository,
            roleFieldRuleRepository, roleRepository, assembler,
            new FieldPermissionCatalog(unsupportedRegistry, customRegistry, repository));
        SysCustomFieldDefCreateDTO enableUnsupported = validCreateDTO("secret_cost", CustomFieldType.TEXT);
        enableUnsupported.setEntityCode(permissionEntity);
        enableUnsupported.setPermissionControlled(true);
        assertThatThrownBy(() -> unsupportedService.create(enableUnsupported))
            .isInstanceOfSatisfying(BizException.class, ex -> {
                assertThat(ex.getResultCode()).isEqualTo(ResultCode.BAD_REQUEST);
                assertThat(ex.getMessageKey()).isEqualTo("system.custom-field.permission-controlled.unsupported");
            });

        SysCustomFieldDefCreateDTO reuseLegacy = validCreateDTO("legacy_cost", CustomFieldType.TEXT);
        reuseLegacy.setEntityCode(permissionEntity);
        assertThatThrownBy(() -> unsupportedService.create(reuseLegacy))
            .isInstanceOfSatisfying(BizException.class, ex ->
                assertThat(ex.getMessageKey()).isEqualTo("system.custom-field.field-key.historical-data-exists"));

        // 2. 支持字段权限的实体在缺少 sys:role:field-rule:save 时拒绝开启、切换状态与删除受控定义
        SysCustomFieldDefService supportedService = new SysCustomFieldDefService(
            customRegistry, supportedRegistry, operationLog, repository, dictRepository,
            roleFieldRuleRepository, roleRepository, assembler,
            new FieldPermissionCatalog(supportedRegistry, customRegistry, repository));
        SysCustomFieldDef controlled = def("secret_cost", "底价", CustomFieldType.DECIMAL, false);
        controlled.setEntityCode(permissionEntity);
        controlled.setId(88L);
        controlled.setVersion(2);
        controlled.setPermissionControlled(true);
        when(repository.findById(88L)).thenReturn(controlled);
        when(repository.findByIds(List.of(88L))).thenReturn(List.of(controlled));

        try (MockedStatic<StpUtil> stp = org.mockito.Mockito.mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.hasPermission("sys:role:field-rule:save")).thenReturn(false);
            assertThatThrownBy(() -> supportedService.create(enableUnsupported))
                .isInstanceOfSatisfying(BizException.class, ex -> {
                    assertThat(ex.getResultCode()).isEqualTo(ResultCode.API_PERMISSION_DENIED);
                    assertThat(ex.getMessageKey()).isEqualTo("system.custom-field.permission-controlled.forbidden");
                });
            assertThatThrownBy(() -> supportedService.updateStatus(88L, new SysCustomFieldDefStatusDTO(0, 2)))
                .isInstanceOfSatisfying(BizException.class, ex ->
                    assertThat(ex.getResultCode()).isEqualTo(ResultCode.API_PERMISSION_DENIED));
            assertThatThrownBy(() -> supportedService.removeWithVersions(List.of(new IdVersionDTO(88L, 2))))
                .isInstanceOfSatisfying(BizException.class, ex ->
                    assertThat(ex.getResultCode()).isEqualTo(ResultCode.API_PERMISSION_DENIED));

            // 3. 即使具备权限，仍存在显式角色规则引用时禁止关闭开关或删除已停用定义
            stp.when(() -> StpUtil.hasPermission("sys:role:field-rule:save")).thenReturn(true);
            controlled.setStatus(CommonStatus.DISABLED.getCode());
            SysRole role = new SysRole();
            role.setId(5L);
            role.setName("销售员");
            when(roleFieldRuleRepository.findByResourceFields(Map.of(permissionEntity, Set.of("ext.secret_cost"))))
                .thenReturn(List.of(SysRoleFieldRule.of(5L, permissionEntity, "ext.secret_cost", "HIDDEN")));
            when(roleRepository.findByIds(List.of(5L))).thenReturn(List.of(role));

            SysCustomFieldDefUpdateDTO toggleOff = new SysCustomFieldDefUpdateDTO();
            toggleOff.setId(88L);
            toggleOff.setVersion(2);
            toggleOff.setLabel("底价");
            toggleOff.setFieldType(CustomFieldType.DECIMAL);
            toggleOff.setRequired(false);
            toggleOff.setShowInTable(true);
            toggleOff.setFilterable(true);
            toggleOff.setPermissionControlled(false);
            assertThatThrownBy(() -> supportedService.update(toggleOff))
                .isInstanceOfSatisfying(BizException.class, ex ->
                    assertThat(ex.getMessageKey()).isEqualTo("system.custom-field.permission-rules.in-use"));
            assertThatThrownBy(() -> supportedService.removeWithVersions(List.of(new IdVersionDTO(88L, 2))))
                .isInstanceOfSatisfying(BizException.class, ex ->
                    assertThat(ex.getMessageKey()).isEqualTo("system.custom-field.permission-rules.in-use"));

            // 4. 版本过期时拒绝启停与删除
            assertThatThrownBy(() -> supportedService.updateStatus(88L, new SysCustomFieldDefStatusDTO(1, 1)))
                .isInstanceOfSatisfying(BizException.class, ex ->
                    assertThat(ex.getResultCode()).isEqualTo(ResultCode.CONCURRENT_UPDATE));
            assertThatThrownBy(() -> supportedService.removeWithVersions(List.of(new IdVersionDTO(88L, 1))))
                .isInstanceOfSatisfying(BizException.class, ex ->
                    assertThat(ex.getResultCode()).isEqualTo(ResultCode.CONCURRENT_UPDATE));
        }
    }

    @Test
    void removeChecksAllReferencesOnceIncludingDisabledFieldsWithHistoricalRules() {
        List<SysCustomFieldDef> defs = IntStream.rangeClosed(1, 10).mapToObj(id -> {
            SysCustomFieldDef def = def("key" + id, "字段" + id, CustomFieldType.TEXT, false);
            def.setId((long) id);
            def.setVersion(0);
            def.setPermissionControlled(false);
            return def;
        }).toList();
        SysCustomFieldDef archived = defs.getLast();
        archived.setEntityCode("purchase.order");
        archived.setFieldKey("key1");
        archived.setStatus(CommonStatus.DISABLED.getCode());
        when(repository.findByIds(defs.stream().map(SysCustomFieldDef::getId).toList())).thenReturn(defs.reversed());
        when(roleFieldRuleRepository.findByResourceFields(any()))
            .thenReturn(List.of(SysRoleFieldRule.of(5L, "purchase.order", "ext.key1", "HIDDEN")));
        List<IdVersionDTO> items = defs.reversed().stream().map(def -> new IdVersionDTO(def.getId(), 0)).toList();

        assertThatThrownBy(() -> defService.removeWithVersions(items))
            .isInstanceOfSatisfying(BizException.class, ex -> {
                assertThat(ex.getMessageKey()).isEqualTo("system.custom-field.permission-rules.in-use");
                assertThat(ex.getMessageArgs()).containsExactly("字段10", "5");
            });
        verify(roleFieldRuleRepository).findByResourceFields(Map.of(
            ENTITY_CODE, Set.of("ext.key1", "ext.key2", "ext.key3", "ext.key4", "ext.key5",
                "ext.key6", "ext.key7", "ext.key8", "ext.key9"),
            "purchase.order", Set.of("ext.key1")));
        verify(repository, never()).removeByIdAndVersion(any(), any());
    }

    @Test
    void removeWritesInIdOrderAndRejectsConcurrentChange() {
        assertThatThrownBy(() -> defService.removeWithVersions(List.of(new IdVersionDTO(1L, 0), new IdVersionDTO(1L, 1))))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("common.id.duplicate"));
        SysCustomFieldDef first = def("season", "季节", CustomFieldType.TEXT, false);
        first.setId(1L);
        first.setVersion(0);
        SysCustomFieldDef second = def("region", "大区", CustomFieldType.TEXT, false);
        second.setId(2L);
        second.setVersion(3);
        when(repository.findByIds(List.of(1L, 2L))).thenReturn(List.of(second, first));
        when(repository.removeByIdAndVersion(1L, 0)).thenReturn(true);
        when(repository.removeByIdAndVersion(2L, 3)).thenReturn(false);

        assertThatThrownBy(() -> defService.removeWithVersions(List.of(new IdVersionDTO(2L, 3), new IdVersionDTO(1L, 0))))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getResultCode()).isEqualTo(ResultCode.CONCURRENT_UPDATE));
        var order = inOrder(roleFieldRuleRepository, repository);
        order.verify(roleFieldRuleRepository).findByResourceFields(Map.of(ENTITY_CODE, Set.of("ext.region", "ext.season")));
        order.verify(repository).removeByIdAndVersion(1L, 0);
        order.verify(repository).removeByIdAndVersion(2L, 3);
    }

    /**
     * 自定义字段权限测试用受控资源夹具
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    @cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionResource(
        resourceCode = "test.custom-field.permission",
        labelKey = "data-resource.sales.order",
        tableKey = "test.custom-field.permission.table")
    private static final class PermissionSupportedVO {

        /** 金额字段 */
        @cn.zclabs.panova.infrastructure.fieldpermission.FieldProtected(labelKey = "sales.order.export.amount")
        private String amount;
    }

    private static SysCustomFieldDefCreateDTO validCreateDTO(String fieldKey, CustomFieldType fieldType) {
        SysCustomFieldDefCreateDTO dto = new SysCustomFieldDefCreateDTO();
        dto.setEntityCode(ENTITY_CODE);
        dto.setFieldKey(fieldKey);
        dto.setLabel("测试字段");
        dto.setFieldType(fieldType);
        dto.setRequired(false);
        dto.setShowInTable(true);
        dto.setFilterable(true);
        dto.setSort(0);
        return dto;
    }

    private static SysCustomFieldDef def(String fieldKey, String label, CustomFieldType type, boolean required) {
        SysCustomFieldDef def = new SysCustomFieldDef();
        def.setEntityCode(ENTITY_CODE);
        def.setFieldKey(fieldKey);
        def.setLabel(label);
        def.setFieldType(type);
        def.setRequired(required);
        def.setStatus(CommonStatus.ENABLED.getCode());
        return def;
    }

    private static CustomFieldEntityProvider entityProvider(String entityCode, String labelKey, String tableKey) {
        return new CustomFieldEntityProvider() {
            @Override
            public String entityCode() {
                return entityCode;
            }

            @Override
            public String labelKey() {
                return labelKey;
            }

            @Override
            public String tableKey() {
                return tableKey;
            }
        };
    }
}
