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

package cn.zclabs.panova.modules.system.domain.repository;


/**
 * 租户月度成功用量
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
public interface SysTenantUsageRepository {
    /**
     * 查询指定月份的已用量，没有发送时为零
     *
     * @param tenantId 租户
     * @param code     配额编码
     * @param period   月份
     * @return {@code long} 月度已用量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    long findUsed(Long tenantId, String code, String period);

    /**
     * 渠道受理成功后由数据库将用量加一，避免并发更新漏计，不再检查当前额度上限
     *
     * @param tenantId 租户
     * @param code     配额编码
     * @param period   受理月份
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    void increment(Long tenantId, String code, String period);

    /**
     * 清理超过保留期的月份
     *
     * @param periodBefore 最早保留月份
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    void removeHistory(String periodBefore);
}
