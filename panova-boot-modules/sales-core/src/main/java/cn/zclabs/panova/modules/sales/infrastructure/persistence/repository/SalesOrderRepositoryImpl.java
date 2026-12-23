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

package cn.zclabs.panova.modules.sales.infrastructure.persistence.repository;

import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.time.TimeRanges;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.infrastructure.persistence.mybatis.PageSupport;
import cn.zclabs.panova.infrastructure.persistence.mybatis.UpdateConditions;
import cn.zclabs.panova.infrastructure.persistence.repository.AbstractRepositoryImpl;
import cn.zclabs.panova.infrastructure.tablefilter.TableFilterSql;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterCompiler;
import cn.zclabs.panova.modules.sales.api.enums.SalesOrderStatus;
import cn.zclabs.panova.modules.sales.application.assembler.SalesOrderAssembler;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderQueryDTO;
import cn.zclabs.panova.modules.sales.controller.vo.order.SalesOrderVO;
import cn.zclabs.panova.modules.sales.domain.entity.SalesOrder;
import cn.zclabs.panova.modules.sales.domain.model.SalesOrderApprovalCandidate;
import cn.zclabs.panova.modules.sales.domain.model.SalesOrderDailyTrend;
import cn.zclabs.panova.modules.sales.domain.model.SalesOrderDashboardMetrics;
import cn.zclabs.panova.modules.sales.domain.repository.SalesOrderRepository;
import cn.zclabs.panova.modules.sales.infrastructure.persistence.dataobject.SalesOrderDO;
import cn.zclabs.panova.modules.sales.infrastructure.persistence.mapper.SalesOrderMapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * 销售订单仓储实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-06
 */
@Repository
@RequiredArgsConstructor
public class SalesOrderRepositoryImpl
    extends AbstractRepositoryImpl<SalesOrder, SalesOrderVO, SalesOrderQueryDTO, SalesOrderDO, SalesOrderMapper>
    implements SalesOrderRepository {

    private final SalesOrderMapper salesOrderMapper;

    private final SalesOrderAssembler salesOrderAssembler;

    private final TableFilterCompiler tableFilterCompiler;

    @Override
    protected SalesOrderMapper mapper() {
        return salesOrderMapper;
    }

    @Override
    protected SalesOrderAssembler assembler() {
        return salesOrderAssembler;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-06
     */
    @Override
    public RPage<SalesOrderVO> findPage(SalesOrderQueryDTO queryDTO) {
        // 高级筛选在这里编译；租户条件和角色数据范围由 MyBatis 拦截器追加
        validateTimeRanges(queryDTO);
        IPage<SalesOrderDO> page = PageSupport.toPage(queryDTO);
        TableFilterSql filterSql = tableFilterCompiler.compile(queryDTO);
        IPage<SalesOrderDO> orderPage = salesOrderMapper.selectAdvancedPage(page, queryDTO, filterSql);
        return PageSupport.toResult(orderPage).map(salesOrderAssembler::toVO);
    }

    @Override
    public List<Long> findMatchingIds(SalesOrderQueryDTO query, long limit) {
        validateTimeRanges(query);
        return salesOrderMapper.selectMatchingIds(query, tableFilterCompiler.compile(query), limit);
    }

    @Override
    public long countMatching(SalesOrderQueryDTO query) {
        validateTimeRanges(query);
        return salesOrderMapper.selectMatchingCount(query, TableFilterSql.withoutOrderBy(tableFilterCompiler.compile(query)));
    }

    /**
     * 校验列表和导出共用的创建时间与更新时间范围，每个范围最多两项，开始时间必须早于结束时间
     *
     * @param query 查询条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static void validateTimeRanges(SalesOrderQueryDTO query) {
        if (query == null) {
            return;
        }
        TimeRanges.validateHalfOpen(query.getCreatedAt());
        TimeRanges.validateHalfOpen(query.getUpdatedAt());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-31
     */
    @Override
    public boolean updateStatus(Long id, Collection<SalesOrderStatus> from, SalesOrderStatus to) {
        // 状态列不随编辑更新，这里用条件更新单独写；租户和数据范围由拦截器追加
        LambdaUpdateWrapper<SalesOrderDO> wrapper = statusUpdate(from, to)
            .eq(SalesOrderDO::getId, id)
            .build();
        return salesOrderMapper.update(null, wrapper) > 0;
    }

    @Override
    public boolean updateStatus(Long id, Collection<SalesOrderStatus> from, SalesOrderStatus to,
                                Integer expectedVersion) {
        LambdaUpdateWrapper<SalesOrderDO> wrapper = statusUpdate(from, to)
            .eq(SalesOrderDO::getId, id)
            .eq(SalesOrderDO::getVersion, expectedVersion)
            .build();
        return salesOrderMapper.update(null, wrapper) == 1;
    }

    @Override
    public boolean updateEditable(SalesOrder patch, Integer expectedVersion) {
        // 提交前要按订单主键复查新归属是否仍在 WRITE 范围内
        SalesOrderDO update = salesOrderAssembler.toDO(patch);
        update.setVersion(expectedVersion);
        LambdaUpdateWrapper<SalesOrderDO> wrapper = UpdateConditions.lambda(SalesOrderDO.class)
            .eq(SalesOrderDO::getId, patch.getId())
            .in(SalesOrderDO::getStatus, SalesOrderStatus.EDITABLE.stream().map(Enum::name).toList())
            .build();
        return salesOrderMapper.update(update, wrapper) == 1;
    }

    @Override
    public boolean removeEditable(Long id, Integer expectedVersion) {
        LambdaUpdateWrapper<SalesOrderDO> wrapper = UpdateConditions.lambda(SalesOrderDO.class)
            .eq(SalesOrderDO::getId, id)
            .eq(SalesOrderDO::getVersion, expectedVersion)
            .in(SalesOrderDO::getStatus, SalesOrderStatus.EDITABLE.stream().map(Enum::name).toList())
            .set(SalesOrderDO::getDeleted, FlagUtils.toValue(true))
            .setSql("version = version + 1")
            .setUpdateAudit()
            .build();
        return salesOrderMapper.update(null, wrapper) == 1;
    }

    @Override
    public List<SalesOrderApprovalCandidate> findPendingApprovals(Long afterId, int limit) {
        return salesOrderMapper.selectPendingApprovals(afterId, limit);
    }

    @Override
    public void rejectTerminatedApprovals(Collection<SalesOrderApprovalCandidate> orders) {
        if (orders.isEmpty()) {
            return;
        }
        // 只更新读到的那一版订单，核对期间重新送审的订单保留新状态
        LambdaUpdateWrapper<SalesOrderDO> wrapper = statusUpdate(SalesOrderStatus.IN_APPROVAL, SalesOrderStatus.REJECTED)
            .build();
        wrapper.and(batch -> orders.forEach(order -> batch.or(row -> row
            .eq(SalesOrderDO::getId, order.id()).eq(SalesOrderDO::getVersion, order.version()))));
        salesOrderMapper.update(null, wrapper);
    }

    /**
     * 审批回调和启动补写共用状态条件、送审标记和版本递增规则
     *
     * @param from 允许更新的原状态
     * @param to   新状态
     * @return {@link UpdateConditions} 待补充订单条件的更新构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-31
     */
    private static UpdateConditions<SalesOrderDO> statusUpdate(Collection<SalesOrderStatus> from, SalesOrderStatus to) {
        return UpdateConditions.lambda(SalesOrderDO.class)
            .set(SalesOrderDO::getStatus, to.name())
            .set(SalesOrderDO::getApprovalSubmitted, true)
            .setSql("version = version + 1")
            .setUpdateAudit()
            .in(SalesOrderDO::getStatus, from.stream().map(Enum::name).toList());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-19
     */
    @Override
    public void saveAll(Collection<SalesOrder> orders) {
        saveBatch(orders);
    }

    @Override
    public SalesOrderDashboardMetrics findDashboardMetrics(Instant monthStart) {
        return Objects.requireNonNullElseGet(
            salesOrderMapper.selectDashboardMetrics(monthStart),
            SalesOrderDashboardMetrics::empty);
    }

    @Override
    public List<SalesOrderDailyTrend> findDailyOrderTrend(Instant since, String zoneId) {
        return Objects.requireNonNullElse(salesOrderMapper.selectDailyOrderTrend(since, zoneId), List.of());
    }

    @Override
    public SalesOrder findDeletedById(Long id) {
        return salesOrderAssembler.toEntity(salesOrderMapper.selectDeletedById(id));
    }

    @Override
    public boolean existsActiveBillNo(String billNo, Long excludeId) {
        return salesOrderMapper.selectActiveCountByBillNo(billNo, excludeId) > 0;
    }

    @Override
    public boolean restoreDeleted(Long id, Instant updatedAt, Long updatedBy, String updatedByName) {
        return salesOrderMapper.updateRestoreDeleted(id, updatedAt, updatedBy, updatedByName) == 1;
    }

    @Override
    public boolean purgeDeleted(Long id) {
        return salesOrderMapper.deletePurgedById(id) > 0;
    }

    @Override
    public boolean existsExtFieldKey(Long tenantId, String fieldKey) {
        return salesOrderMapper.selectExistsExtFieldKey(tenantId, fieldKey) != null;
    }
}
