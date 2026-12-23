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
import cn.zclabs.panova.modules.system.application.dto.tenant.SysTenantQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.domain.model.TenantDailyGrowth;
import cn.zclabs.panova.modules.system.domain.model.TenantDashboardSummary;
import cn.zclabs.panova.modules.system.domain.model.TenantPlanDistribution;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 租户仓储接口，定义租户聚合根的持久化操作
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
public interface SysTenantRepository extends Repository<SysTenant, SysTenantVO, SysTenantQueryDTO, Long> {

    /**
     * 列出已过到期日及宽限期且仍处于 ACTIVE 的租户
     *
     * @param today 判定基准日期（通常为当前日期）
     * @return {@link List} 已到期的启用租户列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    List<SysTenant> findExpiredActive(LocalDate today);

    /**
     * 批量查询可进入租户（启用且未过到期日及宽限期）的 ID 到名称映射
     *
     * @param ids 租户 ID 集合
     * @return {@link Map} 租户 ID → 名称映射；入参为空或无命中时返回空 Map
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    Map<Long, String> findUsableNameMapByIds(Collection<Long> ids);

    /**
     * 判断指定 code 是否已被其他租户占用（用于编码唯一性校验）
     *
     * @param code      待校验的租户编码
     * @param excludeId 更新场景的当前租户ID；创建场景传 null
     * @return {@code boolean} true 表示已存在冲突
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    boolean existsByCode(String code, Long excludeId);

    /**
     * 判断指定名称（简称）是否已被其他租户占用（用于名称唯一性校验）
     *
     * @param name      待校验的租户名称（简称）
     * @param excludeId 更新场景的当前租户ID；创建场景传 null
     * @return {@code boolean} true 表示已存在冲突
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    boolean existsByName(String name, Long excludeId);

    /**
     * 判断指定全称是否已被其他租户占用（用于全称唯一性校验）
     *
     * @param fullName  待校验的租户全称
     * @param excludeId 更新场景的当前租户ID；创建场景传 null
     * @return {@code boolean} true 表示已存在冲突
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    boolean existsByFullName(String fullName, Long excludeId);

    /**
     * 仅修改状态字段（不修改其他字段，也不依赖实体的非空字段更新策略）
     *
     * @param id      租户ID
     * @param status  目标状态
     * @param version 当前版本号（乐观锁）
     * @return {@code int} 实际更新行数（0 表示版本不匹配或租户不存在）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    int updateStatus(Long id, Integer status, Integer version);

    /**
     * 按预期来源状态条件变更租户状态并递增版本（不覆盖其他字段）
     *
     * @param id             租户 ID
     * @param expectedStatus 预期来源状态
     * @param targetStatus   目标状态
     * @return {@code int} 实际更新行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    int updateStatusIfSource(Long id, Integer expectedStatus, Integer targetStatus);

    /**
     * 按预期版本原子递增租户版本号与更新审计字段
     *
     * @param id              租户 ID
     * @param expectedVersion 预期乐观锁版本
     * @return {@code boolean} 恰好更新 1 行时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean incrementVersion(Long id, Integer expectedVersion);

    /**
     * 用一条 SQL 检查租户仍为 ACTIVE 且已过到期日及宽限期，再将其停用，避免误停用扫描后已续期的租户
     *
     * @param id    租户ID
     * @param today 判定基准日期（通常为当前日期）
     * @return {@code int} 实际更新行数（0 表示已被续期、已改状态或不存在，本次跳过）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    int disableIfExpired(Long id, LocalDate today);

    /**
     * 是否有租户指定了该存储，包含已停用和已归档的租户
     *
     * @param fileStorageCode 存储标识
     * @return {@code boolean} 有租户指定时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    boolean existsByFileStorageCode(String fileStorageCode);

    /**
     * 查询全部可进入的租户 ID：已启用且未过到期日及宽限期
     *
     * @return {@link List} 租户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    List<Long> findUsableIds();

    /**
     * 按提醒节点查询启用租户，带出当前套餐宽限
     *
     * @param dates 到期日期
     * @return {@link List} 候选租户
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    List<SysTenant> findExpiringOn(List<LocalDate> dates);

    /**
     * 汇总平台工作台租户状态指标
     *
     * @param today         当前基准日期
     * @param expiringUntil 临期窗口截止日期（含）
     * @return {@link TenantDashboardSummary} 租户状态汇总
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    TenantDashboardSummary findDashboardSummary(LocalDate today, LocalDate expiringUntil);

    /**
     * 按日查询指定时间之后新增租户数量
     *
     * @param since  统计起始时间（含）
     * @param zoneId 统计归日使用的时区 ID
     * @return {@link List} 按日期升序排列的每日新增租户数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    List<TenantDailyGrowth> findDailyGrowth(Instant since, String zoneId);

    /**
     * 统计各套餐下归属租户分布
     *
     * @return {@link List} 套餐租户分布列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    List<TenantPlanDistribution> findPlanDistributions();
}
