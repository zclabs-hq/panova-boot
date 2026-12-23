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

import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.security.secret.SecretCipher;
import cn.zclabs.panova.modules.system.application.assembler.SysSettingAssembler;
import cn.zclabs.panova.modules.system.domain.entity.SysSettingDefinition;
import cn.zclabs.panova.modules.system.api.enums.SettingFieldAccess;
import cn.zclabs.panova.modules.system.domain.repository.SysFileRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysSettingValueRepository;
import cn.zclabs.panova.modules.system.domain.setting.FileUploadSetting;
import cn.zclabs.panova.modules.system.domain.enums.SettingDefinitionType;
import cn.zclabs.panova.modules.system.infrastructure.cache.SettingViewCache;
import cn.zclabs.panova.modules.system.infrastructure.capability.CapabilityRegistry;
import cn.zclabs.panova.modules.system.infrastructure.oauth.OAuthLoginRegistry;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_MOCKS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 文件上传规则的生效值：平台值为基础，租户可见字段上的租户值覆盖平台值
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-09
 */
class SysFileUploadSettingTest {

    /** 设置组标识 */
    private static final String KEY = FileUploadSetting.SETTING_KEY;

    /** 校验器工厂 */
    private final ValidatorFactory validatorFactory = Validation.buildDefaultValidatorFactory();

    /** 设置取值仓储替身 */
    private final SysSettingValueRepository repository = mock(SysSettingValueRepository.class);

    /** 设置定义用例替身 */
    private final SysSettingDefinitionService definitionService = mock(SysSettingDefinitionService.class);

    /** 被测用例 */
    private SysSettingValueService service;

    @BeforeEach
    void setUp() {
        // 策略缓存直接调用加载函数，测试只关注平台值和租户值的合并
        SettingViewCache settingViewCache = mock(SettingViewCache.class);
        when(settingViewCache.getPlatformPolicy(any(), any()))
            .thenAnswer(invocation -> invocation.<Supplier<?>>getArgument(1).get());
        service = new SysSettingValueService(mock(SysFileRepository.class), repository,
            mock(OperationLogRecorder.class, RETURNS_MOCKS),
            definitionService, mock(SysSettingAssembler.class), settingViewCache,
            mock(SecretCipher.class), validatorFactory.getValidator(), mock(OAuthLoginRegistry.class),
            mock(CapabilityRegistry.class));
        when(repository.findValuesByScopeAndKeys(eq(0), eq(0L), eq(Set.of(KEY))))
            .thenReturn(Map.of(KEY, "{\"maxSizeMb\":200}"));
        when(definitionService.getFieldAccess(SettingDefinitionType.FILE_UPLOAD_POLICY))
            .thenReturn(SettingDefinitionType.FILE_UPLOAD_POLICY.defaultFieldAccess());
        when(definitionService.getRequired(SettingDefinitionType.FILE_UPLOAD_POLICY))
            .thenReturn(SysSettingDefinition.builder()
                .settingKey(KEY)
                .defaultValue(JsonUtils.toJson(FileUploadSetting.defaultSetting()))
                .build());
    }

    @AfterEach
    void tearDown() {
        validatorFactory.close();
    }

    @Test
    void platformValueIsMergedOntoTheCodeDefaults() {
        FileUploadSetting setting = service.getFileUploadSetting(null);

        assertThat(setting.maxSizeMb()).isEqualTo(200);
        assertThat(setting.allowedExtensions()).isEqualTo(FileUploadSetting.defaultSetting().allowedExtensions());
        assertThat(setting.maxSizeBytes()).isEqualTo(200L * 1024 * 1024);
    }

    @Test
    void tenantValueOverridesVisibleFieldsOnly() {
        when(repository.findValuesByScopeAndKeys(eq(1), eq(9L), eq(Set.of(KEY))))
            .thenReturn(Map.of(KEY, "{\"maxSizeMb\":500,\"allowedExtensions\":[\"pdf\"],\"maxShareDays\":1}"));
        Map<String, SettingFieldAccess> access = new LinkedHashMap<>(
            SettingDefinitionType.FILE_UPLOAD_POLICY.defaultFieldAccess());
        access.put("maxShareDays", SettingFieldAccess.PLATFORM_ONLY);
        when(definitionService.getFieldAccess(SettingDefinitionType.FILE_UPLOAD_POLICY)).thenReturn(access);

        FileUploadSetting setting = service.getFileUploadSetting(9L);

        assertThat(setting.maxSizeMb()).isEqualTo(500);
        assertThat(setting.allowedExtensions()).isEqualTo(List.of("pdf"));
        assertThat(setting.maxShareDays()).isEqualTo(FileUploadSetting.defaultSetting().maxShareDays());
    }

    @Test
    void zipLimitsDefaultWhenSavedValuesPredateThemAndStayReadOnlyForTenants() {
        FileUploadSetting setting = service.getFileUploadSetting(null);

        assertThat(setting.zipMaxFiles()).isEqualTo(100);
        assertThat(setting.zipMaxSizeBytes()).isEqualTo(2048L * 1024 * 1024);
        assertThat(SettingDefinitionType.FILE_UPLOAD_POLICY.defaultFieldAccess())
            .containsEntry("zipMaxFiles", SettingFieldAccess.TENANT_READ_ONLY)
            .containsEntry("zipMaxSizeMb", SettingFieldAccess.TENANT_READ_ONLY);
    }

    @Test
    void tenantWithoutOwnValueUsesThePlatformValue() {
        assertThat(service.getFileUploadSetting(9L).maxSizeMb()).isEqualTo(200);
    }
}
