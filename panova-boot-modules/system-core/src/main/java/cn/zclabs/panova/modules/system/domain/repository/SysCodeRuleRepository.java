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

import cn.zclabs.panova.modules.system.domain.entity.SysCodeRule;

import java.util.List;

/**
 * 编码规则仓储，{@code tenantId} 为 {@code null} 表示平台规则
 * <p>
 * 平台身份下统一租户条件不生效，所有方法都显式限定工作区
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
public interface SysCodeRuleRepository {

    /**
     * 按工作区和主键查询规则，不区分启用状态
     *
     * @param tenantId 租户 ID，平台规则为 {@code null}
     * @param id       规则主键
     * @return {@link SysCodeRule} 规则，不存在时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-22
     */
    SysCodeRule findById(Long tenantId, Long id);

    /**
     * 查询工作区内的规则，不区分启用状态
     *
     * @param tenantId 租户 ID，平台规则为 {@code null}
     * @param ruleCode 规则编码
     * @return {@link SysCodeRule} 规则，不存在时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    SysCodeRule findByRuleCode(Long tenantId, String ruleCode);

    /**
     * 查询工作区内的全部规则，按规则编码排序
     *
     * @param tenantId 租户 ID，平台规则为 {@code null}
     * @return {@link List} 规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    List<SysCodeRule> findAllByTenant(Long tenantId);

    /**
     * 新增规则，租户归属取实体上的租户 ID
     *
     * @param rule 规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    void save(SysCodeRule rule);

    /**
     * 按主键和版本号更新规则
     *
     * @param rule 规则，携带读取时的版本号
     * @return {@code boolean} 更新了一行时为 true，版本已变化时为 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    boolean update(SysCodeRule rule);

    /**
     * 按主键、工作区和预期版本逻辑删除规则并递增版本
     *
     * @param tenantId        租户 ID，平台规则为 {@code null}
     * @param id              规则主键
     * @param expectedVersion 预期乐观锁版本号
     * @return {@code boolean} 删除了恰好一行时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean removeByIdAndVersion(Long tenantId, Long id, Integer expectedVersion);

    /**
     * 删除所有租户中该编码的租户规则，不影响平台规则
     *
     * @param ruleCode 规则编码
     * @return {@code int} 删除的租户规则数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    int removeAllTenantRules(String ruleCode);
}
