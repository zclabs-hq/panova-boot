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

import cn.zclabs.panova.modules.system.api.tenant.SysTenantApi;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 供其他模块确认租户是否可用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Service
@RequiredArgsConstructor
public class SysTenantApiService implements SysTenantApi {

    private final SysTenantRepository sysTenantRepository;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @Override
    public boolean isActive(Long tenantId) {
        if (tenantId == null) {
            return false;
        }
        SysTenant tenant = sysTenantRepository.findById(tenantId);
        return tenant != null && tenant.isActive() && !tenant.isExpired();
    }
}
