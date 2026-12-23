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
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.modules.system.application.assembler.SysSettingAssembler;
import cn.zclabs.panova.modules.system.application.dto.user.SysUserPreferenceUpdateDTO;
import cn.zclabs.panova.modules.system.domain.entity.SysSettingDefinition;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.enums.SettingDefinitionType;
import cn.zclabs.panova.modules.system.domain.repository.SysFileRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysSettingValueRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import cn.zclabs.panova.modules.system.domain.setting.UserPreferenceSetting;
import cn.zclabs.panova.modules.system.infrastructure.cache.SettingViewCache;
import cn.zclabs.panova.modules.system.infrastructure.capability.CapabilityRegistry;
import cn.zclabs.panova.modules.system.infrastructure.oauth.OAuthLoginRegistry;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EmptySource;
import org.junit.jupiter.params.provider.ValueSource;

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
 * 字体与字重偏好的默认继承、个人覆盖和输入校验
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-08
 */
class SysUserPreferenceTypographyTest {

    /** 设置组标识 */
    private static final String KEY = UserPreferenceSetting.SETTING_KEY;

    /** 校验器工厂 */
    private final ValidatorFactory validatorFactory = Validation.buildDefaultValidatorFactory();

    /** 保存值仓储替身 */
    private final SysSettingValueRepository repository = mock(SysSettingValueRepository.class);

    /** 平台和租户默认值合并服务 */
    private SysSettingValueService settingService;

    /** 个人偏好覆盖服务 */
    private SysUserPreferenceService preferenceService;

    @BeforeEach
    void setUp() {
        SettingViewCache cache = mock(SettingViewCache.class);
        when(cache.getPlatformPolicy(any(), any()))
            .thenAnswer(invocation -> invocation.<Supplier<?>>getArgument(1).get());
        SysSettingDefinitionService definitions = mock(SysSettingDefinitionService.class);
        when(definitions.getRequired(SettingDefinitionType.USER_PREFERENCE))
            .thenReturn(SysSettingDefinition.builder()
                .settingKey(KEY)
                .defaultValue(JsonUtils.toJson(UserPreferenceSetting.defaultSetting()))
                .build());
        when(definitions.getFieldAccess(SettingDefinitionType.USER_PREFERENCE))
            .thenReturn(SettingDefinitionType.USER_PREFERENCE.defaultFieldAccess());
        settingService = new SysSettingValueService(mock(SysFileRepository.class), repository,
            mock(OperationLogRecorder.class, RETURNS_MOCKS), definitions, mock(SysSettingAssembler.class), cache,
            mock(SecretCipher.class), validatorFactory.getValidator(), mock(OAuthLoginRegistry.class),
            mock(CapabilityRegistry.class));
        preferenceService = new SysUserPreferenceService(mock(SysUserRepository.class),
            mock(SysSettingRuntimeService.class), mock(SysSettingAssembler.class), validatorFactory.getValidator(),
            mock(UserContextCache.class));
    }

    @AfterEach
    void tearDown() {
        validatorFactory.close();
    }

    @Test
    void legacyPreferencesKeepSavedValuesAndUseTypographyDefaults() {
        when(repository.findValuesByScopeAndKeys(eq(0), eq(0L), eq(Set.of(KEY))))
            .thenReturn(Map.of(KEY, JsonUtils.toJson(Map.of("themeMode", "dark", "appSize", "lg"))));
        UserPreferenceSetting baseline = settingService.getUserPreferenceSetting(null);
        SysUser user = mock(SysUser.class);
        when(user.getPreferences()).thenReturn(JsonUtils.toJson(Map.of("locale", "en-US")));

        UserPreferenceSetting effective = preferenceService.getEffectiveSetting(user, baseline);

        assertThat(effective.themeMode()).isEqualTo("dark");
        assertThat(effective.appSize()).isEqualTo("lg");
        assertThat(effective.locale()).isEqualTo("en-US");
        assertThat(effective.fontFamily()).isEqualTo("system");
        assertThat(effective.fontWeightMode()).isEqualTo("standard");
    }

    @Test
    void platformTenantAndPersonalTypographyMergeByField() {
        when(repository.findValuesByScopeAndKeys(eq(0), eq(0L), eq(Set.of(KEY))))
            .thenReturn(Map.of(KEY, JsonUtils.toJson(Map.of("fontFamily", "Arial", "fontWeightMode", "heavier"))));
        when(repository.findValuesByScopeAndKeys(eq(1), eq(7L), eq(Set.of(KEY))))
            .thenReturn(Map.of(KEY, JsonUtils.toJson(Map.of("fontFamily", "Microsoft YaHei"))));
        UserPreferenceSetting baseline = settingService.getUserPreferenceSetting(7L);
        SysUser user = mock(SysUser.class);
        when(user.getPreferences()).thenReturn(JsonUtils.toJson(Map.of("fontWeightMode", "standard")));

        UserPreferenceSetting effective = preferenceService.getEffectiveSetting(user, baseline);

        assertThat(baseline.fontFamily()).isEqualTo("Microsoft YaHei");
        assertThat(baseline.fontWeightMode()).isEqualTo("heavier");
        assertThat(effective.fontFamily()).isEqualTo("Microsoft YaHei");
        assertThat(effective.fontWeightMode()).isEqualTo("standard");
    }

    @ParameterizedTest
    @ValueSource(strings = {"system", "PingFang SC", "Microsoft YaHei", "微软雅黑", ".AppleSystemUIFont"})
    void acceptsLocalFontNames(String family) {
        SysUserPreferenceUpdateDTO update = JsonUtils.convertValue(Map.of("fontFamily", family),
            SysUserPreferenceUpdateDTO.class);
        assertThat(validatorFactory.getValidator().validate(update)).isEmpty();
        SysUser user = mock(SysUser.class);
        when(user.getPreferences()).thenReturn(JsonUtils.toJson(Map.of("fontFamily", family)));
        assertThat(preferenceService.getEffectiveSetting(user, UserPreferenceSetting.defaultSetting()).fontFamily())
            .isEqualTo(family);
    }

    @ParameterizedTest
    @EmptySource
    @ValueSource(strings = {" ", "Arial,serif", "Arial; color:red", "</style><script>", "Arial\""})
    void rejectsFontNamesThatAreNotPlainNames(String family) {
        SysUserPreferenceUpdateDTO update = JsonUtils.convertValue(Map.of("fontFamily", family),
            SysUserPreferenceUpdateDTO.class);
        assertThat(validatorFactory.getValidator().validate(update)).isNotEmpty();
        SysUser user = mock(SysUser.class);
        when(user.getPreferences()).thenReturn(JsonUtils.toJson(Map.of("fontFamily", family)));
        assertThat(preferenceService.getEffectiveSetting(user, UserPreferenceSetting.defaultSetting()))
            .isEqualTo(UserPreferenceSetting.defaultSetting());
    }

    @Test
    void rejectsFontNamesOverTheLimit() {
        SysUserPreferenceUpdateDTO update = JsonUtils.convertValue(Map.of("fontFamily", "a".repeat(101)),
            SysUserPreferenceUpdateDTO.class);
        assertThat(validatorFactory.getValidator().validate(update)).isNotEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"standard", "heavier"})
    void acceptsSchemesAndKeepsUpdatesSparse(String mode) {
        SysUserPreferenceUpdateDTO update = JsonUtils.convertValue(Map.of("fontWeightMode", mode),
            SysUserPreferenceUpdateDTO.class);
        assertThat(validatorFactory.getValidator().validate(update)).isEmpty();
        assertThat(JsonUtils.toObjectMap(JsonUtils.requirePresentFields(update).toString()))
            .containsExactlyEntriesOf(Map.of("fontWeightMode", mode));
    }

    @ParameterizedTest
    @EmptySource
    @ValueSource(strings = {"normal", "bold", "500"})
    void rejectsUnknownWeightSchemes(String mode) {
        SysUserPreferenceUpdateDTO update = JsonUtils.convertValue(Map.of("fontWeightMode", mode),
            SysUserPreferenceUpdateDTO.class);
        assertThat(validatorFactory.getValidator().validate(update)).isNotEmpty();
    }

    @Test
    void registersBothTypographyFields() {
        assertThat(SettingDefinitionType.USER_PREFERENCE.defaultFieldAccess())
            .containsKeys("fontFamily", "fontWeightMode");
    }
}
