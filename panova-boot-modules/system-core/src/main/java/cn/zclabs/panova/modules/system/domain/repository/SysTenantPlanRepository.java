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

import cn.zclabs.panova.infrastructure.persistence.repository.Repository;
import cn.zclabs.panova.modules.system.application.dto.tenant.plan.SysTenantPlanQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.plan.SysTenantPlanVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTenantPlan;

import java.util.List;

/**
 * 套餐查询与写入
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
public interface SysTenantPlanRepository extends Repository<SysTenantPlan, SysTenantPlanVO, SysTenantPlanQueryDTO, Long> {
    /**
     * 查询全部启用套餐
     *
     * @return {@link List} 套餐选项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    List<SysTenantPlanVO> findEnabled();

    /**
     * 检查编码重复
     *
     * @param code      编码
     * @param excludeId 排除的 ID
     * @return {@code boolean} 是否重复
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    boolean existsByCode(String code, Long excludeId);

    /**
     * 检查租户引用，包含停用和归档租户
     *
     * @param id 套餐 ID
     * @return {@code boolean} 是否被引用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    boolean existsTenantReference(Long id);
}
