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

package cn.zclabs.panova.modules.system.application.service;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import cn.zclabs.panova.common.context.OriginContext;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.ipregion.IpRegionLookup;
import cn.zclabs.panova.infrastructure.log.login.LoginLogRecorder;
import cn.zclabs.panova.infrastructure.security.WorkspaceContextGuard;
import cn.zclabs.panova.infrastructure.security.impersonation.ImpersonationAuditHook;
import cn.zclabs.panova.infrastructure.security.session.SessionContextCache;
import cn.zclabs.panova.infrastructure.security.session.SessionRevocationManager;
import cn.zclabs.panova.infrastructure.security.token.TokenHasher;
import cn.zclabs.panova.infrastructure.transaction.AfterCommitAction;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.infrastructure.web.IpUtils;
import cn.zclabs.panova.modules.system.api.enums.ImpersonationStatus;
import cn.zclabs.panova.modules.system.application.assembler.SysImpersonationSessionAssembler;
import cn.zclabs.panova.modules.system.application.dto.auth.SysImpersonationQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.auth.SysImpersonationStartDTO;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysImpersonationCurrentVO;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysImpersonationSessionVO;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysImpersonationTokenVO;
import cn.zclabs.panova.modules.system.domain.entity.SysImpersonationSession;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.domain.entity.SysTenantUser;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.repository.SysImpersonationSessionRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantUserRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import cn.zclabs.panova.modules.system.domain.setting.LoginSessionSetting;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 管理平台代入会话及请求审计，同一发起人仅允许一个 ACTIVE 会话
 * 代入令牌使用 IMPERSONATION 设备类型，不进入在线设备列表
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-22
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysImpersonationSessionService implements ImpersonationAuditHook {

    private final SysImpersonationSessionRepository sysImpersonationSessionRepository;
    private final SysTenantRepository sysTenantRepository;
    private final SysTenantUserRepository sysTenantUserRepository;
    private final SysUserRepository sysUserRepository;

    private final SysImpersonationSessionAssembler sysImpersonationSessionAssembler;

    private final SysSettingValueService sysSettingValueService;

    private final LoginLogRecorder loginLogRecorder;

    private final IpRegionLookup ipRegionLookup;
    private final SessionContextCache sessionContextCache;
    private final SessionRevocationManager sessionRevocationManager;

    /**
     * 以目标租户成员身份开启代入会话，代入权限由接口校验
     * 确认当前会话在平台后台且目标账号、租户和成员关系可用后，签发专用令牌并保存代入记录
     *
     * @param startDTO 发起请求
     * @return {@link SysImpersonationTokenVO} 专用代入令牌和顶部提示条所需信息
     * @throws BizException 工作区、理由或目标不符合要求，当前请求正在代入，或并发发起被拒绝时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @BizTransactional
    public SysImpersonationTokenVO start(SysImpersonationStartDTO startDTO) {
        // 1. 校验当前会话位于平台后台，提取发起人 ID 并确认已填写有效的代入理由
        WorkspaceContextGuard.assertPlatform();
        Long actorUserId = StpUtil.getLoginIdAsLong();
        String reason = StringUtils.trim(startDTO.getReason());
        if (StringUtils.isBlank(reason)) {
            throw BizException.i18n("system.impersonation.reason.required");
        }

        // 2. 禁止嵌套代入，并在当前请求已恢复平台身份时收尾发起人遗留的进行中记录
        //    先按会话设备类型快速拦截已在代入态的请求
        String actorToken = StpUtil.getTokenValue();
        String deviceType = Objects.requireNonNullElseGet(UserContextHolder.session().deviceType(),
            StpUtil::getLoginDeviceType);
        if (Objects.equals(ImpersonationAuditHook.DEVICE_TYPE_IMPERSONATION, deviceType)) {
            throw BizException.i18n("system.impersonation.already-active");
        }

        // 一次查询当前令牌哈希和发起人对应的活跃代入记录，按命中维度区分处理
        String actorTokenHash = StringUtils.isBlank(actorToken) ? null : TokenHasher.sha256Hex(actorToken);
        List<SysImpersonationSession> activeSessions =
            sysImpersonationSessionRepository.findActiveByTokenHashOrActorUserId(actorTokenHash, actorUserId);

        // 当前令牌本身命中活跃代入哈希时，说明仍处于代入会话中，直接拒绝嵌套代入
        if (actorTokenHash != null && activeSessions.stream()
            .anyMatch(active -> actorTokenHash.equals(active.getTokenValueHash()))) {
            throw BizException.i18n("system.impersonation.already-active");
        }

        // 当前为普通平台令牌但发起人仍有遗留活跃记录时，先结束旧记录以释放唯一索引约束
        activeSessions.stream()
            .filter(active -> actorUserId.equals(active.getActorUserId()))
            .findFirst()
            .ifPresent(leftover -> closeLeftoverImpersonation(actorUserId, leftover));

        // 3. 依次校验目标用户存在且启用、目标租户可进入，以及目标用户在该租户下有启用中的成员关系
        SysUser target = Optional.ofNullable(sysUserRepository.findById(startDTO.getTargetUserId()))
            .orElseThrow(() -> BizException.i18n(ResultCode.NOT_FOUND, "system.impersonation.target.not-found"));
        if (target.isDisabled()) {
            throw BizException.i18n("system.impersonation.target.disabled");
        }

        SysTenant tenant = Optional.ofNullable(sysTenantRepository.findById(startDTO.getTargetTenantId()))
            .orElseThrow(() -> BizException.i18n("system.tenant.not-found.select"));
        tenant.assertEnterable();

        SysTenantUser membership = Optional.ofNullable(
                sysTenantUserRepository.findByTenantIdAndUserId(tenant.getId(), target.getId()))
            .filter(SysTenantUser::isEnabled)
            .orElseThrow(() -> BizException.i18n("system.impersonation.target.invalid"));

        // 4. 签发专用代入令牌并登记事务回滚补偿
        //    并发且不共享原令牌以免影响目标用户原会话，createLoginSession 不改变当前请求身份
        long ttlSeconds = sysSettingValueService.getPlatformImpersonationSetting().tokenTtl().toSeconds();
        SaLoginParameter loginParam = new SaLoginParameter()
            .setDeviceType(ImpersonationAuditHook.DEVICE_TYPE_IMPERSONATION)
            .setTimeout(ttlSeconds).setIsConcurrent(Boolean.TRUE)
            .setIsShare(Boolean.FALSE)
            .setMaxLoginCount(LoginSessionSetting.UNLIMITED);
        String impersonationToken = StpUtil.createLoginSession(target.getId(), loginParam);
        String tokenValueHash = TokenHasher.sha256Hex(impersonationToken);
        Instant now = Instant.now();
        Instant expiredAt = now.plus(Duration.ofSeconds(ttlSeconds));

        // 令牌与会话缓存写在 Redis 中不受数据库事务管理，预先绑定幂等回滚清理逻辑
        Runnable rollbackCleanup = newSessionRollbackCleanup(
            impersonationToken, tokenValueHash, target.getId(), tenant.getId());
        AfterCommitAction.onRollback(rollbackCleanup);

        SysImpersonationSession session;
        try {
            // 5. 按代入令牌写入目标租户会话上下文，被代入用户的权限缓存由首个代入请求按需加载
            UserContext.Session targetSession = UserContext.Session.tenant(membership.getTenantId(), membership.getId(),
                    membership.getCurrentOrgId(), membership.getCurrentDeptId(), membership.getCurrentPositionId())
                .withDeviceType(ImpersonationAuditHook.DEVICE_TYPE_IMPERSONATION);
            sessionContextCache.save(impersonationToken, targetSession, Duration.ofSeconds(ttlSeconds));

            // 6. 持久化代入审计记录，依赖唯一索引防止令牌哈希冲突及同一发起人并发发起代入
            session = buildSession(actorUserId, target, tenant, membership, reason, impersonationToken, now);
            sysImpersonationSessionRepository.save(session);
        } catch (DuplicateKeyException ex) {
            // 并发冲突时立即清理 Redis 登录态与会话缓存，与 onRollback 共享幂等保护
            rollbackCleanup.run();
            throw BizException.i18n("system.impersonation.already-active");
        } catch (RuntimeException | Error ex) {
            // 其余异常同步执行清理，防止事务回滚前对外残留可用代入令牌
            rollbackCleanup.run();
            throw ex;
        }

        // 7. 事务提交后再输出审计日志并写入登录审计事件，避免事务回滚后留下虚假记录
        Long sessionId = session.getId();
        Long targetUserId = target.getId();
        Long targetTenantId = tenant.getId();
        String targetAccount = target.getAccount();
        AfterCommitAction.run(() -> {
            log.info(
                "平台代入发起成功, sessionId={}, actorUserId={}, targetUserId={}, targetTenantId={}, reason={}",
                sessionId, actorUserId, targetUserId, targetTenantId, reason);
            loginLogRecorder.impersonationStarted(sessionId, targetUserId, targetAccount, targetTenantId, expiredAt);
        });

        // 8. 返回专用代入令牌、请求头令牌名及过期时间，供前端切换代入态并展示顶部提示条
        return sysImpersonationSessionAssembler.toTokenVO(session, impersonationToken,
            SaManager.getConfig().getTokenName(), expiredAt);
    }

    /**
     * 退出当前代入（当前请求须携带仍有效的代入令牌）：标记记录为 {@code ENDED} 并清除 Sa-Token 登录状态与会话缓存
     *
     * @throws BizException 当前令牌不是代入令牌，或代入已经结束时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @BizTransactional
    public void end() {
        // 1. 当前令牌必须对应一条进行中的代入记录
        String currentToken = StpUtil.getTokenValue();
        SysImpersonationSession session = getActiveByAccessToken(currentToken)
            .orElseThrow(() -> BizException.of(ResultCode.IMPERSONATION_NOT_ACTIVE));

        // 2. 只更新仍在进行中的代入记录，其他请求已结束时拒绝重复处理
        Instant now = Instant.now();
        int updated = sysImpersonationSessionRepository.terminateById(session.getId(), ImpersonationStatus.ENDED, now);
        if (updated == 0) {
            throw BizException.of(ResultCode.IMPERSONATION_NOT_ACTIVE);
        }

        // 3. 提交后才清代入令牌与会话缓存；事务回滚时仍保留原登录状态
        AfterCommitAction.run(() -> {
            clearImpersonationAccessToken(currentToken);
            log.info("平台代入退出, sessionId={}, actorUserId={}, targetUserId={}, targetTenantId={}",
                session.getId(), session.getActorUserId(), session.getTargetUserId(), session.getTargetTenantId());
            loginLogRecorder.impersonationEnded(
                session.getId(), session.getTargetUserId(), session.getTargetAccount(), session.getTargetTenantId(),
                ImpersonationStatus.ENDED.getCode());
        });
    }

    /**
     * 由平台管理员强制结束代入会话，并撤销登录态和缓存
     *
     * @param sessionId 代入记录主键
     * @return {@code boolean} true 表示已强制结束；false 表示记录不存在或已经结束
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @BizTransactional
    public boolean forceRevoke(Long sessionId) {
        // 1. 查找进行中的代入记录，不存在或已经结束时返回 false
        SysImpersonationSession session = Optional.ofNullable(sysImpersonationSessionRepository.findById(sessionId))
            .filter(SysImpersonationSession::isActive)
            .orElse(null);
        if (session == null) {
            return false;
        }

        // 2. 标记为强制结束，其他请求已经先结束时返回 false
        int updated = sysImpersonationSessionRepository.terminateById(
            sessionId, ImpersonationStatus.FORCE_REVOKED, Instant.now());
        if (updated == 0) {
            return false;
        }

        // 3. 状态更新提交后再撤销代入登录态并清除会话缓存，避免回滚时误撤销令牌
        Long targetUserId = session.getTargetUserId();
        String tokenValueHash = session.getTokenValueHash();
        AfterCommitAction.run(() -> {
            sessionRevocationManager.revokeSessionByAccessTokenHash(targetUserId, tokenValueHash);
            log.info("平台代入强制结束, sessionId={}, actorUserId={}, targetUserId={}, targetTenantId={}",
                sessionId, session.getActorUserId(), session.getTargetUserId(), session.getTargetTenantId());
            loginLogRecorder.impersonationEnded(
                session.getId(), session.getTargetUserId(), session.getTargetAccount(), session.getTargetTenantId(),
                ImpersonationStatus.FORCE_REVOKED.getCode());
        });
        return true;
    }

    /**
     * 被代入用户密码变更时，将其进行中的代入记录标记为 {@code FORCE_REVOKED}
     * 提交后撤销本次结束的代入会话的登录态和会话缓存
     *
     * @param targetUserId 被代入用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @BizTransactional
    public void terminateAllByTargetUser(Long targetUserId) {
        if (targetUserId == null) {
            return;
        }

        // 1. 查询该用户进行中的代入会话，供条件更新和提交后清理使用
        List<SysImpersonationSession> sessions =
            sysImpersonationSessionRepository.findActiveByTargetUserId(targetUserId);
        if (sessions.isEmpty()) {
            return;
        }

        // 2. 只更新仍为 ACTIVE 的会话，跳过已经被其他请求结束的记录
        Instant now = Instant.now();
        List<SysImpersonationSession> ended = sessions.stream()
            .filter(session -> sysImpersonationSessionRepository.terminateById(
                session.getId(), ImpersonationStatus.FORCE_REVOKED, now) > 0)
            .toList();
        if (ended.isEmpty()) {
            return;
        }

        // 3. 提交后撤销本次实际结束的代入登录态，清理会话缓存并记录结束事件
        revokeTerminatedSessionsAfterCommit(ended, "被代入用户凭据变更，代入会话终止");
        log.info("被代入用户代入会话批量终止, targetUserId={}, 终止数={}", targetUserId, ended.size());
    }

    /**
     * 目标租户停用或归档后，将其进行中的代入记录批量标记为 {@code FORCE_REVOKED}
     * 提交后按更新前查到的会话逐个撤销登录态并清理会话缓存
     *
     * @param targetTenantId 目标租户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @BizTransactional
    public void terminateAllByTargetTenant(Long targetTenantId) {
        if (targetTenantId == null) {
            return;
        }

        // 1. 先读取会话的令牌哈希和审计信息，再按租户批量结束进行中的代入
        List<SysImpersonationSession> sessions =
            sysImpersonationSessionRepository.findActiveByTargetTenantId(targetTenantId);
        if (sessions.isEmpty()) {
            return;
        }
        Instant now = Instant.now();
        int terminated = sysImpersonationSessionRepository.terminateAllActiveByTargetTenantId(
            targetTenantId, ImpersonationStatus.FORCE_REVOKED, now);

        // 2. 提交后按之前查到的记录撤销代入登录态、清理会话缓存并记录结束事件
        revokeTerminatedSessionsAfterCommit(sessions, "目标租户代入会话随停用终止");
        log.info("目标租户代入会话批量终止, targetTenantId={}, 终止数={}", targetTenantId, terminated);
    }

    /**
     * 事务提交后逐个撤销已终止代入会话的登录态，并写入结束审计记录
     *
     * @param sessions 本次终止的代入会话列表
     * @param reason   日志中的终止原因前缀
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private void revokeTerminatedSessionsAfterCommit(List<SysImpersonationSession> sessions, String reason) {
        AfterCommitAction.run(() -> sessions.forEach(session -> {
            sessionRevocationManager.revokeSessionByAccessTokenHash(
                session.getTargetUserId(), session.getTokenValueHash());
            log.info("{}, sessionId={}, actorUserId={}, targetUserId={}, targetTenantId={}",
                reason, session.getId(), session.getActorUserId(),
                session.getTargetUserId(), session.getTargetTenantId());
            loginLogRecorder.impersonationEnded(
                session.getId(), session.getTargetUserId(), session.getTargetAccount(),
                session.getTargetTenantId(), ImpersonationStatus.FORCE_REVOKED.getCode());
        }));
    }

    /**
     * 普通退出登录时若当前令牌属于代入会话，同步把代入记录标记为 {@code ENDED} 并清除会话缓存；非代入令牌返回 false
     *
     * @param accessTokenValue 当前请求的访问令牌明文
     * @return {@code boolean} true 表示结束了一条代入记录；false 表示当前令牌不属于进行中的代入
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @BizTransactional
    public boolean endByAccessTokenIfImpersonation(String accessTokenValue) {
        // 1. 按令牌查找进行中的代入记录，非代入令牌直接返回
        Optional<SysImpersonationSession> active = getActiveByAccessToken(accessTokenValue);
        if (active.isEmpty()) {
            return false;
        }
        SysImpersonationSession session = active.get();

        // 2. 把代入记录标记为已结束，其他请求已经先处理时返回 false
        int updated = sysImpersonationSessionRepository.terminateById(
            session.getId(), ImpersonationStatus.ENDED, Instant.now());
        if (updated == 0) {
            return false;
        }

        // 3. 提交后清除会话缓存和登录态，回滚时保留原令牌
        AfterCommitAction.run(() -> {
            clearImpersonationAccessToken(accessTokenValue);
            log.info("退出登录时收尾进行中的代入会话, sessionId={}, actorUserId={}, targetUserId={}",
                session.getId(), session.getActorUserId(), session.getTargetUserId());
            loginLogRecorder.impersonationEnded(
                session.getId(), session.getTargetUserId(), session.getTargetAccount(), session.getTargetTenantId(),
                ImpersonationStatus.ENDED.getCode());
        });
        return true;
    }

    /**
     * 当前访问令牌属于进行中的代入时，从代入记录恢复目标租户信息
     * 缓存缺失时始终按记录中的目标租户查找成员关系
     *
     * @param accessTokenValue 当前请求的访问令牌明文
     * @return {@link UserContext.Session} 目标租户会话信息；当前令牌不属于进行中的代入时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    public UserContext.Session rebuildSessionIfImpersonation(String accessTokenValue) {
        // 1. 令牌为空或不是进行中的代入时返回 null，由调用方按普通登录记录恢复
        return getActiveByAccessToken(accessTokenValue)
            .map(session -> {
                // 2. 优先使用已启用的成员关系，找不到时按代入记录恢复目标租户，组织、部门和岗位留空
                return Optional.ofNullable(sysTenantUserRepository.findByTenantIdAndUserId(
                        session.getTargetTenantId(), session.getTargetUserId()))
                    .filter(SysTenantUser::isEnabled)
                    .map(membership -> UserContext.Session.tenant(
                        membership.getTenantId(), membership.getId(), membership.getCurrentOrgId(),
                        membership.getCurrentDeptId(), membership.getCurrentPositionId()))
                    .orElseGet(() -> UserContext.Session.tenant(
                        session.getTargetTenantId(), session.getTargetTenantUserId(), null, null, null));
            })
            .orElse(null);
    }

    /**
     * 批量将超时代入标记为 EXPIRED，以释放发起人的进行中会话限制
     * 批量更新不读取逐条记录，因此不写登录日志
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @BizTransactional
    public void expireTimedOutSessions() {
        Instant now = Instant.now();
        Instant startedBefore =
            now.minusSeconds(sysSettingValueService.getPlatformImpersonationSetting().tokenTtl().toSeconds());
        // 批量结束记录前先保存被代入用户信息，供提交后清理登录状态使用
        List<Long> targetUserIds = sysImpersonationSessionRepository.findTimedOutActiveTargetUserIds(startedBefore);
        int expired = sysImpersonationSessionRepository.expireTimedOutActive(startedBefore, now);
        if (expired > 0) {
            log.info("代入会话过期巡检收尾, 收尾数量={}, 开始时间早于={}", expired, startedBefore);
        }
        // 代入令牌过期后，终端记录还留在被代入用户的账号会话里，提交后顺带清理
        AfterCommitAction.run(() -> sessionRevocationManager.pruneExpiredTerminals(targetUserIds));
    }

    /**
     * 当前请求非代入令牌时，结束发起人遗留的 ACTIVE 代入并撤销登录态
     * 已超时记录记为过期，其余记为退出
     *
     * @param actorUserId 发起人用户 ID
     * @param active      该管理员之前发起、还没退出的代入记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private void closeLeftoverImpersonation(Long actorUserId, SysImpersonationSession active) {
        // 1. 根据开始时间和有效期确定结束状态，再执行条件更新
        long ttlSeconds = sysSettingValueService.getPlatformImpersonationSetting().tokenTtl().toSeconds();
        Instant now = Instant.now();
        ImpersonationStatus endStatus = Optional.ofNullable(active.getStartedAt())
            .filter(startedAt -> startedAt.plusSeconds(ttlSeconds).isAfter(now))
            .map(_ -> ImpersonationStatus.ENDED)
            .orElse(ImpersonationStatus.EXPIRED);
        int updated = sysImpersonationSessionRepository.terminateById(active.getId(), endStatus, now);
        if (updated == 0) {
            return;
        }
        Long targetUserId = active.getTargetUserId();
        String tokenValueHash = active.getTokenValueHash();

        // 2. 数据库更新提交后再撤销令牌并记录结束事件
        AfterCommitAction.run(() -> {
            sessionRevocationManager.revokeSessionByAccessTokenHash(targetUserId, tokenValueHash);
            log.info("发起代入前收尾发起人未退出的代入会话, actorUserId={}, staleSessionId={}, endStatus={}",
                actorUserId, active.getId(), endStatus);
            loginLogRecorder.impersonationEnded(
                active.getId(), active.getTargetUserId(), active.getTargetAccount(), active.getTargetTenantId(),
                endStatus.getCode());
        });
    }

    /**
     * 幂等清理新签发的代入令牌，异常和回滚回调共用一次补偿
     * 日志仅记录令牌哈希和业务主键
     *
     * @param accessTokenValue 代入令牌明文，仅用于清理
     * @param tokenValueHash   代入令牌哈希，仅用于日志
     * @param targetUserId     被代入用户 ID，仅用于日志
     * @param targetTenantId   目标租户 ID，仅用于日志
     * @return {@link Runnable} 可同时用于同步异常和事务回滚的幂等清理动作
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private Runnable newSessionRollbackCleanup(String accessTokenValue, String tokenValueHash,
                                               Long targetUserId, Long targetTenantId) {
        AtomicBoolean cleaned = new AtomicBoolean();
        return () -> {
            // 1. 多个失败分支共享一次补偿，避免重复撤销同一会话
            if (!cleaned.compareAndSet(false, true)) {
                return;
            }

            // 2. 分别清理会话缓存和登录态，一项失败不阻止另一项补偿；发起代入不写目标用户的权限缓存，这里无需清理
            try {
                sessionContextCache.evict(accessTokenValue);
            } catch (RuntimeException ex) {
                log.error("代入回滚补偿清除会话缓存失败, tokenValueHash={}, targetUserId={}, targetTenantId={}",
                    tokenValueHash, targetUserId, targetTenantId, ex);
            }
            try {
                StpUtil.logoutByTokenValue(accessTokenValue);
            } catch (RuntimeException ex) {
                log.error("代入回滚补偿撤销登录态失败, tokenValueHash={}, targetUserId={}, targetTenantId={}",
                    tokenValueHash, targetUserId, targetTenantId, ex);
            }
        };
    }

    /**
     * 清除代入令牌对应的会话缓存与 Sa-Token 登录态；即使缓存清理失败也继续撤销令牌
     *
     * @param accessTokenValue 代入令牌明文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private void clearImpersonationAccessToken(String accessTokenValue) {
        try {
            sessionContextCache.evict(accessTokenValue);
        } finally {
            StpUtil.logoutByTokenValue(accessTokenValue);
        }
    }

    /**
     * 分页查询代入记录；只有以平台身份登录并通过 Controller 权限检查后才能访问
     *
     * @param queryDTO 查询条件
     * @return {@link RPage} 审计分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    public RPage<SysImpersonationSessionVO> page(SysImpersonationQueryDTO queryDTO) {
        return sysImpersonationSessionRepository.findPage(queryDTO);
    }

    /**
     * 按当前令牌查询进行中的代入会话，供刷新后恢复提示条
     * 仅要求登录态，无进行中记录时返回 null
     *
     * @return {@link SysImpersonationCurrentVO} 当前进行中的代入会话；非代入或代入已结束时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    public SysImpersonationCurrentVO currentActiveSession() {
        // 1. 按当前请求令牌反查代入记录，非进行中一律按“无代入”返回
        return getActiveByAccessToken(StpUtil.getTokenValue())
            .map(session -> {
                // 2. 以开始时间和当前设置的代入令牌有效期计算提示条的过期时间
                long ttlSeconds = sysSettingValueService.getPlatformImpersonationSetting().tokenTtl().toSeconds();
                Instant expiredAt = Optional.ofNullable(session.getStartedAt())
                    .map(startedAt -> startedAt.plusSeconds(ttlSeconds))
                    .orElse(null);
                return sysImpersonationSessionAssembler.toCurrentVO(session, expiredAt);
            })
            .orElse(null);
    }

    /**
     * 身份建立后、接口鉴权前审计代入请求并返回真实操作人
     * 审计更新时间失败仍返回操作人；查询失败仅记录警告并返回空，不中断请求
     *
     * @param accessTokenValue 当前请求的访问令牌明文
     * @param requestPath      当前请求路径，用于审计日志
     * @return {@link Optional} 进行中代入的真实操作人；没有进行中的代入或查询失败时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @Override
    public Optional<OriginContext.Impersonator> audit(String accessTokenValue, String requestPath) {
        if (StringUtils.isBlank(accessTokenValue)) {
            return Optional.empty();
        }
        // 1. 按令牌查进行中的代入记录，查询失败时按未查到处理
        Optional<SysImpersonationSession> active;
        try {
            active = getActiveByAccessToken(accessTokenValue);
        } catch (RuntimeException ex) {
            log.warn("平台代入请求审计失败，日志将记在被代入用户名下: path={}", requestPath, ex);
            return Optional.empty();
        }
        Optional<OriginContext.Impersonator> impersonator = active.map(session ->
            new OriginContext.Impersonator(session.getId(), session.getActorUserId(), session.getActorRealName()));

        // 2. 更新最近审计时间，失败时仍返回已查到的真实操作人
        active.ifPresent(session -> {
            try {
                sysImpersonationSessionRepository.touchLastAudited(session.getId(), Instant.now());
                // 记录真实操作人、目标用户和请求路径，便于按代入记录追溯操作
                log.info("平台代入请求审计, sessionId={}, actorUserId={}, targetUserId={}, targetTenantId={}, path={}",
                    session.getId(), session.getActorUserId(),
                    session.getTargetUserId(), session.getTargetTenantId(), requestPath);
            } catch (RuntimeException ex) {
                log.warn("平台代入请求审计时间更新失败: sessionId={}, path={}", session.getId(), requestPath, ex);
            }
        });
        return impersonator;
    }

    /**
     * 按令牌哈希查找进行中的代入记录，结束代入时还须用条件更新确认记录仍在进行中
     *
     * @param accessTokenValue 访问令牌明文
     * @return {@link Optional} 进行中的代入记录，不存在时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private Optional<SysImpersonationSession> getActiveByAccessToken(String accessTokenValue) {
        if (StringUtils.isBlank(accessTokenValue)) {
            return Optional.empty();
        }
        String tokenValueHash = TokenHasher.sha256Hex(accessTokenValue);
        return Optional.ofNullable(sysImpersonationSessionRepository.findByTokenValueHash(tokenValueHash))
            .filter(SysImpersonationSession::isActive);
    }

    /**
     * 根据发起人、目标用户和目标租户构造代入记录，同时记录客户端 IP、所在地和浏览器信息
     *
     * @param actorUserId        发起人用户ID
     * @param target             目标用户
     * @param tenant             目标租户
     * @param membership         目标成员关系
     * @param reason             代入理由
     * @param impersonationToken 新签发的代入令牌
     * @param startedAt          开始时间
     * @return {@link SysImpersonationSession} 领域实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private SysImpersonationSession buildSession(Long actorUserId, SysUser target,
                                                 SysTenant tenant, SysTenantUser membership, String reason,
                                                 String impersonationToken, Instant startedAt) {
        SysUser actor = sysUserRepository.findById(actorUserId);
        String clientIp = IpUtils.getClientIp();
        // 代入记录用专用令牌的哈希值关联，避免将令牌明文写入数据库
        return SysImpersonationSession.builder()
            .tokenValueHash(TokenHasher.sha256Hex(impersonationToken))
            .actorUserId(actorUserId)
            .actorAccount(Optional.ofNullable(actor).map(SysUser::getAccount)
                .orElseGet(() -> UserContextHolder.get().account()))
            .actorRealName(Optional.ofNullable(actor).map(SysUser::getRealName).orElse(null))
            .targetUserId(target.getId())
            .targetAccount(target.getAccount())
            .targetRealName(target.getRealName())
            .targetTenantId(tenant.getId())
            .targetTenantName(tenant.getName())
            .targetTenantUserId(membership.getId())
            .reason(reason)
            .clientIp(clientIp)
            .clientRegion(ipRegionLookup.searchFormatted(clientIp))
            .userAgent(IpUtils.truncateUserAgent(IpUtils.getUserAgent()))
            .status(ImpersonationStatus.ACTIVE.getCode())
            .startedAt(startedAt)
            .build();
    }
}
