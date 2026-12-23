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

import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.modules.system.application.assembler.SysSettingAssembler;
import cn.zclabs.panova.modules.system.application.dto.user.SysUserPreferenceUpdateDTO;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import cn.zclabs.panova.modules.system.domain.enums.SettingDefinitionType;
import cn.zclabs.panova.modules.system.domain.setting.UserPreferenceSetting;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 多标签页外观与两个开关：外观只接受改名后的四个取值，分组和序号开关缺省时取代码默认
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-08
 */
class SysUserPreferenceMultiTabTest {

    /** 校验器工厂 */
    private final ValidatorFactory validatorFactory = Validation.buildDefaultValidatorFactory();

    /** 被测偏好用例，叠加个人覆盖 */
    private SysUserPreferenceService preferenceService;

    /**
     * 组装不访问数据库的偏好服务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @BeforeEach
    void setUp() {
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
     * 改名前的 soft、underline 在个人提交和设置值两层校验都不通过，个人提交带外观的提示
     *
     * @param mode 改名前的外观取值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @ParameterizedTest
    @ValueSource(strings = {"soft", "underline"})
    void renamedModesFailValidation(String mode) {
        assertThat(validatorFactory.getValidator().validate(modeUpdate(mode)))
            .singleElement()
            .satisfies(violation -> {
                assertThat(violation.getPropertyPath()).hasToString("multiTabMode");
                assertThat(violation.getMessageTemplate()).isEqualTo("{system.user.validation.multi-tab-mode.invalid}");
            });
        assertThat(validatorFactory.getValidator().validate(modeSetting(mode)))
            .singleElement()
            .satisfies(violation -> assertThat(violation.getPropertyPath()).hasToString("multiTabMode"));
    }

    /**
     * 四个外观取值两层校验都通过，和前端 MULTI_TAB_MODES 保持同一份
     *
     * @param mode 前端枚举里的外观取值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @ParameterizedTest
    @ValueSource(strings = {"button", "pill", "card", "line"})
    void validModesPassValidation(String mode) {
        assertThat(validatorFactory.getValidator().validate(modeUpdate(mode))).isEmpty();
        assertThat(validatorFactory.getValidator().validate(modeSetting(mode))).isEmpty();
    }

    /**
     * 个人覆盖只改了分组开关时，分组生效，序号仍取代码默认
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @Test
    void personalOverlayMergesToggles() {
        SysUser user = mock(SysUser.class);
        when(user.getPreferences()).thenReturn("{\"multiTabGrouped\":true,\"multiTabMode\":\"pill\"}");

        UserPreferenceSetting setting = preferenceService.getEffectiveSetting(user, UserPreferenceSetting.defaultSetting());

        assertThat(setting.multiTabMode()).isEqualTo("pill");
        assertThat(setting.multiTabGrouped()).isTrue();
        assertThat(setting.multiTabNumbered()).isFalse();
    }

    /**
     * 个人覆盖里残留改名前的取值时整组退回基线，连同其他改过的字段一起失效，迁移脚本因此要改掉旧值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @Test
    void personalOverlayWithRenamedModeFallsBackToBaseline() {
        SysUser user = mock(SysUser.class);
        when(user.getPreferences()).thenReturn("{\"multiTabMode\":\"soft\",\"locale\":\"en-US\"}");

        UserPreferenceSetting setting = preferenceService.getEffectiveSetting(user, UserPreferenceSetting.defaultSetting());

        assertThat(setting).isEqualTo(UserPreferenceSetting.defaultSetting());
    }

    /**
     * 两个开关都登记在用户偏好的字段访问配置里，漏登记时设置中心看不到该字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @Test
    void togglesRegisteredInUserPreferenceDefinition() {
        assertThat(SettingDefinitionType.USER_PREFERENCE.defaultFieldAccess())
            .containsKeys("multiTabMode", "multiTabGrouped", "multiTabNumbered");
    }

    /**
     * 只提交外观的个人偏好更新请求
     *
     * @param mode 外观取值
     * @return {@link SysUserPreferenceUpdateDTO} 稀疏更新请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private static SysUserPreferenceUpdateDTO modeUpdate(String mode) {
        return new SysUserPreferenceUpdateDTO(null, null, null, null, null, null, null, null, null, null, null, null,
            null, null, null, null, null, null, null, mode, null, null, null);
    }

    /**
     * 只把外观换掉的设置值，其余字段取代码默认
     *
     * @param mode 外观取值
     * @return {@link UserPreferenceSetting} 设置值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private static UserPreferenceSetting modeSetting(String mode) {
        UserPreferenceSetting base = UserPreferenceSetting.defaultSetting();
        return new UserPreferenceSetting(base.themeMode(), base.colorScheme(), base.grayscale(), base.colorWeak(),
            base.appSize(), base.fontFamily(), base.fontWeightMode(), base.radius(), base.layout(), base.navMode(), base.headerFullWidth(), base.sidebarWidth(),
            base.sidebarDark(), base.headerDark(), base.locale(), base.searchVisible(), base.multiTabVisible(),
            base.multiTabDraggable(), base.multiTabMiddleClose(), mode,
            base.multiTabGrouped(), base.multiTabNumbered(), base.timeZone());
    }

}
