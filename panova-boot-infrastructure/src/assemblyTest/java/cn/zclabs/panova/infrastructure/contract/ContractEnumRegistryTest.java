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

package cn.zclabs.panova.infrastructure.contract;

import fixture.contractenum.ContractEnumFixtures;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 契约枚举注册表：扫描现有枚举、推导枚举键与模块、按字段类型输出值、区分是否同步字典，不合规时启动失败
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
class ContractEnumRegistryTest {

    @Test
    void scanFindsAllContractEnumsSortedByKey() {
        assertThat(ContractEnumRegistry.all()).extracting(ContractEnumRegistry.Definition::key).isSorted();
        assertThat(ContractEnumRegistry.dictDefinitions()).extracting(ContractEnumRegistry.Definition::key).contains(
            "common_status", "file_business_source", "menu_type", "org_type",
            "platform_role_filter", "role_user_source_type", "sales_bill_type");
        assertThat(ContractEnumRegistry.all()).extracting(ContractEnumRegistry.Definition::key)
            .contains("filter_expression_logic", "filter_expression_node_type", "table_sort_direction");
        Map<String, String> modules = ContractEnumRegistry.all().stream().collect(Collectors.toMap(
            ContractEnumRegistry.Definition::key, ContractEnumRegistry.Definition::module));
        assertThat(modules).containsEntry("common_status", "common").containsEntry("menu_type", "system")
            .containsEntry("file_business_source", "system").containsEntry("sales_bill_type", "sales")
            .containsEntry("result_code", "common").containsEntry("login_captcha_type", "system")
            .containsEntry("role_user_assign_type", "system").containsEntry("message_channel_field_type", "message")
            .containsEntry("file_storage_field_type", "file").containsEntry("data_scope_action", "common");
    }

    @Test
    void intFieldsStayNumbersAndNamesStayStrings() {
        assertThat(ContractEnumRegistry.find("menu_type").orElseThrow().items()).containsExactly(
            item("DIRECTORY", 0), item("MENU", 1),
            item("BUTTON", 2));
        assertThat(ContractEnumRegistry.find("platform_role_filter").orElseThrow().items()).containsExactly(
            item("PLATFORM_USER", "PLATFORM_USER"),
            item("TENANT_USER", "TENANT_USER"));
        assertThat(ContractEnumRegistry.find("file_business_source").orElseThrow().items())
            .extracting(ContractEnumRegistry.Item::value).contains("sales:order").hasSize(6);
        assertThat(ContractEnumRegistry.contains("menu_type", "1")).isTrue();
        assertThat(ContractEnumRegistry.contains("menu_type", "9")).isFalse();
        assertThat(ContractEnumRegistry.isBound("user_gender")).isTrue();
        assertThat(ContractEnumRegistry.isBound("menu_group")).isFalse();
    }

    @Test
    void enumWithoutDictIsExportedButNotBoundToDict() {
        assertThat(ContractEnumRegistry.all()).extracting(ContractEnumRegistry.Definition::key).contains("setting_scope");
        assertThat(ContractEnumRegistry.dictDefinitions()).extracting(ContractEnumRegistry.Definition::key)
            .doesNotContain("setting_scope");
        assertThat(ContractEnumRegistry.isBound("setting_scope")).isFalse();

        SortedMap<String, ContractEnumRegistry.Definition> loaded = ContractEnumRegistry.load(List.of(
            ContractEnumFixtures.SampleLevel.class, ContractEnumFixtures.SampleMode.class));
        assertThat(loaded.keySet())
            .containsExactly("contract_enum_fixtures_sample_level", "contract_enum_fixtures_sample_mode");
        assertThat(loaded.get("contract_enum_fixtures_sample_level").dict()).isTrue();
        assertThat(loaded.get("contract_enum_fixtures_sample_mode").dict()).isFalse();
    }

    @Test
    void deriveKeyAndConvertLongAndShort() {
        SortedMap<String, ContractEnumRegistry.Definition> loaded = ContractEnumRegistry.load(List.of(
            ContractEnumFixtures.SampleLevel.class, ContractEnumFixtures.LongValue.class,
            ContractEnumFixtures.ShortValue.class, ContractEnumFixtures.SampleCode.class));

        ContractEnumRegistry.Definition level = loaded.get("contract_enum_fixtures_sample_level");
        assertThat(level.module()).isEqualTo(ContractEnumRegistry.COMMON_MODULE);
        assertThat(level.items()).extracting(ContractEnumRegistry.Item::value).containsExactly("LOW", "HIGH");
        assertThat(loaded.get("sample_long").items()).containsExactly(item("FIRST", "10"));
        assertThat(loaded.get("sample_short").items()).containsExactly(item("FIRST", 3));
        assertThat(loaded.get("contract_enum_fixtures_sample_code").items())
            .containsExactly(item("FIRST", 7));
    }

    @Test
    void invalidDefinitionsFailFast() {
        assertRejected(ContractEnumFixtures.MissingField.class, "没有字段 missing");
        assertRejected(ContractEnumFixtures.UnsupportedType.class, "只支持");
        assertRejected(ContractEnumFixtures.NullValue.class, "值为空");
        assertRejected(ContractEnumFixtures.DuplicateValue.class, "重复");
        assertRejected(ContractEnumFixtures.TooLongValue.class, "超过 64");
        assertRejected(ContractEnumFixtures.BadKey.class, "不符合格式");
        assertRejected(ContractEnumFixtures.NotEnum.class, "只能标注在枚举上");
    }

    @Test
    void twoEnumsCannotShareKey() {
        assertThatThrownBy(() -> ContractEnumRegistry.load(List.of(ContractEnumFixtures.SampleLevel.class,
            ContractEnumFixtures.DuplicateKey.class)))
            .isInstanceOf(IllegalStateException.class).hasMessageContaining("同时被");
    }

    /**
     * 单个夹具建表时应以指定原因失败
     *
     * @param type    夹具类
     * @param message 错误信息片段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private static void assertRejected(Class<?> type, String message) {
        assertThatThrownBy(() -> ContractEnumRegistry.load(List.of(type)))
            .isInstanceOf(IllegalStateException.class).hasMessageContaining(message);
    }

    /**
     * 构建一个枚举常量
     *
     * @param name  常量名
     * @param value 值
     * @return {@link ContractEnumRegistry.Item} 枚举常量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private static ContractEnumRegistry.Item item(String name, Object value) {
        return ContractEnumRegistry.Item.builder().name(name).value(value).build();
    }
}
