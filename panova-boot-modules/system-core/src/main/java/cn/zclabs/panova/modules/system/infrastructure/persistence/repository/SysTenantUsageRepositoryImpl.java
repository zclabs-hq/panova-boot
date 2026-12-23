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

package cn.zclabs.panova.modules.system.infrastructure.persistence.repository;

import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantUsageRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysTenantUsageDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysTenantUsageMapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Repository;

/**
 * 月度成功用量仓储
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-08
 */
@Repository
@RequiredArgsConstructor
public class SysTenantUsageRepositoryImpl implements SysTenantUsageRepository {
    private final SysTenantUsageMapper sysTenantUsageMapper;

    @Override
    public long findUsed(Long tenantId, String code, String period) {
        SysTenantUsageDO row = sysTenantUsageMapper.selectOne(
            QueryConditions.lambda(SysTenantUsageDO.class).eqAlways(SysTenantUsageDO::getTenantId, tenantId)
                .eqAlways(SysTenantUsageDO::getQuotaCode, code).eqAlways(SysTenantUsageDO::getPeriod, period).build());
        return row == null ? 0 : row.getUsed();
    }

    @Override
    public void increment(Long tenantId, String code, String period) {
        sysTenantUsageMapper.insertOrIncrement(IdWorker.getId(), tenantId, code, period);
    }

    @Override
    public void removeHistory(String periodBefore) {
        if (StringUtils.isBlank(periodBefore)) {
            return;
        }
        // 月度统计表没有逻辑删除列，清理按统一的月份边界直接删除
        var conditions = QueryConditions.lambda(SysTenantUsageDO.class)
            .lt(SysTenantUsageDO::getPeriod, periodBefore);
        sysTenantUsageMapper.delete(conditions.build());
    }
}
