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

import cn.zclabs.panova.modules.system.domain.model.TenantDailyGrowth;
import cn.zclabs.panova.modules.system.domain.model.TenantDashboardSummary;
import cn.zclabs.panova.modules.system.domain.model.TenantPlanDistribution;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysTenantDO;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * 租户 MyBatis Mapper 接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Mapper
public interface SysTenantMapper extends BaseMapper<SysTenantDO> {

    /**
     * 检查租户编码是否已被占用，已删除的租户仍占用原编码
     *
     * @param code      租户编码
     * @param excludeId 排除的租户 ID，可为空
     * @return {@code boolean} 是否存在该编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    boolean selectCodeExists(@Param("code") String code, @Param("excludeId") Long excludeId);

    /**
     * 按条件查询租户并带出套餐信息
     *
     * @param wrapper 查询条件，只引用租户表字段
     * @return {@link List} 租户数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    List<SysTenantDO> selectWithPlan(@Param(Constants.WRAPPER) Wrapper<SysTenantDO> wrapper);

    /**
     * 分页查询租户并带出套餐信息
     *
     * @param page    分页参数
     * @param wrapper 查询条件，只引用租户表字段
     * @return {@link IPage} 租户分页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    IPage<SysTenantDO> selectPageWithPlan(IPage<SysTenantDO> page, @Param(Constants.WRAPPER) Wrapper<SysTenantDO> wrapper);

    /**
     * 查询宽限结束后仍启用的租户
     *
     * @param today 当前日期
     * @return {@link List} 待停用租户
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    List<SysTenantDO> selectExpiredActive(@Param("today") LocalDate today);

    /**
     * 查询允许进入的候选租户
     *
     * @param ids   候选 ID
     * @param today 当前日期
     * @return {@link List} 租户名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    List<SysTenantDO> selectUsableNames(@Param("ids") List<Long> ids, @Param("today") LocalDate today);

    /**
     * 查询全部可进入租户
     *
     * @param today 当前日期
     * @return {@link List} 租户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    List<Long> selectUsableIds(@Param("today") LocalDate today);

    /**
     * 停用时再次检查到期日和套餐宽限期，避免误停用刚完成续期的租户
     *
     * @param id    租户 ID
     * @param today 当前日期
     * @return {@code int} 修改行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    int updateExpiredStatus(@Param("id") Long id, @Param("today") LocalDate today);

    /**
     * 汇总平台租户总数、正常启用数、临期数及停用或过期数
     *
     * @param today         当前基准日期
     * @param expiringUntil 临期判定截止日期（含）
     * @return {@link TenantDashboardSummary} 租户状态汇总
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    TenantDashboardSummary selectDashboardSummary(@Param("today") LocalDate today,
                                                  @Param("expiringUntil") LocalDate expiringUntil);

    /**
     * 按日汇总指定起始时间之后的新增租户数量
     *
     * @param since  统计起始时间（含）
     * @param zoneId 统计归日使用的时区 ID
     * @return {@link List} 按日期升序排列的每日新增数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    List<TenantDailyGrowth> selectDailyGrowth(@Param("since") Instant since, @Param("zoneId") String zoneId);

    /**
     * 统计各套餐下归属租户数量，按租户数倒序排列
     *
     * @return {@link List} 套餐租户分布列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    List<TenantPlanDistribution> selectPlanDistributions();
}
