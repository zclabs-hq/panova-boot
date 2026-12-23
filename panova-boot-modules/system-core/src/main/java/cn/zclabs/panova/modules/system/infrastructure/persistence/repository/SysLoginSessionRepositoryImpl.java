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
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.infrastructure.persistence.mybatis.UpdateConditions;
import cn.zclabs.panova.infrastructure.persistence.repository.AbstractRepositoryImpl;
import cn.zclabs.panova.modules.system.api.enums.LoginSessionRevokeReason;
import cn.zclabs.panova.modules.system.api.enums.LoginSessionStatus;
import cn.zclabs.panova.modules.system.application.assembler.SysLoginSessionAssembler;
import cn.zclabs.panova.modules.system.application.dto.auth.SysLoginSessionQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysLoginSessionVO;
import cn.zclabs.panova.modules.system.domain.entity.SysLoginSession;
import cn.zclabs.panova.modules.system.domain.model.RefreshTokenRotation;
import cn.zclabs.panova.modules.system.domain.repository.SysLoginSessionRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysLoginSessionDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysLoginSessionMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * 登录会话仓储，忽略统一租户条件，按会话归属显式限定范围
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-22
 */
@Repository
@RequiredArgsConstructor
public class SysLoginSessionRepositoryImpl extends
    AbstractRepositoryImpl<SysLoginSession, SysLoginSessionVO, SysLoginSessionQueryDTO, SysLoginSessionDO, SysLoginSessionMapper>
    implements SysLoginSessionRepository {

    private final SysLoginSessionMapper sysLoginSessionMapper;

    private final SysLoginSessionAssembler sysLoginSessionAssembler;

    @Override
    protected SysLoginSessionMapper mapper() {
        return sysLoginSessionMapper;
    }

    @Override
    protected SysLoginSessionAssembler assembler() {
        return sysLoginSessionAssembler;
    }

    @Override
    public SysLoginSession findByAccessTokenHash(String accessTokenHash) {
        if (StringUtils.isBlank(accessTokenHash)) {
            return null;
        }
        LambdaQueryWrapper<SysLoginSessionDO> wrapper = QueryConditions.lambda(SysLoginSessionDO.class)
            .eqAlways(SysLoginSessionDO::getAccessTokenHash, accessTokenHash)
            .build();
        return sysLoginSessionAssembler.toEntity(sysLoginSessionMapper.selectOne(wrapper));
    }

    @Override
    public SysLoginSession findActiveByRefreshTokenHash(String refreshTokenHash) {
        if (StringUtils.isBlank(refreshTokenHash)) {
            return null;
        }
        LambdaQueryWrapper<SysLoginSessionDO> wrapper = QueryConditions.lambda(SysLoginSessionDO.class)
            .eqAlways(SysLoginSessionDO::getRefreshTokenHash, refreshTokenHash)
            .eqAlways(SysLoginSessionDO::getStatus, LoginSessionStatus.ACTIVE.getCode())
            .build();
        return sysLoginSessionAssembler.toEntity(sysLoginSessionMapper.selectOne(wrapper));
    }

    @Override
    public SysLoginSession findByPreviousRefreshHash(String previousRefreshHash) {
        if (StringUtils.isBlank(previousRefreshHash)) {
            return null;
        }
        LambdaQueryWrapper<SysLoginSessionDO> wrapper = QueryConditions.lambda(SysLoginSessionDO.class)
            .eqAlways(SysLoginSessionDO::getPreviousRefreshHash, previousRefreshHash)
            .orderByDesc(SysLoginSessionDO::getId)
            .build()
            .last("LIMIT 1");
        // previous_refresh_hash 只保存最近一次被替换的刷新令牌，并发更新时取最新记录
        return sysLoginSessionAssembler.toEntity(sysLoginSessionMapper.selectOne(wrapper));
    }

    @Override
    public List<SysLoginSession> findActiveByUserId(Long userId) {
        return findEntityList(activeByUserIdWrapper(userId));
    }

    @Override
    public List<SysLoginSession> findActiveByUserIdExcluding(Long userId, Long excludeSessionId) {
        if (userId == null || excludeSessionId == null) {
            return List.of();
        }
        LambdaQueryWrapper<SysLoginSessionDO> wrapper = QueryConditions.lambda(SysLoginSessionDO.class)
            .eqAlways(SysLoginSessionDO::getUserId, userId)
            .eqAlways(SysLoginSessionDO::getStatus, LoginSessionStatus.ACTIVE.getCode())
            .ne(SysLoginSessionDO::getId, excludeSessionId)
            .orderByDesc(SysLoginSessionDO::getCreatedAt)
            .build();
        return findEntityList(wrapper);
    }

    @Override
    public List<SysLoginSessionVO> findActiveVOByUserId(Long userId) {
        return userId == null ? List.of() : findVOList(activeByUserIdWrapper(userId));
    }

    /**
     * 拼装"指定用户的全部 ACTIVE 会话"查询条件，按创建时间倒序
     *
     * @param userId 用户ID
     * @return {@link LambdaQueryWrapper} 查询包装；userId 为空时返回不可能命中的恒假条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private LambdaQueryWrapper<SysLoginSessionDO> activeByUserIdWrapper(Long userId) {
        if (userId == null) {
            // userId 缺失视为查询范围异常，构造恒假条件按空结果处理，避免误返回全表
            return QueryConditions.lambda(SysLoginSessionDO.class).build().apply("1 = 0");
        }
        return QueryConditions.lambda(SysLoginSessionDO.class)
            .eqAlways(SysLoginSessionDO::getUserId, userId)
            .eqAlways(SysLoginSessionDO::getStatus, LoginSessionStatus.ACTIVE.getCode())
            .orderByDesc(SysLoginSessionDO::getCreatedAt)
            .build();
    }

    @Override
    public RPage<SysLoginSessionVO> findPlatformPage(SysLoginSessionQueryDTO queryDTO) {
        LambdaQueryWrapper<SysLoginSessionDO> wrapper = baseQueryWrapper(queryDTO)
            .isNull(SysLoginSessionDO::getTenantId)
            .build();
        return findPage(queryDTO, wrapper);
    }

    @Override
    public RPage<SysLoginSessionVO> findTenantPage(SysLoginSessionQueryDTO queryDTO, Long tenantId) {
        if (tenantId == null) {
            // 未提供租户 ID 时返回空结果，避免查询其他租户的数据
            return RPage.of(queryDTO.normalizedPageNo(), queryDTO.normalizedPageSize(), 0L, List.of());
        }
        LambdaQueryWrapper<SysLoginSessionDO> wrapper = baseQueryWrapper(queryDTO)
            .eq(SysLoginSessionDO::getTenantId, tenantId)
            .build();
        return findPage(queryDTO, wrapper);
    }

    @Override
    public int revokeAllActiveByUserId(Long userId, LoginSessionRevokeReason revokeReason) {
        if (userId == null) {
            return 0;
        }
        LambdaUpdateWrapper<SysLoginSessionDO> wrapper = baseRevokeWrapper(revokeReason)
            .eq(SysLoginSessionDO::getUserId, userId)
            .eq(SysLoginSessionDO::getStatus, LoginSessionStatus.ACTIVE.getCode())
            .build();
        return sysLoginSessionMapper.update(null, wrapper);
    }

    @Override
    public List<SysLoginSession> findActiveByUserIdAndDevice(Long userId, String loginDevice) {
        if (userId == null || StringUtils.isBlank(loginDevice)) {
            return List.of();
        }
        LambdaQueryWrapper<SysLoginSessionDO> wrapper = QueryConditions.lambda(SysLoginSessionDO.class)
            .eqAlways(SysLoginSessionDO::getUserId, userId)
            .eqAlways(SysLoginSessionDO::getLoginDevice, loginDevice)
            .eqAlways(SysLoginSessionDO::getStatus, LoginSessionStatus.ACTIVE.getCode())
            .orderByAsc(SysLoginSessionDO::getCreatedAt, SysLoginSessionDO::getId)
            .build();
        return findEntityList(wrapper);
    }

    @Override
    public int revokeActiveByIds(Collection<Long> sessionIds, LoginSessionRevokeReason revokeReason) {
        if (ObjectUtils.isEmpty(sessionIds)) {
            return 0;
        }
        LambdaUpdateWrapper<SysLoginSessionDO> wrapper = baseRevokeWrapper(revokeReason)
            .in(SysLoginSessionDO::getId, sessionIds)
            .eq(SysLoginSessionDO::getStatus, LoginSessionStatus.ACTIVE.getCode())
            .build();
        return sysLoginSessionMapper.update(null, wrapper);
    }

    @Override
    public List<SysLoginSession> findActiveByTenantId(Long tenantId) {
        if (tenantId == null) {
            return List.of();
        }
        LambdaQueryWrapper<SysLoginSessionDO> wrapper = QueryConditions.lambda(SysLoginSessionDO.class)
            .eqAlways(SysLoginSessionDO::getTenantId, tenantId)
            .eqAlways(SysLoginSessionDO::getStatus, LoginSessionStatus.ACTIVE.getCode())
            .build();
        return findEntityList(wrapper);
    }

    @Override
    public int revokeAllActiveByTenantId(Long tenantId, LoginSessionRevokeReason revokeReason) {
        if (tenantId == null) {
            return 0;
        }
        LambdaUpdateWrapper<SysLoginSessionDO> wrapper = baseRevokeWrapper(revokeReason)
            .eq(SysLoginSessionDO::getTenantId, tenantId)
            .eq(SysLoginSessionDO::getStatus, LoginSessionStatus.ACTIVE.getCode())
            .build();
        return sysLoginSessionMapper.update(null, wrapper);
    }

    @Override
    public List<SysLoginSession> findActiveByUserIdsAndTenantId(Collection<Long> userIds, Long tenantId) {
        if (ObjectUtils.isEmpty(userIds) || tenantId == null) {
            return List.of();
        }
        LambdaQueryWrapper<SysLoginSessionDO> wrapper = QueryConditions.lambda(SysLoginSessionDO.class)
            .inAlways(SysLoginSessionDO::getUserId, userIds)
            .eqAlways(SysLoginSessionDO::getTenantId, tenantId)
            .eqAlways(SysLoginSessionDO::getStatus, LoginSessionStatus.ACTIVE.getCode())
            .build();
        return findEntityList(wrapper);
    }

    @Override
    public int revokeAllActiveByUserIdsAndTenantId(Collection<Long> userIds, Long tenantId, LoginSessionRevokeReason revokeReason) {
        if (ObjectUtils.isEmpty(userIds) || tenantId == null) {
            return 0;
        }
        LambdaUpdateWrapper<SysLoginSessionDO> wrapper = baseRevokeWrapper(revokeReason)
            .in(SysLoginSessionDO::getUserId, userIds)
            .eq(SysLoginSessionDO::getTenantId, tenantId)
            .eq(SysLoginSessionDO::getStatus, LoginSessionStatus.ACTIVE.getCode())
            .build();
        return sysLoginSessionMapper.update(null, wrapper);
    }

    @Override
    public int revokeById(Long sessionId, LoginSessionRevokeReason revokeReason) {
        if (sessionId == null) {
            return 0;
        }
        LambdaUpdateWrapper<SysLoginSessionDO> wrapper = baseRevokeWrapper(revokeReason)
            .eq(SysLoginSessionDO::getId, sessionId)
            .eq(SysLoginSessionDO::getStatus, LoginSessionStatus.ACTIVE.getCode())
            .build();
        return sysLoginSessionMapper.update(null, wrapper);
    }

    @Override
    public int revokeByIdAndUserId(Long sessionId, Long userId, LoginSessionRevokeReason revokeReason) {
        if (sessionId == null || userId == null) {
            return 0;
        }
        LambdaUpdateWrapper<SysLoginSessionDO> wrapper = baseRevokeWrapper(revokeReason)
            .eq(SysLoginSessionDO::getId, sessionId)
            .eq(SysLoginSessionDO::getUserId, userId)
            .eq(SysLoginSessionDO::getStatus, LoginSessionStatus.ACTIVE.getCode())
            .build();
        return sysLoginSessionMapper.update(null, wrapper);
    }

    @Override
    public int rotateOnRefresh(RefreshTokenRotation rotation, String newAccessTokenHash) {
        if (rotation.sessionId() == null
            || StringUtils.isAnyBlank(rotation.oldRefreshHash(), newAccessTokenHash, rotation.newRefreshTokenHash())) {
            return 0;
        }
        // 只有旧刷新令牌仍匹配时才更新，匹配失败说明其他请求已经修改了会话
        LambdaUpdateWrapper<SysLoginSessionDO> wrapper = buildRefreshRotation(rotation)
            .set(SysLoginSessionDO::getAccessTokenHash, newAccessTokenHash)
            .build();
        return sysLoginSessionMapper.update(null, wrapper);
    }

    @Override
    public int rotateOnSwitchTenant(RefreshTokenRotation rotation, Long newTenantId, Long newTenantUserId) {
        if (rotation.sessionId() == null || newTenantId == null
            || StringUtils.isAnyBlank(rotation.newRefreshTokenHash(), rotation.oldRefreshHash())) {
            return 0;
        }
        // 切换租户只更新归属、刷新令牌哈希和时间戳；复用访问令牌，无需更新 access_token_hash
        LambdaUpdateWrapper<SysLoginSessionDO> wrapper = buildRefreshRotation(rotation)
            .set(SysLoginSessionDO::getTenantId, newTenantId)
            .set(SysLoginSessionDO::getTenantUserId, newTenantUserId)
            .set(SysLoginSessionDO::getContextType, WorkspaceType.TENANT.getCode())
            .build();
        return sysLoginSessionMapper.update(null, wrapper);
    }

    /**
     * 刷新令牌与切换租户共用的条件更新，仅当会话仍有效且旧令牌哈希匹配时推进版本
     *
     * <p>调用方追加本次流程专属字段，避免切换租户时误改访问令牌</p>
     *
     * @param rotation 更换刷新令牌的条件和新值
     * @return {@link UpdateConditions} 尚未执行的更新条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private UpdateConditions<SysLoginSessionDO> buildRefreshRotation(RefreshTokenRotation rotation) {
        return UpdateConditions.lambda(SysLoginSessionDO.class)
            .eq(SysLoginSessionDO::getId, rotation.sessionId())
            .eq(SysLoginSessionDO::getStatus, LoginSessionStatus.ACTIVE.getCode())
            .eq(SysLoginSessionDO::getRefreshTokenHash, rotation.oldRefreshHash())
            .set(SysLoginSessionDO::getRefreshTokenHash, rotation.newRefreshTokenHash())
            .set(SysLoginSessionDO::getPreviousRefreshHash, rotation.oldRefreshHash())
            .set(SysLoginSessionDO::getLastActiveAt, rotation.lastActiveAt())
            .set(SysLoginSessionDO::getExpiredAt, rotation.expiredAt())
            .set(SysLoginSessionDO::getUpdatedAt, rotation.lastActiveAt())
            .setSql("version = version + 1");
    }

    @Override
    public List<SysLoginSession> findActiveExpiredBefore(Instant now, int limit) {
        if (now == null || limit <= 0) {
            return List.of();
        }
        LambdaQueryWrapper<SysLoginSessionDO> wrapper = QueryConditions.lambda(SysLoginSessionDO.class)
            .eqAlways(SysLoginSessionDO::getStatus, LoginSessionStatus.ACTIVE.getCode())
            .lt(SysLoginSessionDO::getExpiredAt, now)
            .orderByAsc(SysLoginSessionDO::getExpiredAt, SysLoginSessionDO::getId)
            .build()
            .last("LIMIT %d".formatted(limit));
        return findEntityList(wrapper);
    }

    @Override
    public List<SysLoginSession> markExpired(Collection<Long> ids, Instant now) {
        if (ObjectUtils.isEmpty(ids) || now == null) {
            return List.of();
        }
        List<SysLoginSessionDO> updated = sysLoginSessionMapper.updateMarkExpiredReturning(
            ids, now, LoginSessionStatus.ACTIVE.getCode(), LoginSessionStatus.EXPIRED.getCode());
        return assembler().toEntityList(updated);
    }

    @Override
    public long countActiveSessions(Instant now) {
        Instant checkTime = Objects.requireNonNullElseGet(now, Instant::now);
        LambdaQueryWrapper<SysLoginSessionDO> wrapper = QueryConditions.lambda(SysLoginSessionDO.class)
            .eqAlways(SysLoginSessionDO::getStatus, LoginSessionStatus.ACTIVE.getCode())
            .gt(SysLoginSessionDO::getExpiredAt, checkTime)
            .build();
        return sysLoginSessionMapper.selectCount(wrapper);
    }

    /**
     * 构造吊销 SET 语句，更新状态、时间、原因并递增版本，调用方追加范围和 ACTIVE 条件
     *
     * @param revokeReason 吊销原因
     * @return {@link UpdateConditions} 已带通用 SET 子句的更新构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private UpdateConditions<SysLoginSessionDO> baseRevokeWrapper(LoginSessionRevokeReason revokeReason) {
        Instant now = Instant.now();
        return UpdateConditions.lambda(SysLoginSessionDO.class)
            .set(SysLoginSessionDO::getStatus, LoginSessionStatus.REVOKED.getCode())
            .set(SysLoginSessionDO::getRevokedAt, now)
            .set(SysLoginSessionDO::getRevokeReason, revokeReason.getCode())
            .set(SysLoginSessionDO::getUpdatedAt, now)
            .setSql("version = version + 1");
    }

    /**
     * 登录会话表忽略租户拦截，本方法不附加平台或租户范围
     *
     * @param queryDTO 分页查询条件
     * @return {@link RPage} 不返回分页结果
     * @throws UnsupportedOperationException 调用方应使用 {@code findPlatformPage} 或 {@code findTenantPage}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @Override
    public RPage<SysLoginSessionVO> findPage(SysLoginSessionQueryDTO queryDTO) {
        throw new UnsupportedOperationException(
            "登录会话表忽略租户拦截，findPage 不附加平台或租户范围，请使用 findPlatformPage 或 findTenantPage");
    }

    /**
     * 拼装会话查询的公共过滤条件：用户 / 端 / 状态 + 创建时间倒序
     *
     * @param queryDTO 查询条件
     * @return {@link QueryConditions} 已带通用过滤的链式构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private QueryConditions<SysLoginSessionDO> baseQueryWrapper(SysLoginSessionQueryDTO queryDTO) {
        return QueryConditions.lambda(SysLoginSessionDO.class)
            .eq(SysLoginSessionDO::getUserId, queryDTO.getUserId())
            .in(SysLoginSessionDO::getUserId, queryDTO.getUserIdIn())
            .eq(SysLoginSessionDO::getLoginDevice, queryDTO.getLoginDevice())
            .eq(SysLoginSessionDO::getStatus, queryDTO.getStatus())
            .orderByDesc(SysLoginSessionDO::getCreatedAt);
    }

    @Override
    public List<SysLoginSession> findRecentByUserId(Long userId, Instant since, Long excludeSessionId, int limit) {
        if (userId == null || limit <= 0) {
            return List.of();
        }
        LambdaQueryWrapper<SysLoginSessionDO> wrapper = QueryConditions.lambda(SysLoginSessionDO.class)
            .eqAlways(SysLoginSessionDO::getUserId, userId)
            .ge(SysLoginSessionDO::getCreatedAt, since)
            .ne(SysLoginSessionDO::getId, excludeSessionId)
            .orderByDesc(SysLoginSessionDO::getCreatedAt)
            .orderByDesc(SysLoginSessionDO::getId)
            .build()
            .last("LIMIT " + limit);
        return findEntityList(wrapper);
    }
}
