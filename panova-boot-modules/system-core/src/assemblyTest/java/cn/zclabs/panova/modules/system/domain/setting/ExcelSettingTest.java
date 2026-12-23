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

package cn.zclabs.panova.modules.system.domain.setting;

import cn.zclabs.panova.modules.system.api.enums.SettingFieldAccess;
import cn.zclabs.panova.modules.system.domain.enums.SettingDefinitionType;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * 验证导入导出设置中 6 个字段的默认值、取值范围和字段映射
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
class ExcelSettingTest {

    /** Bean 校验器 */
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void defaultSettingAndDefinitionFieldsMatchContracts() {
        ExcelSetting setting = ExcelSetting.defaultSetting();

        assertThat(setting.maxExportDocuments()).isEqualTo(10_000);
        assertThat(setting.zipPartMaxFiles()).isEqualTo(1_000);
        assertThat(setting.zipPartMaxMb()).isEqualTo(500);
        assertThat(setting.mergedPdfMaxPages()).isEqualTo(2_000);
        assertThat(setting.maxConcurrent()).isEqualTo(2);
        assertThat(setting.taskListDays()).isEqualTo(30);
        assertThat(validator.validate(setting)).isEmpty();

        assertThat(SettingDefinitionType.EXCEL_POLICY.getFields())
            .extracting(SettingFieldDefinition::fieldKey, SettingFieldDefinition::defaultAccess)
            .containsExactly(
                tuple("maxExportDocuments", SettingFieldAccess.TENANT_EDITABLE),
                tuple("zipPartMaxFiles", SettingFieldAccess.TENANT_EDITABLE),
                tuple("zipPartMaxMb", SettingFieldAccess.TENANT_EDITABLE),
                tuple("mergedPdfMaxPages", SettingFieldAccess.TENANT_EDITABLE),
                tuple("maxConcurrent", SettingFieldAccess.TENANT_EDITABLE),
                tuple("taskListDays", SettingFieldAccess.TENANT_EDITABLE));
    }

    @Test
    void builderKeepsDefaultsForOmittedFieldsAndValidatesExplicitZero() {
        assertThat(ExcelSetting.builder().build()).isEqualTo(ExcelSetting.defaultSetting());
        ExcelSetting partial = ExcelSetting.builder().maxConcurrent(5).build();
        assertThat(partial.maxConcurrent()).isEqualTo(5);
        assertThat(partial).usingRecursiveComparison().ignoringFields("maxConcurrent")
            .isEqualTo(ExcelSetting.defaultSetting());

        ExcelSetting invalid = ExcelSetting.builder().taskListDays(0).build();
        assertThat(invalid.taskListDays()).isZero();
        assertThat(validator.validate(invalid)).hasSize(1);
    }

    @Test
    void validationRejectsOutOfBounds() {
        ExcelSetting invalid = ExcelSetting.builder()
            .maxExportDocuments(50_001)
            .zipPartMaxFiles(99)
            .zipPartMaxMb(2_049)
            .mergedPdfMaxPages(99)
            .maxConcurrent(11)
            .taskListDays(366)
            .build();
        assertThat(validator.validate(invalid)).hasSize(6);
    }
}
