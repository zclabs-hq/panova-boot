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

package cn.zclabs.panova.infrastructure.sensitive;

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.infrastructure.security.SecurityProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * 基于角色白名单的解除脱敏授权器
 * <p>
 * 当前用户的 {@link UserContext#roleCodes()} 与 unmaskRoleCodes 有交集时允许输出原值，不按字段类型分别授权
 * 未配置允许角色、无当前角色或读取配置及上下文失败时返回拒绝
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RoleBasedUnmaskAuthorizer implements UnmaskAuthorizer {

    private final SecurityProperties securityProperties;

    /**
     * 每次读取当前角色和配置，判断是否允许返回字段原值，读取失败时记录错误并拒绝
     *
     * @param type 敏感字段类型，不参与本实现的角色判断，仅用于错误日志
     * @return {@code boolean} 角色命中白名单时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    @Override
    public boolean canUnmask(SensitiveType type) {
        try {
            // 1. 读取解除脱敏角色白名单，未配置即视为无人可见明文
            Set<String> whitelist = securityProperties.getFieldMasking().getUnmaskRoleCodes();
            if (ObjectUtils.isEmpty(whitelist)) {
                return false;
            }

            // 2. 读取当前租户下的角色，未登录或没有角色时始终脱敏
            List<String> roleCodes = UserContextHolder.get().roleCodes();
            if (ObjectUtils.isEmpty(roleCodes)) {
                return false;
            }

            // 3. 当前角色在允许列表中时才输出明文
            return roleCodes.stream().anyMatch(whitelist::contains);
        } catch (RuntimeException ex) {
            // 判断过程中出现异常时仍然脱敏，避免未经授权就输出明文
            log.error("解除脱敏判定失败，按脱敏处理: type={}", type, ex);
            return false;
        }
    }
}
