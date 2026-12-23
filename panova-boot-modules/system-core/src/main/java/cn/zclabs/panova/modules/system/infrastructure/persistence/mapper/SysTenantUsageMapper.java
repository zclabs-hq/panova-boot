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

package cn.zclabs.panova.modules.system.infrastructure.persistence.mapper;

import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysTenantUsageDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 月度成功用量累计
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
@Mapper
public interface SysTenantUsageMapper extends BaseMapper<SysTenantUsageDO> {
    /**
     * 首次插入与并发累计使用同一条语句
     *
     * @param id       新记录主键
     * @param tenantId 租户
     * @param code     配额编码
     * @param period   受理月份
     * @return {@code int} 影响行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    int insertOrIncrement(@Param("id") Long id, @Param("tenantId") Long tenantId,
                          @Param("code") String code, @Param("period") String period);

}
