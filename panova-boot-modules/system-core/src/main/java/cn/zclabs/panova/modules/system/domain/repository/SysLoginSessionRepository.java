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

import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.infrastructure.persistence.repository.Repository;
import cn.zclabs.panova.modules.system.api.enums.LoginSessionRevokeReason;
import cn.zclabs.panova.modules.system.application.dto.auth.SysLoginSessionQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysLoginSessionVO;
import cn.zclabs.panova.modules.system.domain.entity.SysLoginSession;
import cn.zclabs.panova.modules.system.domain.model.RefreshTokenRotation;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

/**
 * 登录会话仓储接口
 * <p>
 * 查询范围（平台 / 租户）由应用服务显式传入，本接口不读取 {@code UserContextHolder} 中的工作区
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-21
 */
public interface SysLoginSessionRepository
    extends Repository<SysLoginSession, SysLoginSessionVO, SysLoginSessionQueryDTO, Long> {

    /**
     * 按访问令牌哈希值查找未删除的会话
     *
     * @param accessTokenHash 访问令牌的 SHA-256 十六进制哈希值
     * @return {@link SysLoginSession} 命中会话；未命中返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    SysLoginSession findByAccessTokenHash(String accessTokenHash);

    /**
     * 按当前刷新令牌哈希值查找活跃会话
     *
     * @param refreshTokenHash 刷新令牌的 SHA-256 十六进制哈希值
     * @return {@link SysLoginSession} 命中的活跃会话；未命中返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    SysLoginSession findActiveByRefreshTokenHash(String refreshTokenHash);

    /**
     * 按上一个刷新令牌哈希值查找未删除的会话，用于识别旧令牌是否被再次使用
     * <p>
     * 如果旧哈希值能查到仍活跃的会话，说明这个令牌已经被替换过，本次使用应按重复使用处理
     *
     * @param previousRefreshHash 上一个刷新令牌的 SHA-256 十六进制哈希值
     * @return {@link SysLoginSession} 命中会话；未命中返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    SysLoginSession findByPreviousRefreshHash(String previousRefreshHash);

    /**
     * 列出指定用户的全部 ACTIVE 会话（跨租户）
     *
     * @param userId 用户ID
     * @return {@link List} 活跃会话列表，按创建时间倒序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    List<SysLoginSession> findActiveByUserId(Long userId);

    /**
     * 列出指定用户除指定会话外的全部 ACTIVE 会话（跨租户）
     *
     * @param userId           用户 ID
     * @param excludeSessionId 需要排除的当前会话 ID
     * @return {@link List} 其他活跃会话列表，按创建时间倒序；参数缺失时返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-12
     */
    List<SysLoginSession> findActiveByUserIdExcluding(Long userId, Long excludeSessionId);

    /**
     * 列出指定用户的全部 ACTIVE 会话（VO 版本），供"我的设备"页直接返回
     *
     * @param userId 用户ID
     * @return {@link List} 活跃会话 VO 列表，按创建时间倒序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    List<SysLoginSessionVO> findActiveVOByUserId(Long userId);

    /**
     * 列出指定用户在指定登录端的全部 ACTIVE 会话（跨租户），供新登录顶号前定位需要吊销并踢线的旧会话
     *
     * @param userId      用户ID
     * @param loginDevice 登录端标识，取值同 {@code LoginDevice} 枚举名
     * @return {@link List} 该用户在该端的活跃会话列表；参数缺失时返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    List<SysLoginSession> findActiveByUserIdAndDevice(Long userId, String loginDevice);

    /**
     * 按会话主键批量吊销 ACTIVE 会话，供登录数量策略只淘汰超出上限的最早记录
     *
     * @param sessionIds   待吊销会话 ID
     * @param revokeReason 吊销原因
     * @return {@code int} 受影响行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    int revokeActiveByIds(Collection<Long> sessionIds, LoginSessionRevokeReason revokeReason);

    /**
     * 平台范围分页：只返回平台会话
     *
     * @param queryDTO 查询条件
     * @return {@link RPage} 分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    RPage<SysLoginSessionVO> findPlatformPage(SysLoginSessionQueryDTO queryDTO);

    /**
     * 租户范围分页：只返回指定租户的会话
     *
     * @param queryDTO 查询条件
     * @param tenantId 租户ID
     * @return {@link RPage} 分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    RPage<SysLoginSessionVO> findTenantPage(SysLoginSessionQueryDTO queryDTO, Long tenantId);

    /**
     * 按用户批量吊销其全部 ACTIVE 会话
     *
     * @param userId       用户ID
     * @param revokeReason 吊销原因
     * @return {@code int} 受影响行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    int revokeAllActiveByUserId(Long userId, LoginSessionRevokeReason revokeReason);

    /**
     * 列出指定租户的全部 ACTIVE 会话
     *
     * @param tenantId 租户ID
     * @return {@link List} 活跃会话列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    List<SysLoginSession> findActiveByTenantId(Long tenantId);

    /**
     * 批量吊销租户全部 ACTIVE 会话，实际登录态由服务层逐个撤销
     *
     * @param tenantId     租户ID
     * @param revokeReason 吊销原因
     * @return {@code int} 受影响行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    int revokeAllActiveByTenantId(Long tenantId, LoginSessionRevokeReason revokeReason);

    /**
     * 列出指定用户集合在指定租户内的全部 ACTIVE 会话
     * <p>
     * 成员被移除或禁用时，查出其在指定租户中的活跃会话，供后续逐个撤销登录态；其他租户和平台会话不受影响
     *
     * @param userIds  用户ID集合
     * @param tenantId 租户ID
     * @return {@link List} 活跃会话列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    List<SysLoginSession> findActiveByUserIdsAndTenantId(Collection<Long> userIds, Long tenantId);

    /**
     * 批量吊销指定租户和用户的 ACTIVE 会话，不影响其他租户
     * 实际登录态由服务层逐个撤销
     *
     * @param userIds      用户ID集合
     * @param tenantId     租户ID
     * @param revokeReason 吊销原因
     * @return {@code int} 受影响行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    int revokeAllActiveByUserIdsAndTenantId(Collection<Long> userIds, Long tenantId, LoginSessionRevokeReason revokeReason);

    /**
     * 仅将 ACTIVE 会话标记为吊销，避免重复覆盖吊销时间和原因
     *
     * @param sessionId    会话主键
     * @param revokeReason 吊销原因
     * @return {@code int} 受影响行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    int revokeById(Long sessionId, LoginSessionRevokeReason revokeReason);

    /**
     * 单条会话吊销并校验归属：按 主键 + 用户ID + 当前 ACTIVE 改写状态
     * <p>
     * 用于"我的设备"自助下线场景，避免越权吊销其他用户会话
     *
     * @param sessionId    会话主键
     * @param userId       期望的归属用户ID
     * @param revokeReason 吊销原因
     * @return {@code int} 受影响行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    int revokeByIdAndUserId(Long sessionId, Long userId, LoginSessionRevokeReason revokeReason);

    /**
     * 仅当会话为 ACTIVE 且旧刷新令牌哈希匹配时轮换令牌，并保留上一刷新令牌哈希
     *
     * @param rotation           更换刷新令牌的条件和新值
     * @param newAccessTokenHash 新访问令牌哈希值
     * @return {@code int} 受影响行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    int rotateOnRefresh(RefreshTokenRotation rotation, String newAccessTokenHash);

    /**
     * 切换会话的租户和成员归属，保留访问令牌并替换刷新令牌哈希
     *
     * @param rotation        更换刷新令牌的条件和新值
     * @param newTenantId     新租户ID
     * @param newTenantUserId 新租户成员关系ID
     * @return {@code int} 受影响行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    int rotateOnSwitchTenant(RefreshTokenRotation rotation, Long newTenantId, Long newTenantUserId);

    /**
     * 取出到期仍为 ACTIVE 的会话
     *
     * @param now   判定时刻
     * @param limit 本批上限
     * @return {@link List} 会话列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    List<SysLoginSession> findActiveExpiredBefore(Instant now, int limit);

    /**
     * 把判定时刻仍到期且为 ACTIVE 的会话标成 EXPIRED，返回实际更新的记录
     *
     * @param ids 扫描出的会话主键
     * @param now 判定时刻，必须再次核对 {@code expired_at < now}
     * @return {@link List} 本次真正过期的会话；并发续期、撤销或已被过期时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    List<SysLoginSession> markExpired(Collection<Long> ids, Instant now);

    /**
     * 统计当前未过期的在线活跃会话总数（跨平台与租户）
     *
     * @param now 当前判定时刻
     * @return {@code long} 活跃会话数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    long countActiveSessions(Instant now);

    /**
     * 查询指定用户自某时刻以来的近期登录会话，用于异地与新设备登录基线比对
     *
     * @param userId           用户 ID
     * @param since            起始时刻（包含）
     * @param excludeSessionId 需要排除的当前会话 ID，可为空
     * @param limit            最大返回条数
     * @return {@link List} 近期历史会话列表，按创建时间倒序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    List<SysLoginSession> findRecentByUserId(Long userId, Instant since, Long excludeSessionId, int limit);
}
