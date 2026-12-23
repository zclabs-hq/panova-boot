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

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysSettingCapabilitiesVO;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysSettingLoginPageVO;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysSettingViewVO;
import cn.zclabs.panova.modules.system.domain.setting.LoginIdentitySetting;
import cn.zclabs.panova.modules.system.domain.setting.PasswordSetting;
import cn.zclabs.panova.modules.system.domain.setting.UserPreferenceSetting;
import cn.zclabs.panova.modules.system.infrastructure.capability.CapabilityRegistry;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 当前登录上下文的运行时设置服务，为应用标题、水印等公共能力提供生效值
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Service
@RequiredArgsConstructor
public class SysSettingRuntimeService {

    private final CapabilityRegistry capabilityRegistry;

    private final SysOAuthLoginService sysOAuthLoginService;
    private final SysSettingValueService sysSettingValueService;

    /**
     * 获取当前登录上下文的生效设置；平台身份读取平台值，租户身份读取逐字段合并后的租户值
     *
     * @return {@link SysSettingViewVO} 当前上下文强类型设置结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public SysSettingViewVO getCurrentSettings() {
        Long tenantId = UserContextHolder.tenantId();
        return ObjectUtils.isEmpty(tenantId)
            ? sysSettingValueService.getPlatformSettings()
            : sysSettingValueService.getTenantSelfSettings(tenantId);
    }

    /**
     * 获取当前工作区的用户偏好默认值；平台身份读取平台值，租户身份读取租户可见字段覆盖后的值
     *
     * @return {@link UserPreferenceSetting} 偏好默认值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    public UserPreferenceSetting getCurrentUserPreference() {
        return sysSettingValueService.getUserPreferenceSetting(UserContextHolder.tenantId());
    }

    /**
     * 获取密码策略；密码策略只在平台级生效，平台和租户身份读到的是同一份
     *
     * @return {@link PasswordSetting} 密码策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    public PasswordSetting getPasswordPolicy() {
        return sysSettingValueService.getPlatformPasswordSetting();
    }

    /**
     * 获取登录页配置，供登录页在无登录态时展示；登录时还不知道租户，全部读取平台值
     * 登录方式先列填写表单的方式，再列设置中已开启且插件已启用的扫码平台
     *
     * @param loginDevice 登录端类型
     * @return {@link SysSettingLoginPageVO} 登录页配置结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public SysSettingLoginPageVO getLoginPage(String loginDevice) {
        LoginIdentitySetting loginIdentity = sysSettingValueService.getPlatformLoginIdentitySetting();
        List<IdentityType> identityTypes = new ArrayList<>(loginIdentity.enabledIdentityTypes());
        identityTypes.addAll(sysOAuthLoginService.listEnabledIdentityTypes(loginDevice));
        return SysSettingLoginPageVO.builder()
            .copyright(sysSettingValueService.getPlatformCopyright())
            .identityTypes(List.copyOf(identityTypes))
            .rememberMeEnabled(loginIdentity.rememberMeEnabled())
            .build();
    }

    /**
     * 获取当前实例已装配的可选业务模块与已启用的技术插件能力清单
     *
     * @return {@link SysSettingCapabilitiesVO} 能力清单结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public SysSettingCapabilitiesVO getCapabilities() {
        return SysSettingCapabilitiesVO.builder()
            .modules(capabilityRegistry.modules())
            .plugins(capabilityRegistry.plugins())
            .build();
    }
}
