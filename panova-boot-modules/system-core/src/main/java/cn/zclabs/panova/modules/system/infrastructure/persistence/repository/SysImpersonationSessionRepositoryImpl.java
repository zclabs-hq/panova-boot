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

import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.infrastructure.persistence.mybatis.UpdateConditions;
import cn.zclabs.panova.infrastructure.persistence.repository.AbstractRepositoryImpl;
import cn.zclabs.panova.modules.system.api.enums.ImpersonationStatus;
import cn.zclabs.panova.modules.system.application.assembler.SysImpersonationSessionAssembler;
import cn.zclabs.panova.modules.system.application.dto.auth.SysImpersonationQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysImpersonationSessionVO;
import cn.zclabs.panova.modules.system.domain.entity.SysImpersonationSession;
import cn.zclabs.panova.modules.system.domain.repository.SysImpersonationSessionRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysImpersonationSessionDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysImpersonationSessionMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

/**
 * 平台代入审计仓储实现：{@code sys_impersonation_session} 的 DO 标注 {@code @TenantIgnoreTable}，排除自动租户条件，
 * 本实现按 {@code actor_user_id} / {@code target_tenant_id} / {@code token_value_hash} 等审计字段限定查询和更新范围
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-22
 */
@Repository
@RequiredArgsConstructor
public class SysImpersonationSessionRepositoryImpl extends
    AbstractRepositoryImpl<SysImpersonationSession, SysImpersonationSessionVO, SysImpersonationQueryDTO,
        SysImpersonationSessionDO, SysImpersonationSessionMapper> implements SysImpersonationSessionRepository {

    private final SysImpersonationSessionMapper sysImpersonationSessionMapper;

    private final SysImpersonationSessionAssembler sysImpersonationSessionAssembler;

    @Override
    protected SysImpersonationSessionMapper mapper() {
        return sysImpersonationSessionMapper;
    }

    @Override
    protected SysImpersonationSessionAssembler assembler() {
        return sysImpersonationSessionAssembler;
    }

    @Override
    public SysImpersonationSession findByTokenValueHash(String tokenValueHash) {
        if (StringUtils.isBlank(tokenValueHash)) {
            return null;
        }
        LambdaQueryWrapper<SysImpersonationSessionDO> wrapper = QueryConditions.lambda(SysImpersonationSessionDO.class)
            .eqAlways(SysImpersonationSessionDO::getTokenValueHash, tokenValueHash)
            .build();
        return sysImpersonationSessionAssembler.toEntity(sysImpersonationSessionMapper.selectOne(wrapper));
    }

    @Override
    public List<SysImpersonationSession> findActiveByTokenHashOrActorUserId(String tokenValueHash, Long actorUserId) {
        boolean byToken = StringUtils.isNotBlank(tokenValueHash);
        boolean byActor = actorUserId != null;
        if (!byToken && !byActor) {
            return List.of();
        }
        // 两个条件都有值时才在中间加 OR；只有一个条件时直接用它，否则会拼出不完整的 SQL
        LambdaQueryWrapper<SysImpersonationSessionDO> wrapper = QueryConditions.lambda(SysImpersonationSessionDO.class)
            .eqAlways(SysImpersonationSessionDO::getStatus, ImpersonationStatus.ACTIVE.getCode())
            .and(nested -> {
                nested.eqIf(SysImpersonationSessionDO::getTokenValueHash, tokenValueHash, byToken);
                if (byToken && byActor) {
                    nested.or();
                }
                nested.eqIf(SysImpersonationSessionDO::getActorUserId, actorUserId, byActor);
            })
            .build();
        return sysImpersonationSessionMapper.selectList(wrapper).stream()
            .map(sysImpersonationSessionAssembler::toEntity).toList();
    }

    @Override
    public int terminateById(Long sessionId, ImpersonationStatus targetStatus, Instant endedAt) {
        if (sessionId == null || targetStatus == null || endedAt == null) {
            return 0;
        }
        // 仅当当前为 ACTIVE 才更新，避免重复终结改写 endedAt / endReason，结束原因跟目标状态走
        LambdaUpdateWrapper<SysImpersonationSessionDO> wrapper = UpdateConditions.lambda(SysImpersonationSessionDO.class)
            .eq(SysImpersonationSessionDO::getId, sessionId)
            .eq(SysImpersonationSessionDO::getStatus, ImpersonationStatus.ACTIVE.getCode())
            .set(SysImpersonationSessionDO::getStatus, targetStatus.getCode())
            .set(SysImpersonationSessionDO::getEndedAt, endedAt)
            .set(SysImpersonationSessionDO::getEndReason, targetStatus.getEndReason())
            .set(SysImpersonationSessionDO::getUpdatedAt, endedAt)
            .setSql("version = version + 1")
            .build();
        return sysImpersonationSessionMapper.update(null, wrapper);
    }

    @Override
    public List<Long> findTimedOutActiveTargetUserIds(Instant startedBefore) {
        if (startedBefore == null) {
            return List.of();
        }
        LambdaQueryWrapper<SysImpersonationSessionDO> wrapper = QueryConditions.lambda(SysImpersonationSessionDO.class)
            .select(SysImpersonationSessionDO::getTargetUserId)
            .eqAlways(SysImpersonationSessionDO::getStatus, ImpersonationStatus.ACTIVE.getCode())
            .lt(SysImpersonationSessionDO::getStartedAt, startedBefore)
            .build();
        return sysImpersonationSessionMapper.selectList(wrapper).stream()
            .map(SysImpersonationSessionDO::getTargetUserId).distinct().toList();
    }

    @Override
    public int expireTimedOutActive(Instant startedBefore, Instant endedAt) {
        if (startedBefore == null || endedAt == null) {
            return 0;
        }
        // 批量把开始时间早于阈值且仍 ACTIVE 的行改写为 EXPIRED，避免一条条先读再改，结束原因跟 EXPIRED 状态走
        LambdaUpdateWrapper<SysImpersonationSessionDO> wrapper = UpdateConditions.lambda(SysImpersonationSessionDO.class)
            .eq(SysImpersonationSessionDO::getStatus, ImpersonationStatus.ACTIVE.getCode())
            .lt(SysImpersonationSessionDO::getStartedAt, startedBefore)
            .set(SysImpersonationSessionDO::getStatus, ImpersonationStatus.EXPIRED.getCode())
            .set(SysImpersonationSessionDO::getEndedAt, endedAt)
            .set(SysImpersonationSessionDO::getEndReason, ImpersonationStatus.EXPIRED.getEndReason())
            .set(SysImpersonationSessionDO::getUpdatedAt, endedAt)
            .setSql("version = version + 1")
            .build();
        return sysImpersonationSessionMapper.update(null, wrapper);
    }

    @Override
    public List<SysImpersonationSession> findActiveByTargetUserId(Long targetUserId) {
        if (targetUserId == null) {
            return List.of();
        }
        LambdaQueryWrapper<SysImpersonationSessionDO> wrapper = QueryConditions.lambda(SysImpersonationSessionDO.class)
            .eqAlways(SysImpersonationSessionDO::getTargetUserId, targetUserId)
            .eqAlways(SysImpersonationSessionDO::getStatus, ImpersonationStatus.ACTIVE.getCode())
            .build();
        return sysImpersonationSessionMapper.selectList(wrapper).stream()
            .map(sysImpersonationSessionAssembler::toEntity).toList();
    }

    @Override
    public List<SysImpersonationSession> findActiveByTargetTenantId(Long targetTenantId) {
        if (targetTenantId == null) {
            return List.of();
        }
        LambdaQueryWrapper<SysImpersonationSessionDO> wrapper = QueryConditions.lambda(SysImpersonationSessionDO.class)
            .eqAlways(SysImpersonationSessionDO::getTargetTenantId, targetTenantId)
            .eqAlways(SysImpersonationSessionDO::getStatus, ImpersonationStatus.ACTIVE.getCode())
            .build();
        return sysImpersonationSessionMapper.selectList(wrapper).stream()
            .map(sysImpersonationSessionAssembler::toEntity).toList();
    }

    @Override
    public int terminateAllActiveByTargetTenantId(Long targetTenantId, ImpersonationStatus targetStatus, Instant endedAt) {
        if (targetTenantId == null || targetStatus == null || endedAt == null) {
            return 0;
        }

        // 只更新仍处于 ACTIVE 的会话，保留已结束会话的结束原因和时间
        LambdaUpdateWrapper<SysImpersonationSessionDO> wrapper = UpdateConditions.lambda(SysImpersonationSessionDO.class)
            .eq(SysImpersonationSessionDO::getTargetTenantId, targetTenantId)
            .eq(SysImpersonationSessionDO::getStatus, ImpersonationStatus.ACTIVE.getCode())
            .set(SysImpersonationSessionDO::getStatus, targetStatus.getCode())
            .set(SysImpersonationSessionDO::getEndedAt, endedAt)
            .set(SysImpersonationSessionDO::getEndReason, targetStatus.getEndReason())
            .set(SysImpersonationSessionDO::getUpdatedAt, endedAt)
            .setSql("version = version + 1")
            .build();
        return sysImpersonationSessionMapper.update(null, wrapper);
    }

    @Override
    public int touchLastAudited(Long sessionId, Instant lastAuditedAt) {
        if (sessionId == null || lastAuditedAt == null) {
            return 0;
        }
        // 保持不变 version，避免每请求审计带来的乐观锁版本号自增，UPDATE 仅写 last_audited_at + updated_at
        LambdaUpdateWrapper<SysImpersonationSessionDO> wrapper = UpdateConditions.lambda(SysImpersonationSessionDO.class)
            .eq(SysImpersonationSessionDO::getId, sessionId)
            .eq(SysImpersonationSessionDO::getStatus, ImpersonationStatus.ACTIVE.getCode())
            .set(SysImpersonationSessionDO::getLastAuditedAt, lastAuditedAt)
            .set(SysImpersonationSessionDO::getUpdatedAt, lastAuditedAt)
            .build();
        return sysImpersonationSessionMapper.update(null, wrapper);
    }

    @Override
    public RPage<SysImpersonationSessionVO> findPage(SysImpersonationQueryDTO queryDTO) {
        LambdaQueryWrapper<SysImpersonationSessionDO> wrapper = QueryConditions.lambda(SysImpersonationSessionDO.class)
            .eq(SysImpersonationSessionDO::getActorUserId, queryDTO.getActorUserId())
            .eq(SysImpersonationSessionDO::getTargetUserId, queryDTO.getTargetUserId())
            .eq(SysImpersonationSessionDO::getTargetTenantId, queryDTO.getTargetTenantId())
            .eq(SysImpersonationSessionDO::getStatus, queryDTO.getStatus())
            .orderByDesc(SysImpersonationSessionDO::getStartedAt).build();
        return findPage(queryDTO, wrapper);
    }
}
