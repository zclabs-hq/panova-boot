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

package cn.zclabs.panova.modules.system.infrastructure.security;

import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.security.WorkspaceIpAllowHook;
import cn.zclabs.panova.modules.system.application.service.SysSettingValueService;
import cn.zclabs.panova.modules.system.domain.setting.IpAllowSetting;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 基于系统设置缓存校验工作区全请求 IP 白名单，平台与各租户策略相互隔离
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SysWorkspaceIpAllowHook implements WorkspaceIpAllowHook {

    private final SysSettingValueService sysSettingValueService;

    @Override
    public void assertRequestAllowed(Long tenantId, String clientIp) {
        IpAllowSetting policy = sysSettingValueService.getWorkspaceIpAllowSetting(tenantId);
        if (policy.appliesToAllRequests() && !policy.isAllowed(clientIp)) {
            log.warn("IP 不在工作区白名单内，已拒绝业务请求: tenantId={}, ip={}", tenantId, clientIp);
            throw BizException.i18n(ResultCode.FORBIDDEN, "auth.login.ip-not-allowed");
        }
    }
}
