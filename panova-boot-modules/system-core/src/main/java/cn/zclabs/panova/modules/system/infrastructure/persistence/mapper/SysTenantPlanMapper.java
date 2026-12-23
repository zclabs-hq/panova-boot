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

import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysTenantPlanDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 套餐数据库映射
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
@Mapper
public interface SysTenantPlanMapper extends BaseMapper<SysTenantPlanDO> {

    /**
     * 统计引用套餐的未删除租户
     *
     * @param planId 套餐 ID
     * @return {@code long} 引用数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    long selectTenantReferenceCount(@Param("planId") Long planId);
}
