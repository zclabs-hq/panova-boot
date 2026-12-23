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

package cn.zclabs.panova.modules.sales.domain.repository;

import cn.zclabs.panova.infrastructure.persistence.repository.Repository;
import cn.zclabs.panova.modules.sales.api.enums.SalesOrderStatus;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderQueryDTO;
import cn.zclabs.panova.modules.sales.controller.vo.order.SalesOrderVO;
import cn.zclabs.panova.modules.sales.domain.entity.SalesOrder;
import cn.zclabs.panova.modules.sales.domain.model.SalesOrderApprovalCandidate;
import cn.zclabs.panova.modules.sales.domain.model.SalesOrderDailyTrend;
import cn.zclabs.panova.modules.sales.domain.model.SalesOrderDashboardMetrics;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

/**
 * 销售订单仓储
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-05
 */
public interface SalesOrderRepository extends Repository<SalesOrder, SalesOrderVO, SalesOrderQueryDTO, Long> {

    /**
     * 按订单列表的筛选和排序读取指定数量的主键
     *
     * @param query 列表筛选与排序
     * @param limit 最多读取的主键数
     * @return {@link List} 当前数据范围内的订单 ID，顺序与列表一致
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    List<Long> findMatchingIds(SalesOrderQueryDTO query, long limit);

    /**
     * 统计当前数据范围内满足订单列表筛选的记录数
     *
     * @param query 列表筛选与排序
     * @return {@code long} 符合筛选的记录数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    long countMatching(SalesOrderQueryDTO query);

    /**
     * 订单处在来源状态之一时改为目标状态，同时递增版本号，使此前打开的编辑表单因版本过期而无法保存
     *
     * @param id   订单 ID
     * @param from 允许的来源状态
     * @param to   目标状态
     * @return {@code boolean} 有一行被修改时为 true；来源状态不符或无权修改时为 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-31
     */
    boolean updateStatus(Long id, Collection<SalesOrderStatus> from, SalesOrderStatus to);

    /**
     * 订单处于来源状态且版本号匹配时改为目标状态并递增版本号，供人工提交审批与自动通过两段条件推进
     *
     * @param id              订单 ID
     * @param from            允许的来源状态
     * @param to              目标状态
     * @param expectedVersion 预期乐观锁版本
     * @return {@code boolean} 恰好更新 1 行时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean updateStatus(Long id, Collection<SalesOrderStatus> from, SalesOrderStatus to, Integer expectedVersion);

    /**
     * 仅在订单处于可编辑状态且版本匹配时更新非空字段并递增版本号，保留租户与 WRITE 数据范围条件
     *
     * @param patch           待更新字段（仅写入非空属性）
     * @param expectedVersion 预期乐观锁版本
     * @return {@code boolean} 恰好更新 1 行时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean updateEditable(SalesOrder patch, Integer expectedVersion);

    /**
     * 仅在订单处于可编辑状态且版本匹配时执行逻辑删除并递增版本号
     *
     * @param id              订单 ID
     * @param expectedVersion 预期乐观锁版本
     * @return {@code boolean} 恰好逻辑删除 1 行时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean removeEditable(Long id, Integer expectedVersion);

    /**
     * 按当前数据范围读取一批订单的列表字段
     *
     * @param ids 待导出的订单 ID
     * @return {@link List} 当前用户有权读取的订单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    List<SalesOrderVO> findVOByIds(Collection<Long> ids);

    /**
     * 批量新增订单，并将生成的 ID 写回订单实体
     *
     * @param orders 待写入的订单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-19
     */
    void saveAll(Collection<SalesOrder> orders);

    /**
     * 按 ID 升序读取一批待审核订单，供启动时核对终止结果
     *
     * @param afterId 上一批最后一个订单 ID，首批为空
     * @param limit   单批最多读取的订单数
     * @return {@link List} 待核对的订单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-31
     */
    List<SalesOrderApprovalCandidate> findPendingApprovals(Long afterId, int limit);

    /**
     * 将最新审批已终止的订单改为已拒绝，仅更新当前租户、状态仍为待审核且版本一致的订单
     *
     * @param orders 核对审批状态前读取的订单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-31
     */
    void rejectTerminatedApprovals(Collection<SalesOrderApprovalCandidate> orders);

    /**
     * 按当前用户数据范围汇总订单状态计数与本月订单金额
     *
     * @param monthStart 本月起始时刻（含）
     * @return {@link SalesOrderDashboardMetrics} 订单汇总指标
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    SalesOrderDashboardMetrics findDashboardMetrics(Instant monthStart);

    /**
     * 按当前用户数据范围按日统计指定时间之后的下单趋势
     *
     * @param since  统计起始时刻（含）
     * @param zoneId 统计归日使用的时区 ID
     * @return {@link List} 按日期升序的每日订单趋势
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    List<SalesOrderDailyTrend> findDailyOrderTrend(Instant since, String zoneId);

    /**
     * 按当前租户与数据权限范围查询单条已逻辑删除的销售订单
     *
     * @param id 订单 ID
     * @return {@link SalesOrder} 已删除订单，不存在或超出权限范围时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    SalesOrder findDeletedById(Long id);

    /**
     * 判断当前租户是否存在同单据号且未删除的其他订单
     *
     * @param billNo    单据号
     * @param excludeId 排除的订单 ID
     * @return {@code boolean} 存在冲突单据返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    boolean existsActiveBillNo(String billNo, Long excludeId);

    /**
     * 恢复单条已逻辑删除的销售订单
     *
     * @param id            订单 ID
     * @param updatedAt     恢复时间
     * @param updatedBy     恢复人 ID
     * @param updatedByName 恢复人名称
     * @return {@code boolean} 恢复成功返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    boolean restoreDeleted(Long id, Instant updatedAt, Long updatedBy, String updatedByName);

    /**
     * 物理删除单条已逻辑删除的销售订单
     *
     * @param id 订单 ID
     * @return {@code boolean} 实际删除行时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    boolean purgeDeleted(Long id);

    /**
     * 检查租户的订单是否仍保留指定扩展字段键，含回收站中的订单
     *
     * @param tenantId 当前工作区的租户 ID
     * @param fieldKey 原始扩展字段键
     * @return {@code boolean} 存在历史存储值时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean existsExtFieldKey(Long tenantId, String fieldKey);
}
