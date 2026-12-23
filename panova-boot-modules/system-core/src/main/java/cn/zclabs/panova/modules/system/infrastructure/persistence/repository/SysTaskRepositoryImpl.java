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

package cn.zclabs.panova.modules.system.infrastructure.persistence.repository;

import cn.zclabs.panova.common.core.PageQuery;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.persistence.mybatis.PageSupport;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.infrastructure.persistence.mybatis.UpdateConditions;
import cn.zclabs.panova.modules.system.api.enums.TaskStatus;
import cn.zclabs.panova.modules.system.application.assembler.SysTaskAssembler;
import cn.zclabs.panova.modules.system.application.dto.task.SysTaskMineQueryDTO;
import cn.zclabs.panova.modules.system.domain.constants.SystemFileTypes;
import cn.zclabs.panova.modules.system.domain.entity.SysTask;
import cn.zclabs.panova.modules.system.domain.model.MonitorTaskQueueSummary;
import cn.zclabs.panova.modules.system.domain.repository.SysTaskRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysTaskDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysTaskMapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

/**
 * 后台任务仓储实现；状态写入都带状态条件，不靠乐观锁版本号，心跳和计数可以与取消并发
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-23
 */
@Repository
@RequiredArgsConstructor
public class SysTaskRepositoryImpl implements SysTaskRepository {

    /**
     * 数据库中的等待和执行状态，共用同一组取值判断任务是否仍可处理
     */
    private static final List<String> ACTIVE_STATUS_NAMES = TaskStatus.ACTIVE.stream().map(Enum::name).toList();

    private final SysTaskMapper sysTaskMapper;

    private final SysTaskAssembler sysTaskAssembler;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Override
    public void save(SysTask task) {
        SysTaskDO data = sysTaskAssembler.toDO(task);
        sysTaskMapper.insert(data);
        task.setId(data.getId());
        task.setTenantId(data.getTenantId());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Override
    public SysTask findById(Long id) {
        return id == null ? null : sysTaskAssembler.toEntity(sysTaskMapper.selectById(id));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Override
    public RPage<SysTask> findOwnerPage(Long tenantId, Long ownerId, Instant since, PageQuery page) {
        return PageSupport.toResult(sysTaskMapper.selectOwnerPage(PageSupport.toPage(page), tenantId, ownerId, since),
            sysTaskAssembler::toEntity);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Override
    public RPage<SysTask> findOwnerPage(Long tenantId, Long ownerId, Instant since, SysTaskMineQueryDTO query,
                                        List<String> types) {
        return PageSupport.toResult(
            sysTaskMapper.selectOwnerFilteredPage(PageSupport.toPage(query), tenantId, ownerId, since, query, types,
                SystemFileTypes.TASK_RESULT),
            sysTaskAssembler::toEntity);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Override
    public long countActive(Long tenantId, Long ownerId, String type) {
        var conditions = ownerActiveConditions(tenantId, ownerId).eqAlways(SysTaskDO::getType, type);
        return sysTaskMapper.selectCount(conditions.build());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Override
    public long countOwnerActive(Long tenantId, Long ownerId) {
        return sysTaskMapper.selectCount(ownerActiveConditions(tenantId, ownerId).build());
    }

    /**
     * 限定本人在指定工作区等待或执行中的任务
     * 平台请求的租户 ID 为空，须显式匹配平台记录，逻辑删除由框架过滤
     *
     * @param tenantId 工作区租户，平台为空
     * @param ownerId  任务发起人
     * @return {@link QueryConditions} 工作区、发起人和状态过滤条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private static QueryConditions<SysTaskDO> ownerActiveConditions(Long tenantId, Long ownerId) {
        var conditions = QueryConditions.lambda(SysTaskDO.class)
            .eqAlways(SysTaskDO::getCreatedBy, ownerId)
            .inAlways(SysTaskDO::getStatus, ACTIVE_STATUS_NAMES);
        return tenantId == null ? conditions.isNull(SysTaskDO::getTenantId)
            : conditions.eqAlways(SysTaskDO::getTenantId, tenantId);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Override
    public boolean start(Long id, Instant now) {
        LambdaUpdateWrapper<SysTaskDO> wrapper = UpdateConditions.lambda(SysTaskDO.class)
            .eq(SysTaskDO::getId, id)
            .eq(SysTaskDO::getStatus, TaskStatus.PENDING.name())
            .set(SysTaskDO::getStatus, TaskStatus.RUNNING.name())
            .set(SysTaskDO::getStartedAt, now)
            .set(SysTaskDO::getHeartbeatAt, now)
            .set(SysTaskDO::getUpdatedAt, now)
            .build();
        return sysTaskMapper.update(null, wrapper) > 0;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Override
    public boolean updateProgress(Long id, int succeeded, int failed, Instant now) {
        LambdaUpdateWrapper<SysTaskDO> wrapper = UpdateConditions.lambda(SysTaskDO.class)
            .eq(SysTaskDO::getId, id)
            .eq(SysTaskDO::getStatus, TaskStatus.RUNNING.name())
            .set(SysTaskDO::getSucceeded, succeeded)
            .set(SysTaskDO::getFailed, failed)
            .set(SysTaskDO::getHeartbeatAt, now)
            .set(SysTaskDO::getUpdatedAt, now)
            .build();
        return sysTaskMapper.update(null, wrapper) > 0;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Override
    public boolean touchHeartbeat(Long id, Long ownerId, Instant now) {
        UpdateConditions<SysTaskDO> conditions = UpdateConditions.lambda(SysTaskDO.class)
            .eq(SysTaskDO::getId, id)
            .eq(SysTaskDO::getStatus, TaskStatus.RUNNING.name())
            .set(SysTaskDO::getHeartbeatAt, now)
            .set(SysTaskDO::getUpdatedAt, now);
        if (ownerId != null) {
            conditions.eq(SysTaskDO::getCreatedBy, ownerId);
        }
        return sysTaskMapper.update(null, conditions.build()) > 0;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Override
    public boolean finish(SysTask task) {
        UpdateConditions<SysTaskDO> conditions = UpdateConditions.lambda(SysTaskDO.class)
            .eq(SysTaskDO::getId, task.getId())
            .eq(SysTaskDO::getStatus, TaskStatus.RUNNING.name())
            .set(SysTaskDO::getStatus, task.getStatus().name())
            .set(SysTaskDO::getSucceeded, task.getSucceeded())
            .set(SysTaskDO::getFailed, task.getFailed())
            .setJsonb(SysTaskDO::getResult, task.getResult())
            .set(SysTaskDO::getResultFileId, task.getResultFileId())
            .set(SysTaskDO::getErrorCode, task.getErrorCode())
            .set(SysTaskDO::getFinishedAt, task.getFinishedAt())
            .set(SysTaskDO::getHeartbeatAt, task.getFinishedAt())
            .set(SysTaskDO::getUpdatedAt, task.getFinishedAt());
        if (task.getExpiresAt() != null) {
            conditions.set(SysTaskDO::getExpiresAt, task.getExpiresAt());
        }
        return sysTaskMapper.update(null, conditions.build()) > 0;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Override
    public boolean cancel(Long id, Long ownerId, String userName, Instant now) {
        LambdaUpdateWrapper<SysTaskDO> wrapper = UpdateConditions.lambda(SysTaskDO.class)
            .eq(SysTaskDO::getId, id)
            .eq(SysTaskDO::getCreatedBy, ownerId)
            .in(SysTaskDO::getStatus, ACTIVE_STATUS_NAMES)
            .set(SysTaskDO::getStatus, TaskStatus.CANCELLED.name())
            .set(SysTaskDO::getFinishedAt, now)
            .set(SysTaskDO::getUpdatedAt, now)
            .set(SysTaskDO::getUpdatedBy, ownerId)
            .set(SysTaskDO::getUpdatedByName, userName)
            .build();
        return sysTaskMapper.update(null, wrapper) > 0;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Override
    public int clear(List<Long> ids, Long ownerId, String userName, Instant now) {
        LambdaUpdateWrapper<SysTaskDO> wrapper = UpdateConditions.lambda(SysTaskDO.class)
            .in(SysTaskDO::getId, ids)
            .eq(SysTaskDO::getCreatedBy, ownerId)
            .in(SysTaskDO::getStatus, List.of(TaskStatus.SUCCEEDED.name(), TaskStatus.FAILED.name(),
                TaskStatus.CANCELLED.name(), TaskStatus.EXPIRED.name()))
            .set(SysTaskDO::getDeleted, FlagUtils.toValue(true))
            .set(SysTaskDO::getUpdatedAt, now)
            .set(SysTaskDO::getUpdatedBy, ownerId)
            .set(SysTaskDO::getUpdatedByName, userName)
            .build();
        return sysTaskMapper.update(null, wrapper);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-30
     */
    @Override
    public List<SysTask> failInterrupted(Instant threshold, String errorCode, Instant now) {
        return sysTaskMapper.updateInterrupted(threshold, errorCode, now).stream().map(sysTaskAssembler::toEntity).toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Override
    public boolean failActive(Long id, String errorCode, Instant now) {
        return sysTaskMapper.updateActiveToFailed(id, errorCode, now) > 0;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Override
    public List<SysTask> findExpired(Instant now, int limit) {
        return sysTaskMapper.selectExpired(now, limit).stream().map(sysTaskAssembler::toEntity).toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Override
    public void markExpired(Long id, Instant now) {
        sysTaskMapper.updateExpired(id, now);
    }


    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Override
    public SysTask findForUpdate(Long id) {
        return id == null ? null : sysTaskAssembler.toEntity(sysTaskMapper.selectForUpdate(id));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Override
    public SysTask recordItem(Long id, Long ownerId, int index, String file, Instant now) {
        return sysTaskAssembler.toEntity(sysTaskMapper.updateItemRecorded(id, ownerId, index, file, now));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Override
    public void lockSubmissions(Long tenantId, Long userId, String type) {
        sysTaskMapper.selectSubmissionLock("task:%s:%s:%s".formatted(tenantId, userId, type));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Override
    public void recordRetry(Long id, Long retryId) {
        sysTaskMapper.updateRetryId(id, retryId);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Override
    public void recordTotal(Long id, int total) {
        sysTaskMapper.update(null, UpdateConditions.lambda(SysTaskDO.class).eq(SysTaskDO::getId, id)
            .eq(SysTaskDO::getStatus, TaskStatus.RUNNING.name()).set(SysTaskDO::getTotal, total).build());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Override
    public boolean recordSelection(Long id, List<Long> ids) {
        return sysTaskMapper.updateRecordIds(id, JsonUtils.toJson(ids), ids.size()) == 1;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @Override
    public MonitorTaskQueueSummary countMonitorSummary(Instant failedSince) {
        long pending = sysTaskMapper.selectCount(QueryConditions.lambda(SysTaskDO.class)
            .eqAlways(SysTaskDO::getStatus, TaskStatus.PENDING.name())
            .build());
        long running = sysTaskMapper.selectCount(QueryConditions.lambda(SysTaskDO.class)
            .eqAlways(SysTaskDO::getStatus, TaskStatus.RUNNING.name())
            .build());
        long failed = sysTaskMapper.selectCount(QueryConditions.lambda(SysTaskDO.class)
            .eqAlways(SysTaskDO::getStatus, TaskStatus.FAILED.name())
            .ge(SysTaskDO::getFinishedAt, failedSince)
            .build());
        return new MonitorTaskQueueSummary(pending, running, failed);
    }
}
