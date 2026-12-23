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

package cn.zclabs.panova.infrastructure.fieldpermission;

import com.fasterxml.jackson.annotation.JsonProperty;
import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nTestSupport;
import cn.zclabs.panova.infrastructure.sensitive.UnmaskAuthorizer;
import cn.zclabs.panova.infrastructure.web.jackson.JacksonConfiguration;
import cn.zclabs.panova.modules.sales.domain.constants.SalesDataResources;
import cn.zclabs.panova.modules.sales.domain.constants.SalesTableKeys;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 字段级权限基础设施测试：注册表扫描、Jackson 3 动态序列化隐藏与写保护守卫
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
class FieldPermissionInfrastructureTest {

    /**
     * 初始化业务消息源以支持字段写保护异常文案读取
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @BeforeAll
    static void setUpI18n() {
        I18nTestSupport.initialize();
    }

    @Test
    void registryScansProductionSalesOrderResourceAndValidatesConstraints() {
        FieldPermissionRegistry registry = new FieldPermissionRegistry(
            FieldPermissionRegistry.findResourceTypes(List.of("cn.zclabs.panova.modules")));

        FieldPermissionRegistry.ResourceMetadata order = registry.findByCode(SalesDataResources.ORDER).orElseThrow();
        assertThat(order.labelKey()).isEqualTo("data-resource.sales.order");
        assertThat(order.tableKey()).isEqualTo(SalesTableKeys.ORDER);
        assertThat(registry.findByTableKey(SalesTableKeys.ORDER)).contains(order);
        assertThat(order.fields())
            .extracting(FieldPermissionRegistry.FieldMetadata::fieldKey)
            .containsExactly("billType", "amount", "remark");
        assertThat(order.fields())
            .allSatisfy(field -> assertThat(field.editable()).isTrue());

        // 重复资源编码、重复筛选表标识与缺少受控字段均应在启动阶段拒绝
        assertThatIllegalStateException()
            .isThrownBy(() -> new FieldPermissionRegistry(List.of(SampleFixtureVO.class, DuplicateFixtureVO.class)));
        assertThatIllegalStateException()
            .isThrownBy(() -> new FieldPermissionRegistry(List.of(TableBoundFixtureVO.class, DuplicateTableKeyFixtureVO.class)));
        assertThatIllegalStateException()
            .isThrownBy(() -> new FieldPermissionRegistry(List.of(EmptyFixtureVO.class)));
    }

    @Test
    void serializerModifierHidesOnlyHiddenProtectedFieldsDynamicallyAcrossUsers() {
        AtomicReference<Map<String, FieldPermissionLevel>> currentLevels = new AtomicReference<>(Map.of(
            "amount", FieldPermissionLevel.HIDDEN,
            "remark", FieldPermissionLevel.READ_ONLY));
        FieldPermissionAuthorizer authorizer = resourceCode -> currentLevels.get();
        JsonMapper mapper = buildConfiguredMapper(authorizer);

        SampleFixtureVO sample = new SampleFixtureVO("SO-001", new BigDecimal("1880.50"), "普通备注", null);
        JsonNode restricted = mapper.readTree(mapper.writeValueAsString(sample));
        assertThat(restricted.get("code").asString()).isEqualTo("SO-001");
        assertThat(restricted.get("amount").isNull()).isTrue();
        assertThat(restricted.get("remark").asString()).isEqualTo("普通备注");
        // 未标注 @FieldProtected 的空字符串仍走全局空值规则输出空串
        assertThat(restricted.get("plainNote").asString()).isEmpty();

        // 同一 JsonMapper 在权限切换为 HIDDEN（且原值为 null）或恢复 EDITABLE 时动态生效
        currentLevels.set(Map.of("remark", FieldPermissionLevel.HIDDEN));
        SampleFixtureVO nullRemark = new SampleFixtureVO("SO-002", new BigDecimal("99.00"), null, null);
        JsonNode hiddenNull = mapper.readTree(mapper.writeValueAsString(nullRemark));
        assertThat(hiddenNull.get("amount").decimalValue()).isEqualByComparingTo("99.00");
        assertThat(hiddenNull.get("remark").isNull()).isTrue();

        currentLevels.set(Map.of());
        JsonNode restored = mapper.readTree(mapper.writeValueAsString(sample));
        assertThat(restored.get("amount").decimalValue()).isEqualByComparingTo("1880.50");
        assertThat(restored.get("remark").asString()).isEqualTo("普通备注");
    }

    @Test
    void writeGuardRejectsReadOnlyAndHiddenChangesWhileAllowingEditableFields() {
        FieldPermissionAuthorizer authorizer = resourceCode -> Map.of(
            "amount", FieldPermissionLevel.READ_ONLY,
            "remark", FieldPermissionLevel.HIDDEN);
        FieldPermissionWriteGuard guard = new FieldPermissionWriteGuard(authorizer,
            new FieldPermissionRegistry(List.of(SampleFixtureVO.class)));
        SampleFixtureVO current = new SampleFixtureVO("SO-001", new BigDecimal("100.00"), "原备注", null);

        // 未提交（null）、READ_ONLY 字段数值相同仅尾零不同、未受控字段变化都不拦截
        assertThatCode(() -> guard.assertEditable("sample.order", current,
            new SampleFixtureVO("SO-002", null, null, "新说明"))).doesNotThrowAnyException();
        assertThatCode(() -> guard.assertEditable("sample.order", current,
            new SampleFixtureVO("SO-001", new BigDecimal("100"), null, null))).doesNotThrowAnyException();

        // HIDDEN 字段即使提交与原值相同的文本也必须拒绝，防止探测隐藏值
        assertThatThrownBy(() -> guard.assertEditable("sample.order", current,
            new SampleFixtureVO("SO-001", null, "原备注", null)))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> {
                BizException biz = (BizException) ex;
                assertThat(biz.getResultCode()).isEqualTo(ResultCode.DATA_PERMISSION_DENIED);
                assertThat(biz.getMessageKey()).isEqualTo("common.field-permission.not-editable");
            });

        assertThatThrownBy(() -> guard.assertEditable("sample.order", current,
            new SampleFixtureVO("SO-001", new BigDecimal("120.00"), null, null)))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> {
                BizException biz = (BizException) ex;
                assertThat(biz.getResultCode()).isEqualTo(ResultCode.DATA_PERMISSION_DENIED);
                assertThat(biz.getMessageKey()).isEqualTo("common.field-permission.not-editable");
            });

        assertThatThrownBy(() -> guard.assertEditable("sample.order", current,
            new SampleFixtureVO("SO-001", null, "改备注", null)))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> assertThat(((BizException) ex).getMessageKey())
                .isEqualTo("common.field-permission.not-editable"));
    }

    @Test
    void writeGuardEnforcesCreateBatchCreateAndFieldSetChecks() {
        AtomicInteger lookupCount = new AtomicInteger(0);
        FieldPermissionAuthorizer authorizer = resourceCode -> {
            lookupCount.incrementAndGet();
            return Map.of(
                "amount", FieldPermissionLevel.READ_ONLY,
                "remark", FieldPermissionLevel.HIDDEN);
        };
        FieldPermissionWriteGuard guard = new FieldPermissionWriteGuard(authorizer,
            new FieldPermissionRegistry(List.of(SampleFixtureVO.class)));

        // 新增时未提交或提交空白字符串给受控字段应放行
        assertThatCode(() -> guard.assertCreatable("sample.order",
            new SampleFixtureVO("SO-001", null, "   ", "正常备注"))).doesNotThrowAnyException();

        // 新增时向 READ_ONLY 或 HIDDEN 字段传值必须拦截
        assertThatThrownBy(() -> guard.assertCreatable("sample.order",
            new SampleFixtureVO("SO-001", new BigDecimal("88.00"), null, null)))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> assertThat(((BizException) ex).getMessageKey())
                .isEqualTo("common.field-permission.not-editable"));
        assertThatThrownBy(() -> guard.assertCreatable("sample.order",
            new SampleFixtureVO("SO-001", null, "越权备注", null)))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> assertThat(((BizException) ex).getMessageKey())
                .isEqualTo("common.field-permission.not-editable"));

        // 批量校验整个列表只查询一次字段权限
        lookupCount.set(0);
        assertThatCode(() -> guard.assertCreatableBatch("sample.order", List.of(
            new SampleFixtureVO("SO-001", null, null, "A"),
            new SampleFixtureVO("SO-002", null, "", "B")))).doesNotThrowAnyException();
        assertThat(lookupCount.get()).isEqualTo(1);

        assertThatThrownBy(() -> guard.assertCreatableBatch("sample.order", List.of(
            new SampleFixtureVO("SO-001", null, null, "A"),
            new SampleFixtureVO("SO-002", BigDecimal.ONE, null, "B"))))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> assertThat(((BizException) ex).getMessageKey())
                .isEqualTo("common.field-permission.not-editable"));

        // 导入前检查所需字段是否都可编辑
        assertThatCode(() -> guard.assertFieldsEditable("sample.order", List.of("code"))).doesNotThrowAnyException();
        assertThatThrownBy(() -> guard.assertFieldsEditable("sample.order", List.of("amount")))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> assertThat(((BizException) ex).getMessageKey())
                .isEqualTo("common.field-permission.not-editable"));
    }

    @Test
    void writeGuardDefaultsNonEditableFieldsToReadOnlyAndSupportsJavaRecords() {
        FieldPermissionAuthorizer authorizer = FieldPermissionAuthorizer.ALLOW_ALL;
        FieldPermissionWriteGuard guard = new FieldPermissionWriteGuard(authorizer,
            new FieldPermissionRegistry(List.of(ReadOnlyRecordFixtureVO.class)));
        ReadOnlyRecordFixtureVO current = new ReadOnlyRecordFixtureVO("DRAFT", "普通备注");

        // editable = false 默认按 READ_ONLY 处理，未传或未变化放行，修改则拒绝
        assertThatCode(() -> guard.assertEditable("sample.record", current,
            new ReadOnlyRecordFixtureVO("DRAFT", "修改备注"))).doesNotThrowAnyException();
        assertThatThrownBy(() -> guard.assertEditable("sample.record", current,
            new ReadOnlyRecordFixtureVO("APPROVED", null)))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> assertThat(((BizException) ex).getMessageKey())
                .isEqualTo("common.field-permission.not-editable"));
        assertThatThrownBy(() -> guard.assertCreatable("sample.record",
            new ReadOnlyRecordFixtureVO("DRAFT", null)))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> assertThat(((BizException) ex).getMessageKey())
                .isEqualTo("common.field-permission.not-editable"));
        assertThatThrownBy(() -> guard.assertFieldsEditable("sample.record", List.of("status")))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> assertThat(((BizException) ex).getMessageKey())
                .isEqualTo("common.field-permission.not-editable"));
    }

    @Test
    void serializerModifierUsesJavaFieldKeyWhenJsonPropertyAliasIsPresent() {
        FieldPermissionAuthorizer authorizer = resourceCode -> Map.of("amount", FieldPermissionLevel.HIDDEN);
        JsonMapper mapper = buildConfiguredMapper(authorizer);

        AliasedFixtureVO aliased = new AliasedFixtureVO(new BigDecimal("666.00"), "可用备注");
        JsonNode json = mapper.readTree(mapper.writeValueAsString(aliased));

        assertThat(json.get("order_amount").isNull()).isTrue();
        assertThat(json.get("remark").asString()).isEqualTo("可用备注");
    }

    private static JsonMapper buildConfiguredMapper(FieldPermissionAuthorizer authorizer) {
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

    /**
     * 序列化与扫描测试夹具
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @FieldPermissionResource(resourceCode = "sample.order", labelKey = "data-resource.sales.order")
    private static final class SampleFixtureVO {

        /** 非受控编号 */
        private final String code;

        /** 受控金额 */
        @FieldProtected(labelKey = "sales.order.export.amount")
        private final BigDecimal amount;

        /** 受控备注 */
        @FieldProtected(labelKey = "sales.order.export.remark")
        private final String remark;

        /** 非受控可空说明 */
        private final String plainNote;

        private SampleFixtureVO(String code, BigDecimal amount, String remark, String plainNote) {
            this.code = code;
            this.amount = amount;
            this.remark = remark;
            this.plainNote = plainNote;
        }

        public String getCode() {
            return code;
        }

        public BigDecimal getAmount() {
            return amount;
        }

        public String getRemark() {
            return remark;
        }

        public String getPlainNote() {
            return plainNote;
        }
    }

    /**
     * 重复资源编码夹具
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @FieldPermissionResource(resourceCode = "sample.order", labelKey = "data-resource.sales.order")
    private static final class DuplicateFixtureVO {

        /** 受控字段 */
        @FieldProtected(labelKey = "sales.order.export.remark")
        private String remark;
    }

    /**
     * 缺少受控字段的非法资源夹具
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @FieldPermissionResource(resourceCode = "empty.order", labelKey = "data-resource.sales.order")
    private static final class EmptyFixtureVO {

        /** 普通字段 */
        private String plain;
    }

    /**
     * 绑定筛选表标识的测试资源夹具
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @FieldPermissionResource(resourceCode = "table.bound", labelKey = "data-resource.sales.order", tableKey = "sales.order")
    private static final class TableBoundFixtureVO {

        /** 受控备注 */
        @FieldProtected(labelKey = "sales.order.export.remark")
        private String remark;
    }

    /**
     * 重复绑定同一筛选表标识的冲突夹具
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @FieldPermissionResource(resourceCode = "table.duplicate", labelKey = "data-resource.sales.order", tableKey = "sales.order")
    private static final class DuplicateTableKeyFixtureVO {

        /** 受控备注 */
        @FieldProtected(labelKey = "sales.order.export.remark")
        private String remark;
    }

    /**
     * 含只读字段的 Java record 夹具
     *
     * @param status 只读状态
     * @param remark 可编辑备注
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @FieldPermissionResource(resourceCode = "sample.record", labelKey = "data-resource.sales.order")
    private record ReadOnlyRecordFixtureVO(
        @FieldProtected(labelKey = "sales.order.export.status", editable = false) String status,
        @FieldProtected(labelKey = "sales.order.export.remark") String remark) {
    }

    /**
     * 带 {@link JsonProperty} 别名的受控字段夹具
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @FieldPermissionResource(resourceCode = "sample.aliased", labelKey = "data-resource.sales.order")
    private static final class AliasedFixtureVO {

        /** 别名金额 */
        @JsonProperty("order_amount")
        @FieldProtected(labelKey = "sales.order.export.amount")
        private final BigDecimal amount;

        /** 备注 */
        @FieldProtected(labelKey = "sales.order.export.remark")
        private final String remark;

        private AliasedFixtureVO(BigDecimal amount, String remark) {
            this.amount = amount;
            this.remark = remark;
        }

        public BigDecimal getAmount() {
            return amount;
        }

        public String getRemark() {
            return remark;
        }
    }
}
