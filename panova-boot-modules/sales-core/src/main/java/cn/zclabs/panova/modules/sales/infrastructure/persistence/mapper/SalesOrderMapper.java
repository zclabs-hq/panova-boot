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

package cn.zclabs.panova.modules.sales.infrastructure.persistence.mapper;

import cn.zclabs.panova.infrastructure.tablefilter.TableFilterSql;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderQueryDTO;
import cn.zclabs.panova.modules.sales.domain.model.SalesOrderApprovalCandidate;
import cn.zclabs.panova.modules.sales.domain.model.SalesOrderDailyTrend;
import cn.zclabs.panova.modules.sales.domain.model.SalesOrderDashboardMetrics;
import cn.zclabs.panova.modules.sales.infrastructure.persistence.dataobject.SalesOrderDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * 销售订单 Mapper
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-05
 */
@Mapper
public interface SalesOrderMapper extends BaseMapper<SalesOrderDO> {

    /**
     * 分页查询销售订单，字段占位符在执行前映射到当前 SQL 的列
     *
     * @param page      分页参数
     * @param queryDTO  查询条件
     * @param filterSql 已校验的筛选、排序与表格身份
     * @return {@link IPage} 分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-05
     */
    IPage<SalesOrderDO> selectAdvancedPage(IPage<SalesOrderDO> page, @Param("query") SalesOrderQueryDTO queryDTO,
                                           @Param("filterSql") TableFilterSql filterSql);

    /**
     * 按列表筛选和排序只查询订单 ID
     *
     * @param query     查询条件
     * @param filterSql 已校验的筛选和排序
     * @param limit     最多读取的条数
     * @return {@link List} 按列表顺序排列的订单 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    List<Long> selectMatchingIds(@Param("query") SalesOrderQueryDTO query,
                                 @Param("filterSql") TableFilterSql filterSql, @Param("limit") long limit);

    /**
     * 沿用列表筛选统计可见订单数
     *
     * @param query     查询条件
     * @param filterSql 已校验的筛选，调用时移除排序
     * @return {@code long} 订单数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    long selectMatchingCount(@Param("query") SalesOrderQueryDTO query, @Param("filterSql") TableFilterSql filterSql);

    /**
     * 按 ID 升序读取一批待审核订单，供启动时核对终止结果
     *
     * @param afterId 上一批最后一个订单 ID，首批为空
     * @param limit   单批最多读取的订单数
     * @return {@link List} 待核对的订单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-31
     */
    List<SalesOrderApprovalCandidate> selectPendingApprovals(@Param("afterId") Long afterId, @Param("limit") int limit);

    /**
     * 按当前租户和数据权限范围汇总销售订单各状态计数及本月订单数与金额
     *
     * @param monthStart 本月起始时刻（含）
     * @return {@link SalesOrderDashboardMetrics} 订单汇总指标
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    SalesOrderDashboardMetrics selectDashboardMetrics(@Param("monthStart") Instant monthStart);

    /**
     * 按当前租户和数据权限范围按日统计指定时间之后的下单数与金额
     *
     * @param since  统计起始时刻（含）
     * @param zoneId 统计归日使用的时区 ID
     * @return {@link List} 按日期升序排列的每日订单统计
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    List<SalesOrderDailyTrend> selectDailyOrderTrend(@Param("since") Instant since, @Param("zoneId") String zoneId);

    /**
     * 查询单条已逻辑删除的销售订单，供回收站恢复与清理前核对范围及业务前提
     *
     * @param id 订单 ID
     * @return {@link SalesOrderDO} 已删除订单，不存在或超出当前范围时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    SalesOrderDO selectDeletedById(@Param("id") Long id);

    /**
     * 统计当前租户内使用同一单据号且未删除的其他订单数量，用于恢复前唯一性复核
     *
     * @param billNo    单据号
     * @param excludeId 排除的订单 ID
     * @return {@code long} 冲突订单数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    long selectActiveCountByBillNo(@Param("billNo") String billNo, @Param("excludeId") Long excludeId);

    /**
     * 将已逻辑删除的销售订单恢复为未删除状态并递增版本号，租户与写数据权限由拦截器自动追加
     *
     * @param id            订单 ID
     * @param updatedAt     恢复时间
     * @param updatedBy     恢复人 ID
     * @param updatedByName 恢复人名称
     * @return {@code int} 受影响行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    int updateRestoreDeleted(@Param("id") Long id, @Param("updatedAt") Instant updatedAt,
                             @Param("updatedBy") Long updatedBy, @Param("updatedByName") String updatedByName);

    /**
     * 物理删除单条已逻辑删除的销售订单，租户与写数据权限由拦截器自动追加
     *
     * @param id 订单 ID
     * @return {@code int} 受影响行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    int deletePurgedById(@Param("id") Long id);

    /**
     * 查询使用该扩展字段键的订单，含回收站中的订单
     *
     * @param tenantId 当前工作区的租户 ID
     * @param fieldKey 原始扩展字段键
     * @return {@link Integer} 命中记录时返回 1，否则返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    Integer selectExistsExtFieldKey(@Param("tenantId") Long tenantId, @Param("fieldKey") String fieldKey);
}
