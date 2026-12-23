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
import cn.zclabs.panova.modules.system.api.enums.ImpersonationStatus;
import cn.zclabs.panova.modules.system.application.dto.auth.SysImpersonationQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysImpersonationSessionVO;
import cn.zclabs.panova.modules.system.domain.entity.SysImpersonationSession;

import java.time.Instant;
import java.util.List;

/**
 * 平台代入审计仓储接口
 * <p>
 * 可见范围由应用服务明确限制，本接口不读取 {@code UserContextHolder} 中的工作区
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-21
 */
public interface SysImpersonationSessionRepository
    extends Repository<SysImpersonationSession, SysImpersonationSessionVO, SysImpersonationQueryDTO, Long> {

    /**
     * 按代入令牌哈希值查找未删除的记录
     *
     * @param tokenValueHash 令牌的 SHA-256 十六进制哈希值
     * @return {@link SysImpersonationSession} 命中会话；未命中返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    SysImpersonationSession findByTokenValueHash(String tokenValueHash);

    /**
     * 发起代入前，用一次查询同时查出两种进行中的代入记录：
     * <ul>
     *     <li>当前令牌本身就是代入令牌（按令牌哈希匹配），说明是在代入身份下又发起代入，应当拒绝</li>
     *     <li>该管理员之前发起、还没退出的代入（按发起人匹配），需要先结束掉再发起新的</li>
     * </ul>
     * 两个字段各有唯一索引，所以最多返回两条，调用方按字段判断是哪一种
     * 即使 Redis 缓存被清空，也能靠这次查询阻止同一管理员同时开着多个代入
     *
     * @param tokenValueHash 当前请求令牌的 SHA-256 十六进制哈希值
     * @param actorUserId    发起人用户 ID
     * @return {@link List} 命中的进行中会话；均未命中时为空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    List<SysImpersonationSession> findActiveByTokenHashOrActorUserId(String tokenValueHash, Long actorUserId);

    /**
     * 结束代入：只有记录仍为 {@code ACTIVE} 时，才写入结束状态、时间和原因；
     * 退出原因跟 {@code targetStatus} 走（见 {@code getEndReason()}），状态和原因一起写，避免不匹配
     *
     * @param sessionId    会话主键
     * @param targetStatus 结束状态（ENDED / EXPIRED / FORCE_REVOKED）
     * @param endedAt      退出时间
     * @return {@code int} 受影响行数；0 表示会话不存在或已非 ACTIVE
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    int terminateById(Long sessionId, ImpersonationStatus targetStatus, Instant endedAt);

    /**
     * 查出已超时但仍为 ACTIVE 的代入记录对应的被代入用户，用于收尾后清理这些用户账号会话里的失效终端
     *
     * @param startedBefore 最晚允许的开始时间，即当前时间减去代入令牌有效期
     * @return {@link List} 被代入用户 ID，已去重
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    List<Long> findTimedOutActiveTargetUserIds(Instant startedBefore);

    /**
     * 批量收尾超时未退出的代入会话：把 {@code started_at} 早于阈值且仍为 ACTIVE 的行改写为 EXPIRED
     * <p>
     * 令牌到期后 Sa-Token 登录态会自己过期，但代入记录可能仍为 {@code ACTIVE}
     * 不收尾会导致发起人被判定为有进行中的代入而无法再次发起
     * 退出原因固定取 {@link ImpersonationStatus#EXPIRED} 的终结原因
     *
     * @param startedBefore 最晚允许的开始时间，即当前时间减去代入令牌有效期
     * @param endedAt       收尾时间
     * @return {@code int} 收尾的会话行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    int expireTimedOutActive(Instant startedBefore, Instant endedAt);

    /**
     * 列出指定被代入用户的全部进行中代入会话
     *
     * @param targetUserId 被代入用户 ID
     * @return {@link List} 进行中的代入会话列表；参数为空时返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    List<SysImpersonationSession> findActiveByTargetUserId(Long targetUserId);

    /**
     * 列出目标租户的全部进行中代入会话
     *
     * @param targetTenantId 目标租户 ID
     * @return {@link List} 进行中的代入会话列表；参数为空时返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    List<SysImpersonationSession> findActiveByTargetTenantId(Long targetTenantId);

    /**
     * 将目标租户仍在进行中的代入会话设为指定结束状态，结束原因取自该状态
     *
     * @param targetTenantId 目标租户 ID
     * @param targetStatus   结束状态（ENDED / EXPIRED / FORCE_REVOKED）
     * @param endedAt        结束时间
     * @return {@code int} 受影响行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    int terminateAllActiveByTargetTenantId(Long targetTenantId, ImpersonationStatus targetStatus, Instant endedAt);

    /**
     * 刷新代入审计的最近活跃时间（每请求审计入口）
     * <p>
     * 仅在 ACTIVE 行上生效，避免误更新已退出 / 过期行；并发请求带来的 {@code last_audited_at} 短暂写争用可接受
     *
     * @param sessionId     会话主键
     * @param lastAuditedAt 最近活跃时间
     * @return {@code int} 受影响行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    int touchLastAudited(Long sessionId, Instant lastAuditedAt);
}
