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
import cn.zclabs.panova.modules.system.domain.repository.SysFileRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysSettingValueRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import cn.zclabs.panova.modules.system.domain.enums.SettingDefinitionType;
import cn.zclabs.panova.modules.system.domain.setting.UserPreferenceSetting;
import cn.zclabs.panova.modules.system.infrastructure.cache.SettingViewCache;
import cn.zclabs.panova.modules.system.infrastructure.capability.CapabilityRegistry;
import cn.zclabs.panova.modules.system.infrastructure.oauth.OAuthLoginRegistry;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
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
 * 导航模式与深色导航字段：升级前保存的偏好合并后取默认值，导航模式只接受封闭取值
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-08
 */
class SysUserPreferenceNavModeTest {

    /** 设置组标识 */
    private static final String KEY = UserPreferenceSetting.SETTING_KEY;

    /** 校验器工厂 */
    private final ValidatorFactory validatorFactory = Validation.buildDefaultValidatorFactory();

    /** 设置取值仓储替身 */
    private final SysSettingValueRepository repository = mock(SysSettingValueRepository.class);

    /** 被测设置用例，提供平台基线 */
    private SysSettingValueService settingService;

    /** 被测偏好用例，叠加个人覆盖 */
    private SysUserPreferenceService preferenceService;

    /**
     * 组装不访问数据库的设置服务和偏好服务，设置定义的默认值取当前代码默认
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @BeforeEach
    void setUp() {
        // 策略缓存直接调用加载函数，测试只关注代码默认值和保存值的合并
        SettingViewCache settingViewCache = mock(SettingViewCache.class);
        when(settingViewCache.getPlatformPolicy(any(), any()))
            .thenAnswer(invocation -> invocation.<Supplier<?>>getArgument(1).get());
        SysSettingDefinitionService definitionService = mock(SysSettingDefinitionService.class);
        when(definitionService.getRequired(SettingDefinitionType.USER_PREFERENCE))
            .thenReturn(SysSettingDefinition.builder()
                .settingKey(KEY)
                .defaultValue(JsonUtils.toJson(UserPreferenceSetting.defaultSetting()))
                .build());
        settingService = new SysSettingValueService(mock(SysFileRepository.class), repository,
            mock(OperationLogRecorder.class, RETURNS_MOCKS),
            definitionService, mock(SysSettingAssembler.class), settingViewCache,
            mock(SecretCipher.class), validatorFactory.getValidator(), mock(OAuthLoginRegistry.class),
            mock(CapabilityRegistry.class));
        preferenceService = new SysUserPreferenceService(mock(SysUserRepository.class),
            mock(SysSettingRuntimeService.class), mock(SysSettingAssembler.class), validatorFactory.getValidator(),
            mock(UserContextCache.class));
    }

    /**
     * 关闭校验器工厂
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @AfterEach
    void tearDown() {
        validatorFactory.close();
    }

    /**
     * 平台没有保存偏好时，导航样式和导航字段取代码默认值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @Test
    void platformWithoutSavedValueUsesDefaults() {
        UserPreferenceSetting setting = settingService.getUserPreferenceSetting(null);

        assertThat(setting.layout()).isEqualTo("floating");
        assertDefaultNavFields(setting);
    }

    /**
     * 平台保存值里没有新字段时，导航样式照旧，导航模式和三个开关取代码默认
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @Test
    void platformValueWithoutNavFieldsUsesDefaults() {
        when(repository.findValuesByScopeAndKeys(eq(0), eq(0L), eq(Set.of(KEY))))
            .thenReturn(Map.of(KEY, "{\"themeMode\":\"light\",\"layout\":\"inset\",\"multiTabMode\":\"card\"}"));

        UserPreferenceSetting setting = settingService.getUserPreferenceSetting(null);

        assertThat(setting.layout()).isEqualTo("inset");
        assertDefaultNavFields(setting);
    }

    /**
     * 个人覆盖里没有新字段时，叠到基线上后新字段仍是默认值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @Test
    void personalOverlayWithoutNavFieldsUsesDefaults() {
        SysUser user = mock(SysUser.class);
        when(user.getPreferences()).thenReturn("{\"layout\":\"sidebar\",\"locale\":\"en-US\"}");

        UserPreferenceSetting setting = preferenceService.getEffectiveSetting(user, UserPreferenceSetting.defaultSetting());

        assertThat(setting.layout()).isEqualTo("sidebar");
        assertThat(setting.locale()).isEqualTo("en-US");
        assertDefaultNavFields(setting);
    }

    /**
     * 个人提交和设置值里的导航模式不在 6 个取值内时校验不通过，个人提交带导航模式的提示
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @Test
    void invalidNavModeFailsValidation() {
        SysUserPreferenceUpdateDTO updateDTO = new SysUserPreferenceUpdateDTO(null, null, null, null, null, null, null, null, null, "left", null,
            null, null, null, null, null, null, null, null, null, null, null, null);
        Set<ConstraintViolation<SysUserPreferenceUpdateDTO>> dtoViolations = validatorFactory.getValidator().validate(updateDTO);

        assertThat(dtoViolations).singleElement().satisfies(violation -> {
            assertThat(violation.getPropertyPath()).hasToString("navMode");
            assertThat(violation.getMessageTemplate()).isEqualTo("{system.user.validation.nav-mode.invalid}");
        });

        UserPreferenceSetting base = UserPreferenceSetting.defaultSetting();
        UserPreferenceSetting setting = new UserPreferenceSetting(base.themeMode(), base.colorScheme(), base.grayscale(), base.colorWeak(),
            base.appSize(), base.fontFamily(), base.fontWeightMode(), base.radius(), base.layout(), "left", base.headerFullWidth(), base.sidebarWidth(), base.sidebarDark(), base.headerDark(),
            base.locale(), base.searchVisible(), base.multiTabVisible(),
            base.multiTabDraggable(), base.multiTabMiddleClose(), base.multiTabMode(),
            base.multiTabGrouped(), base.multiTabNumbered(), base.timeZone());

        assertThat(validatorFactory.getValidator().validate(setting))
            .singleElement()
            .satisfies(violation -> assertThat(violation.getPropertyPath()).hasToString("navMode"));
    }

    /**
     * 6 个导航模式取值在个人提交和设置值两层校验都通过，和前端 NAV_MODES 保持同一份
     *
     * @param navMode 前端枚举里的导航模式
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @ParameterizedTest
    @ValueSource(strings = {"side-single", "side-dual", "side-strip", "top-dropdown", "top-single", "top-dual"})
    void validNavModesPassValidation(String navMode) {
        SysUserPreferenceUpdateDTO updateDTO = new SysUserPreferenceUpdateDTO(null, null, null, null, null, null, null, null, null, navMode, null,
            null, null, null, null, null, null, null, null, null, null, null, null);
        assertThat(validatorFactory.getValidator().validate(updateDTO)).isEmpty();

        UserPreferenceSetting base = UserPreferenceSetting.defaultSetting();
        UserPreferenceSetting setting = new UserPreferenceSetting(base.themeMode(), base.colorScheme(), base.grayscale(), base.colorWeak(),
            base.appSize(), base.fontFamily(), base.fontWeightMode(), base.radius(), base.layout(), navMode, base.headerFullWidth(), base.sidebarWidth(), base.sidebarDark(), base.headerDark(),
            base.locale(), base.searchVisible(), base.multiTabVisible(),
            base.multiTabDraggable(), base.multiTabMiddleClose(), base.multiTabMode(),
            base.multiTabGrouped(), base.multiTabNumbered(), base.timeZone());
        assertThat(validatorFactory.getValidator().validate(setting)).isEmpty();
    }

    /**
     * 导航相关的五个字段都登记在用户偏好的字段访问配置里，漏登记时设置中心看不到该字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @Test
    void navFieldsRegisteredInUserPreferenceDefinition() {
        assertThat(SettingDefinitionType.USER_PREFERENCE.defaultFieldAccess())
            .containsKeys("navMode", "headerFullWidth", "sidebarWidth", "sidebarDark", "headerDark");
    }

    /**
     * 侧栏宽度超出 14 到 20 rem 或不在 0.5 步长上时，个人提交和设置值两层校验都不通过
     *
     * @param width 不合法的侧栏宽度
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @ParameterizedTest
    @ValueSource(doubles = {0D, 13.5D, 20.5D, 14.25D})
    void invalidSidebarWidthFailsValidation(double width) {
        assertThat(validatorFactory.getValidator().validate(sidebarWidthUpdate(width)))
            .singleElement()
            .satisfies(violation -> {
                assertThat(violation.getPropertyPath()).hasToString("sidebarWidthValid");
                assertThat(violation.getMessageTemplate()).isEqualTo("{system.user.validation.sidebar-width.invalid}");
            });
        assertThat(validatorFactory.getValidator().validate(sidebarWidthSetting(width)))
            .singleElement()
            .satisfies(violation -> assertThat(violation.getPropertyPath()).hasToString("sidebarWidthValid"));
    }

    /**
     * 上下限和步长上的侧栏宽度两层校验都通过
     *
     * @param width 合法的侧栏宽度
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @ParameterizedTest
    @ValueSource(doubles = {14D, 14.5D, 20D})
    void validSidebarWidthPassesValidation(double width) {
        assertThat(validatorFactory.getValidator().validate(sidebarWidthUpdate(width))).isEmpty();
        assertThat(validatorFactory.getValidator().validate(sidebarWidthSetting(width))).isEmpty();
    }

    /**
     * 只提交侧栏宽度的个人偏好更新请求
     *
     * @param width 侧栏宽度
     * @return {@link SysUserPreferenceUpdateDTO} 稀疏更新请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private static SysUserPreferenceUpdateDTO sidebarWidthUpdate(double width) {
        return new SysUserPreferenceUpdateDTO(null, null, null, null, null, null, null, null, null, null, null, width,
            null, null, null, null, null, null, null, null, null, null, null);
    }

    /**
     * 只把侧栏宽度换掉的设置值，其余字段取代码默认
     *
     * @param width 侧栏宽度
     * @return {@link UserPreferenceSetting} 设置值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private static UserPreferenceSetting sidebarWidthSetting(double width) {
        UserPreferenceSetting base = UserPreferenceSetting.defaultSetting();
        return new UserPreferenceSetting(base.themeMode(), base.colorScheme(), base.grayscale(), base.colorWeak(),
            base.appSize(), base.fontFamily(), base.fontWeightMode(), base.radius(), base.layout(), base.navMode(), base.headerFullWidth(), width, base.sidebarDark(),
            base.headerDark(), base.locale(), base.searchVisible(), base.multiTabVisible(),
            base.multiTabDraggable(), base.multiTabMiddleClose(), base.multiTabMode(),
            base.multiTabGrouped(), base.multiTabNumbered(), base.timeZone());
    }

    /**
     * 断言导航模式、侧栏宽度和三个开关都是代码默认值
     *
     * @param setting 合并后的偏好
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private static void assertDefaultNavFields(UserPreferenceSetting setting) {
        assertThat(setting.navMode()).isEqualTo("side-single");
        assertThat(setting.headerFullWidth()).isFalse();
        assertThat(setting.sidebarWidth()).isEqualTo(15.5D);
        assertThat(setting.sidebarDark()).isTrue();
        assertThat(setting.headerDark()).isFalse();
    }
}
