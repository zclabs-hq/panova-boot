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

import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.infrastructure.ipregion.IpRegionLookup;
import cn.zclabs.panova.infrastructure.lock.DistributedLock;
import cn.zclabs.panova.infrastructure.log.login.LoginLogRecorder;
import cn.zclabs.panova.infrastructure.security.session.SessionRevocationManager;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.infrastructure.security.token.RefreshTokenManager;
import cn.zclabs.panova.infrastructure.security.token.TokenHasher;
import cn.zclabs.panova.infrastructure.transaction.AfterCommitAction;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.infrastructure.web.IpUtils;
import cn.zclabs.panova.modules.system.api.enums.LoginDevice;
import cn.zclabs.panova.modules.system.api.enums.LoginSessionRevokeReason;
import cn.zclabs.panova.modules.system.api.enums.LoginSessionStatus;
import cn.zclabs.panova.modules.system.application.assembler.SysLoginSessionAssembler;
import cn.zclabs.panova.modules.system.application.dto.auth.SysLoginSessionQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.auth.SysLoginSessionRecordDTO;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysAuthTokenVO.PreviousLogin;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysLoginSessionVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserVO;
import cn.zclabs.panova.modules.system.domain.entity.SysLoginSession;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.event.LoginSucceededEvent;
import cn.zclabs.panova.modules.system.domain.model.LoginSessionRotationResult;
import cn.zclabs.panova.modules.system.domain.model.RefreshTokenRotation;
import cn.zclabs.panova.modules.system.domain.repository.SysLoginSessionRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import cn.zclabs.panova.modules.system.domain.setting.LoginSessionSetting;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 登录会话管理服务：登录时持久化令牌哈希、设备、IP 与状态
 * 刷新与切换租户时轮换令牌哈希，检测旧刷新令牌复用时吊销该用户全部活跃会话
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-22
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysLoginSessionService {

    /**
     * 过期清理每批最多读取的登录会话数
     */
    private static final int EXPIRE_BATCH_SIZE = 500;

    /**
     * 刷新令牌刚轮换后的宽限时间：同一会话的多个标签页可能同时提交同一个旧令牌，此时间内的重复提交只拒绝，不按盗用吊销
     */
    private static final Duration REPLAY_GRACE = Duration.ofSeconds(30);

    private final SysLoginSessionRepository sysLoginSessionRepository;
    private final SysUserRepository sysUserRepository;

    private final SysLoginSessionAssembler sysLoginSessionAssembler;

    private final RefreshTokenManager refreshTokenManager;

    private final SysSettingValueService sysSettingValueService;

    private final IpRegionLookup ipRegionLookup;

    private final SessionRevocationManager sessionRevocationManager;
    private final UserContextCache userContextCache;

    private final LoginLogRecorder loginLogRecorder;

    private final ApplicationEventPublisher eventPublisher;

    /**
     * 读取上次登录的时间、IP 和归属地，再保存本次会话并更新用户最近登录信息，事务提交后记录成功日志
     * 登录记录只保存访问令牌和刷新令牌的 SHA-256 摘要
     *
     * @param payload 登录数据
     * @return {@link PreviousLogin} 上次登录记录，首次登录时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @BizTransactional
    @DistributedLock(key = "'auth:login-session:' + #payload.userId()", waitTime = 5, leaseTime = 30, message = "auth.login.lock-busy")
    public PreviousLogin recordLogin(SysLoginSessionRecordDTO payload) {
        // 1. 在账号锁内读取上次登录记录，再准备本次会话的设备和网络信息
        Long userId = payload.userId();
        SysUser user = sysUserRepository.findById(userId);
        PreviousLogin previousLogin = null;
        if (user != null && user.getLastLoginTime() != null) {
            String lastLoginIp = user.getLastLoginIp();
            previousLogin = new PreviousLogin(
                user.getLastLoginTime(), lastLoginIp, ipRegionLookup.searchFormatted(lastLoginIp));
        }

        LoginDevice device = payload.device();
        LoginSessionSetting policy = sysSettingValueService.getPlatformLoginSessionSetting();
        String clientIp = IpUtils.getClientIp();
        String region = ipRegionLookup.searchFormatted(clientIp);
        String userAgent = IpUtils.truncateUserAgent(IpUtils.getUserAgent());

        // 2. 同一登录端达到平台设置的会话上限时，优先结束最早建立的会话，为本次登录留出名额
        List<SysLoginSession> replacedSessions = trimPreviousDeviceSessions(userId, device, policy);

        // 3. 会话与刷新令牌使用同一有效期规则，浏览器端按是否记住登录取值
        Instant now = Instant.now();
        Instant expiredAt = now.plus(policy.sessionTtl(device, payload.rememberMe()));

        // 4. 按本次登录的租户、成员关系和工作区类型保存会话，供后续请求恢复登录身份
        UserContext.Session sessionContext = payload.sessionContext();
        SysLoginSession session = SysLoginSession.builder()
            .userId(userId)
            .tenantId(sessionContext.tenantId())
            .tenantUserId(sessionContext.tenantUserId())
            .contextType(sessionContext.contextType().getCode())
            .loginDevice(device.name())
            .rememberMe(FlagUtils.toValue(payload.rememberMe()))
            .accessTokenHash(TokenHasher.sha256Hex(payload.accessTokenValue()))
            .refreshTokenHash(TokenHasher.sha256Hex(payload.refreshTokenValue()))
            .clientIp(clientIp)
            .clientRegion(region)
            .userAgent(userAgent)
            .status(LoginSessionStatus.ACTIVE.getCode())
            .lastActiveAt(now)
            .expiredAt(expiredAt)
            .build();
        sysLoginSessionRepository.save(session);

        // 5. 在同一事务中更新账号的最近登录 IP 和时间
        sysUserRepository.updateLoginInfo(userId, clientIp, now);

        // 6. 取得新会话 ID 后记录会话替换日志，登录成功日志等事务提交后再写
        recordReplacedSessionLogs(replacedSessions, session);
        LoginLogRecorder.Session logSession = LoginLogRecorder.Session.builder()
            .sessionId(session.getId())
            .userId(userId)
            .account(user == null ? null : user.getAccount())
            .tenantId(session.getTenantId())
            .loginDevice(device.name())
            .build();
        LoginSucceededEvent loginEvent = new LoginSucceededEvent(
            session.getId(), userId, session.getTenantId(), device, clientIp, region, userAgent, now);
        AfterCommitAction.run(() -> {
            loginLogRecorder.loginSucceeded(logSession, expiredAt);
            eventPublisher.publishEvent(loginEvent);
        });
        log.info("登录会话已持久化, userId={}, sessionId={}, contextType={}, tenantId={}, device={}",
            userId, session.getId(), sessionContext.contextType(), sessionContext.tenantId(), device);
        return previousLogin;
    }

    /**
     * 按用户和登录端统计活跃会话，超出上限时优先结束最早的会话，为本次登录预留名额
     * 各租户及平台会话共用同一登录端的上限，刷新令牌只更新原会话
     *
     * @param userId 本次登录的用户 ID
     * @param device 本次登录端
     * @param policy 调用方已读取的平台登录会话策略
     * @return {@link List} 被替换的旧会话，供新会话保存后记录撤销日志
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private List<SysLoginSession> trimPreviousDeviceSessions(Long userId, LoginDevice device, LoginSessionSetting policy) {
        if (policy.isUnlimitedFor(device)) {
            return List.of();
        }
        int maxSessions = policy.maxSessionsFor(device);

        // 1. 按创建时间从早到晚列出同端历史活跃会话，预留本次新登录名额
        List<SysLoginSession> previousSessions = sysLoginSessionRepository.findActiveByUserIdAndDevice(userId, device.name());
        int revokeCount = previousSessions.size() - maxSessions + 1;
        if (revokeCount <= 0) {
            return List.of();
        }

        List<SysLoginSession> sessionsToRevoke = List.copyOf(previousSessions.subList(0, revokeCount));
        List<Long> sessionIds = sessionsToRevoke.stream().map(SysLoginSession::getId).toList();

        // 2. 只在记录仍为 ACTIVE 时批量标记已替换，避免覆盖并发撤销的状态
        int revokedCount = sysLoginSessionRepository.revokeActiveByIds(sessionIds, LoginSessionRevokeReason.REPLACED);

        // 3. 按访问令牌哈希结束旧登录态，为旧设备保留会话被替换的原因
        sessionsToRevoke.forEach(session ->
            sessionRevocationManager.replaceSessionByAccessTokenHash(userId, session.getAccessTokenHash()));
        log.info("同端登录会话达到上限，已淘汰最早会话, userId={}, device={}, limit={}, replacedCount={}", userId, device, maxSessions, revokedCount);
        return sessionsToRevoke;
    }

    /**
     * 为被替换的会话登记撤销日志，使用 {@code replaced_by_session_id} 关联本次登录
     *
     * @param replacedSessions 被替换的旧会话
     * @param newSession       已保存的新会话
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private void recordReplacedSessionLogs(List<SysLoginSession> replacedSessions, SysLoginSession newSession) {
        if (replacedSessions.isEmpty()) {
            return;
        }
        String replacedBySessionId = Objects.toString(newSession.getId(), null);

        // 日志归属旧会话，新会话 ID、旧会话 IP 和创建时间有值时一并记录
        replacedSessions.forEach(session -> {
            Map<String, Object> extraContext = new LinkedHashMap<>();
            if (replacedBySessionId != null) {
                extraContext.put("replaced_by_session_id", replacedBySessionId);
            }
            if (session.getClientIp() != null) {
                extraContext.put("replaced_session_client_ip", session.getClientIp());
            }
            Instant createdAt = session.getCreatedAt();
            if (createdAt != null) {
                extraContext.put("replaced_session_created_at", createdAt.toString());
            }
            loginLogRecorder.replaced(sysLoginSessionAssembler.toLogSession(session),
                LoginSessionRevokeReason.REPLACED.name(), newSession.getUserId(), extraContext);
        });
    }

    /**
     * 确定新会话是否记住登录：只有浏览器端勾选、且平台允许“记住我”时才记住；代入不建登录会话，不经过这里
     *
     * @param device    登录端类型
     * @param requested 登录请求是否勾选“记住我”
     * @return {@code boolean} true 表示新会话记住登录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    public boolean shouldRememberLogin(LoginDevice device, boolean requested) {
        if (!requested || device != LoginDevice.WEB) {
            return false;
        }
        return sysSettingValueService.getPlatformLoginIdentitySetting().rememberMeEnabled();
    }

    /**
     * 会话的刷新令牌有效期，供认证流程签发刷新令牌时对齐会话过期时间；浏览器端按是否记住登录取值，其他端取该端免登录时长
     *
     * @param device     登录端类型
     * @param rememberMe 会话是否记住登录
     * @return {@link Duration} 刷新令牌有效期
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    public Duration refreshTtl(LoginDevice device, boolean rememberMe) {
        return sysSettingValueService.getPlatformLoginSessionSetting().sessionTtl(device, rememberMe);
    }

    /**
     * 提前读取旧刷新令牌对应的活跃会话，供身份、租户和设备校验及最终条件更新共用
     *
     * @param refreshTokenValue 旧刷新令牌明文，仅用于计算哈希
     * @return {@link SysLoginSession} 活跃会话；不存在时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    public SysLoginSession getActiveByRefreshToken(String refreshTokenValue) {
        return sysLoginSessionRepository.findActiveByRefreshTokenHash(TokenHasher.sha256Hex(refreshTokenValue));
    }

    /**
     * 更换刷新令牌：旧哈希移入 {@code previousRefreshHash}，保存新令牌哈希；仅当状态为 {@code ACTIVE} 且旧哈希匹配时更新，否则拒绝刷新
     *
     * @param session              入口已核对用户、租户和设备的活跃会话
     * @param oldRefreshTokenValue 旧刷新令牌明文，仅用于计算哈希值
     * @param newAccessTokenValue  新访问令牌明文，仅用于计算哈希值
     * @param newRefreshTokenValue 新刷新令牌明文，仅用于计算哈希值
     * @param refreshTtl           本条会话的刷新令牌有效期，按登录端和是否记住登录确定
     * @return {@link LoginSessionRotationResult} 会话主键与新过期时间
     * @throws BizException 旧刷新令牌已经作废或登录记录已被其他请求修改时抛出，业务码为刷新令牌失效，便于前端识别并发刷新
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @BizTransactional
    public LoginSessionRotationResult rotateOnRefresh(SysLoginSession session, String oldRefreshTokenValue,
                                                      String newAccessTokenValue, String newRefreshTokenValue, Duration refreshTtl) {
        String oldRefreshHash = TokenHasher.sha256Hex(oldRefreshTokenValue);
        // 1. 确认本次读取的会话仍为 ACTIVE，且对应提交的刷新令牌
        if (session == null || !session.isActive() || !oldRefreshHash.equals(session.getRefreshTokenHash())) {
            throw BizException.i18n(ResultCode.REFRESH_TOKEN_INVALID, "system.login-session.expired");
        }

        // 2. 按新刷新令牌有效期延长会话，更新时再次核对旧哈希和会话状态
        String oldAccessTokenHash = session.getAccessTokenHash();
        Instant now = Instant.now();
        Instant expiredAt = now.plus(refreshTtl);
        RefreshTokenRotation rotation = RefreshTokenRotation.builder()
            .sessionId(session.getId())
            .oldRefreshHash(oldRefreshHash)
            .newRefreshTokenHash(TokenHasher.sha256Hex(newRefreshTokenValue))
            .lastActiveAt(now)
            .expiredAt(expiredAt)
            .build();
        int updated = sysLoginSessionRepository.rotateOnRefresh(rotation, TokenHasher.sha256Hex(newAccessTokenValue));
        if (updated == 0) {
            log.warn("登录会话刷新失败，状态可能已被并发修改: sessionId={}, userId={}", session.getId(), session.getUserId());
            throw BizException.i18n(ResultCode.REFRESH_TOKEN_INVALID, "system.login-session.expired");
        }

        // 3. 会话轮换成功后撤销旧访问令牌的登录态
        sessionRevocationManager.logoutSessionByAccessTokenHash(session.getUserId(), oldAccessTokenHash);
        log.debug("登录会话刷新旋转成功, sessionId={}, userId={}", session.getId(), session.getUserId());
        return LoginSessionRotationResult.builder().sessionId(session.getId()).expiredAt(expiredAt).build();
    }

    /**
     * 切换租户时保留访问令牌不变，更新租户与刷新令牌哈希；更新须匹配当前 {@code refresh_token_hash}，防止切换与刷新并发互相覆盖
     *
     * @param currentAccessTokenValue 当前会话的访问令牌明文，切换后继续使用
     * @param newRefreshTokenValue    切换后新签发的刷新令牌明文
     * @param newTenantId             目标租户ID
     * @param newTenantUserId         目标租户成员关系ID
     * @throws BizException 会话已被并发改写或不存在时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @BizTransactional
    public void rotateOnSwitchTenant(String currentAccessTokenValue, String newRefreshTokenValue, Long newTenantId,
                                     Long newTenantUserId) {
        // 1. 定位当前登录会话并校验其处于活跃态，否则拒绝切换
        SysLoginSession session = Optional.ofNullable(getActiveByAccessToken(currentAccessTokenValue))
            .orElseThrow(() -> BizException.i18n("system.login-session.switch-tenant.relogin"));

        // 2. 只有当前刷新令牌哈希值仍匹配时才切换，其他请求已经先更新时直接拒绝
        Instant now = Instant.now();
        // 切换租户不改变登录端和是否记住登录，续期时长仍按本条登录记录取值
        Instant expiredAt = now.plus(refreshTtl(LoginDevice.ofOrDefault(session.getLoginDevice()), session.isRemembered()));
        RefreshTokenRotation rotation = RefreshTokenRotation.builder()
            .sessionId(session.getId())
            .oldRefreshHash(session.getRefreshTokenHash())
            .newRefreshTokenHash(TokenHasher.sha256Hex(newRefreshTokenValue))
            .lastActiveAt(now)
            .expiredAt(expiredAt)
            .build();
        int updated = sysLoginSessionRepository.rotateOnSwitchTenant(rotation, newTenantId, newTenantUserId);
        if (updated == 0) {
            log.warn("登录会话切换租户刷新失败: sessionId={}, userId={}, toTenantId={}", session.getId(), session.getUserId(),
                newTenantId);
            throw BizException.i18n("system.login-session.switch-tenant.relogin");
        }
        log.debug("登录会话切换租户旋转成功, sessionId={}, userId={}, toTenantId={}", session.getId(), session.getUserId(), newTenantId);
    }

    /**
     * 查到最近被替换的刷新令牌时按重复使用处理
     * 会话仍为 {@code ACTIVE} 且最近活动时间在 {@link #REPLAY_GRACE} 内时，仅拒绝本次刷新
     *
     * @param refreshTokenValue 客户端提交的刷新令牌明文
     * @return {@code boolean} true 表示按重复使用吊销会话；false 表示没有旧令牌记录或仍在宽限时间内
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @BizTransactional
    public boolean detectAndHandleReplay(String refreshTokenValue) {
        if (StringUtils.isBlank(refreshTokenValue)) {
            return false;
        }

        // 1. 只比较登录记录中上一次被替换的刷新令牌哈希
        String hash = TokenHasher.sha256Hex(refreshTokenValue);
        SysLoginSession candidate = sysLoginSessionRepository.findByPreviousRefreshHash(hash);
        if (candidate == null) {
            return false;
        }

        // 2. 会话仍为 ACTIVE 且最近活动时间在宽限内时，按并发刷新处理
        Instant rotatedAt = candidate.getLastActiveAt();
        if (candidate.isActive() && rotatedAt != null && rotatedAt.isAfter(Instant.now().minus(REPLAY_GRACE))) {
            log.info("旧刷新令牌在轮换宽限时间内再次提交，按并发刷新拒绝: sessionId={}, userId={}", candidate.getId(), candidate.getUserId());
            return false;
        }

        // 3. 其余记录按刷新令牌被重复使用处理，吊销该用户的活跃会话
        int revoked = sysLoginSessionRepository.revokeAllActiveByUserId(candidate.getUserId(), LoginSessionRevokeReason.REUSE_DETECTED);
        // 数据库状态更新后还要清除实际登录状态和会话缓存，防止旧访问令牌继续使用
        int revokedTokens = sessionRevocationManager.revokeUserSessions(candidate.getUserId());
        loginLogRecorder.tokenReuseDetected(candidate.getUserId(), null, revoked);
        log.warn("检测到刷新令牌重复使用，已撤销该用户的其他登录态: userId={}, sessionCount={}, tokenCount={}", candidate.getUserId(), revoked, revokedTokens);
        return true;
    }

    /**
     * 按访问令牌明文查找活跃登录会话，供会话缓存未命中时从持久化记录恢复
     * 仅返回 {@code ACTIVE} 记录，否则返回 null
     *
     * @param accessTokenValue 访问令牌明文
     * @return {@link SysLoginSession} 活跃会话；不存在或已吊销时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    public SysLoginSession getActiveByAccessToken(String accessTokenValue) {
        if (StringUtils.isBlank(accessTokenValue)) {
            return null;
        }
        return Optional.ofNullable(sysLoginSessionRepository.findByAccessTokenHash(TokenHasher.sha256Hex(accessTokenValue)))
            .filter(SysLoginSession::isActive)
            .orElse(null);
    }

    /**
     * 查找当前请求使用的活跃登录会话；代入令牌不登记登录会话，返回 null
     *
     * @return {@link SysLoginSession} 当前活跃会话；未登录、已吊销或代入请求时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    public SysLoginSession getCurrentActiveSession() {
        return getActiveByAccessToken(StpUtil.getTokenValue());
    }

    /**
     * 按访问令牌吊销当前会话，供退出登录或切换租户失败时调用
     *
     * @param accessTokenValue 访问令牌明文
     * @param revokeReason     吊销原因
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @BizTransactional
    public void revokeByAccessToken(String accessTokenValue, LoginSessionRevokeReason revokeReason) {
        Optional.ofNullable(getActiveByAccessToken(accessTokenValue)).ifPresent(session -> {
            sysLoginSessionRepository.revokeById(session.getId(), revokeReason);
            log.debug("登录会话已吊销, sessionId={}, userId={}, reason={}", session.getId(), session.getUserId(),
                revokeReason);
        });
    }

    /**
     * 改密或重置密码时，将指定用户所有 {@code ACTIVE} 登录记录批量标记为已吊销
     * 提交后清理登录态和会话缓存，并作废该用户在 Redis 中的刷新令牌
     *
     * @param userId       用户 ID
     * @param revokeReason 吊销原因
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @BizTransactional
    public void revokeAllByUser(Long userId, LoginSessionRevokeReason revokeReason) {
        if (userId == null) {
            return;
        }

        // 1. 读取活跃会话供审计使用，再按用户批量标记吊销
        List<SysLoginSession> sessions = sysLoginSessionRepository.findActiveByUserId(userId);
        int revoked = sysLoginSessionRepository.revokeAllActiveByUserId(userId, revokeReason);

        // 2. 登记提交后清理，依次撤销登录态、清理会话缓存和删除该用户的刷新令牌
        AfterCommitAction.run(() -> {
            sessionRevocationManager.revokeUserSessions(userId);
            refreshTokenManager.revokeAllByUserId(userId);
        });

        // 3. 逐条记录撤销日志，便于会话页追溯
        sessions.forEach(session -> loginLogRecorder.revoked(
            sysLoginSessionAssembler.toLogSession(session), revokeReason.name()));
        log.info("用户全部登录会话已吊销, userId={}, 吊销数={}, reason={}", userId, revoked, revokeReason);
    }

    /**
     * 管理员按主键吊销活跃会话；租户管理员仅能处理本租户会话，平台管理员可处理任意会话，避免通过猜测主键操作越权数据
     *
     * @param sessionId 会话主键
     * @return {@code boolean} true 表示已吊销；false 表示会话不存在或已非活跃
     * @throws BizException 当前登录身份无权操作目标会话时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @BizTransactional
    public boolean revokeByAdmin(Long sessionId) {
        // 1. 查找目标会话并确认当前登录身份有权操作
        SysLoginSession session = Optional.ofNullable(sysLoginSessionRepository.findById(sessionId))
            .filter(SysLoginSession::isActive)
            .orElse(null);
        if (session == null) {
            return false;
        }
        assertWithinRevokeScope(session);

        // 2. 标记会话已吊销，事务内固定令牌哈希，提交后再清除登录态与会话缓存
        int updated = sysLoginSessionRepository.revokeById(sessionId, LoginSessionRevokeReason.KICKED);
        if (updated == 0) {
            return false;
        }
        Long targetUserId = session.getUserId();
        String accessTokenHash = session.getAccessTokenHash();
        AfterCommitAction.run(() -> sessionRevocationManager.revokeSessionByAccessTokenHash(targetUserId, accessTokenHash));
        loginLogRecorder.revoked(sysLoginSessionAssembler.toLogSession(session), LoginSessionRevokeReason.KICKED.name());
        log.info("管理员撤销登录会话, sessionId={}, userId={}, tenantId={}", sessionId, session.getUserId(), session.getTenantId());
        return true;
    }

    /**
     * 确认当前登录身份可以撤销目标会话：平台管理员可处理任意会话，租户管理员仅限本租户
     *
     * @param session 目标会话
     * @throws BizException 租户管理员尝试处理其他租户的会话时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private static void assertWithinRevokeScope(SysLoginSession session) {
        if (!UserContextHolder.session().isTenant()) {
            return;
        }
        Long currentTenantId = UserContextHolder.tenantId();
        if (!Objects.equals(currentTenantId, session.getTenantId())) {
            log.warn("越权撤销登录会话，已拒绝: currentTenantId={}, sessionId={}, sessionTenantId={}",
                currentTenantId, session.getId(), session.getTenantId());
            throw BizException.i18n("system.login-session.kick.cross-tenant");
        }
    }

    /**
     * 当前用户自助吊销自己的会话（"我的设备"页下线其他端）
     *
     * @param sessionId 会话主键
     * @param userId    当前登录用户ID
     * @return {@code boolean} true 表示已吊销；false 表示会话不存在、不属于该用户或已非活跃
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @BizTransactional
    public boolean revokeBySelf(Long sessionId, Long userId) {
        // 1. 只查找属于当前用户且仍活跃的目标会话
        SysLoginSession session = Optional.ofNullable(sysLoginSessionRepository.findById(sessionId))
            .filter(item -> Objects.equals(userId, item.getUserId()))
            .filter(SysLoginSession::isActive)
            .orElse(null);
        if (session == null) {
            return false;
        }

        // 2. 标记会话已吊销，事务内固定令牌哈希，提交后再清除登录态与会话缓存
        int updated = sysLoginSessionRepository.revokeByIdAndUserId(sessionId, userId, LoginSessionRevokeReason.KICKED);
        if (updated == 0) {
            return false;
        }
        String accessTokenHash = session.getAccessTokenHash();
        AfterCommitAction.run(() -> sessionRevocationManager.revokeSessionByAccessTokenHash(userId, accessTokenHash));
        loginLogRecorder.revoked(sysLoginSessionAssembler.toLogSession(session), LoginSessionRevokeReason.KICKED.name());
        log.info("用户自助撤销登录会话, userId={}, sessionId={}", userId, sessionId);
        return true;
    }

    /**
     * 保留当前会话，撤销该用户的其他活跃会话
     *
     * @param userId                  当前登录用户 ID
     * @param currentAccessTokenValue 当前请求的访问令牌明文，用于定位并排除当前会话
     * @return {@code int} 实际吊销的其他会话数量
     * @throws BizException 未定位到当前活跃登录会话或归属不匹配时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-12
     */
    @BizTransactional
    public int revokeOthersBySelf(Long userId, String currentAccessTokenValue) {
        // 1. 用访问令牌定位当前会话并核对用户，代入登录等没有普通会话的请求不能执行此操作
        SysLoginSession currentSession = Optional.ofNullable(getActiveByAccessToken(currentAccessTokenValue))
            .filter(session -> Objects.equals(userId, session.getUserId()))
            .orElseThrow(() -> BizException.i18n("system.login-session.current-not-found"));

        // 2. 按会话 ID 排除当前会话，查询该用户在所有工作区的其他活跃会话
        List<SysLoginSession> otherSessions = sysLoginSessionRepository.findActiveByUserIdExcluding(
            userId, currentSession.getId());
        if (otherSessions.isEmpty()) {
            return 0;
        }

        // 3. 批量标记为强制下线，事务提交后再逐个注销对应令牌，保留当前会话及其缓存
        List<Long> targetIds = otherSessions.stream().map(SysLoginSession::getId).toList();
        int revoked = sysLoginSessionRepository.revokeActiveByIds(targetIds, LoginSessionRevokeReason.KICKED);
        List<LoginSessionRevokeTarget> targets = otherSessions.stream()
            .map(session -> new LoginSessionRevokeTarget(session.getUserId(), session.getAccessTokenHash()))
            .toList();
        AfterCommitAction.run(() -> targets.forEach(target -> sessionRevocationManager
            .revokeSessionByAccessTokenHash(target.userId(), target.accessTokenHash())));
        otherSessions.forEach(session -> loginLogRecorder.revoked(
            sysLoginSessionAssembler.toLogSession(session), LoginSessionRevokeReason.KICKED.name()));
        log.info("用户自助下线其他全部登录设备, userId={}, keepSessionId={}, 吊销数={}",
            userId, currentSession.getId(), revoked);
        return revoked;
    }

    /**
     * 在独立事务中批量吊销指定租户的活跃会话，提交后按已查到的令牌哈希清理登录态和会话缓存
     *
     * @param tenantId     租户ID
     * @param revokeReason 吊销原因
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void revokeActiveByTenantId(Long tenantId, LoginSessionRevokeReason revokeReason) {
        if (tenantId == null) {
            return;
        }

        // 1. 先查出会话记录，后面需要逐个清除实际登录状态
        List<SysLoginSession> sessions = sysLoginSessionRepository.findActiveByTenantId(tenantId);
        if (sessions.isEmpty()) {
            return;
        }

        // 2. 批量吊销后保留提交后清理所需的用户 ID 和访问令牌哈希
        int revoked = sysLoginSessionRepository.revokeAllActiveByTenantId(tenantId, revokeReason);
        List<LoginSessionRevokeTarget> targets = sessions.stream()
            .map(session -> new LoginSessionRevokeTarget(session.getUserId(), session.getAccessTokenHash()))
            .toList();
        AfterCommitAction.run(() -> targets.forEach(target -> sessionRevocationManager
            .revokeSessionByAccessTokenHash(target.userId(), target.accessTokenHash())));
        sessions.forEach(session -> loginLogRecorder.revoked(
            sysLoginSessionAssembler.toLogSession(session), revokeReason.name()));
        log.info("租户会话批量吊销, tenantId={}, 吊销会话数={}, reason={}", tenantId, revoked, revokeReason);
    }

    /**
     * 吊销指定用户集合在指定租户内的活跃会话（成员被移除或禁用时调用）；不影响其在其他租户或平台的会话
     *
     * @param userIds        用户ID集合
     * @param targetTenantId 租户ID
     * @param revokeReason   吊销原因
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @BizTransactional
    public void revokeActiveByUserIdsAndTenantId(Collection<Long> userIds, Long targetTenantId, LoginSessionRevokeReason revokeReason) {
        if (ObjectUtils.isEmpty(userIds) || targetTenantId == null) {
            return;
        }

        // 1. 记录待清除租户缓存的用户，再查需吊销的会话；没有活跃会话也要清缓存
        Set<Long> userIdsToEvict = Set.copyOf(userIds);
        List<SysLoginSession> sessions = sysLoginSessionRepository.findActiveByUserIdsAndTenantId(userIds, targetTenantId);
        List<LoginSessionRevokeTarget> targets = sessions.stream()
            .map(session -> new LoginSessionRevokeTarget(session.getUserId(), session.getAccessTokenHash()))
            .toList();

        // 2. 有活跃会话时先批量标记吊销，提交后再清缓存并清除登录态
        int revoked = 0;
        if (!sessions.isEmpty()) {
            revoked = sysLoginSessionRepository.revokeAllActiveByUserIdsAndTenantId(userIds, targetTenantId, revokeReason);
        }
        AfterCommitAction.run(() -> {
            userContextCache.evict(userIdsToEvict, targetTenantId);
            targets.forEach(target -> sessionRevocationManager
                .revokeSessionByAccessTokenHash(target.userId(), target.accessTokenHash()));
        });
        sessions.forEach(session -> loginLogRecorder.revoked(
            sysLoginSessionAssembler.toLogSession(session), revokeReason.name()));
        log.info("租户成员会话按范围吊销, tenantId={}, userCount={}, 吊销会话数={}, reason={}", targetTenantId, userIds.size(), revoked, revokeReason);
    }

    /**
     * 把到期仍为 ACTIVE 的会话标成 EXPIRED，并记登录日志
     *
     * @return {@code int} 本批处理条数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @BizTransactional
    public int expireStaleSessions() {
        Instant now = Instant.now();
        List<SysLoginSession> sessions = sysLoginSessionRepository.findActiveExpiredBefore(now, EXPIRE_BATCH_SIZE);
        if (sessions.isEmpty()) {
            return 0;
        }
        List<Long> ids = sessions.stream().map(SysLoginSession::getId).toList();
        List<SysLoginSession> expired = sysLoginSessionRepository.markExpired(ids, now);
        List<Long> userIds = expired.stream().map(SysLoginSession::getUserId).toList();
        AfterCommitAction.run(() -> {
            expired.forEach(session -> loginLogRecorder.expired(
                sysLoginSessionAssembler.toLogSession(session), session.getExpiredAt()));
            // 过期会话的令牌已从 Redis 消失，但终端记录还留在用户的账号会话里，顺带清理
            sessionRevocationManager.pruneExpiredTerminals(userIds);
        });
        return expired.size();
    }

    /**
     * 按当前登录身份分页查询会话：平台身份查看平台会话，租户身份只查看本租户会话
     *
     * @param queryDTO 查询条件
     * @return {@link RPage} 分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    public RPage<SysLoginSessionVO> page(SysLoginSessionQueryDTO queryDTO) {
        // 1. 归属人关键字先解析用户范围，无命中直接返回空页，避免空 in 条件被忽略而误查全部会话
        if (StringUtils.isNotBlank(queryDTO.getKeyword())) {
            List<Long> matchedUserIds = sysUserRepository.findIdsByKeyword(queryDTO.getKeyword());
            if (matchedUserIds.isEmpty()) {
                return RPage.of(queryDTO.normalizedPageNo(), queryDTO.normalizedPageSize(), 0L, List.of());
            }
            queryDTO.setUserIdIn(matchedUserIds);
        }

        // 2. 按当前登录身份分页，平台身份查看平台会话，租户身份仅查看本租户会话
        RPage<SysLoginSessionVO> page = UserContextHolder.session().isTenant()
            ? sysLoginSessionRepository.findTenantPage(queryDTO, UserContextHolder.tenantId())
            : sysLoginSessionRepository.findPlatformPage(queryDTO);

        // 3. 批量补充会话归属人的账号、姓名和昵称，供管理端显示
        fillSessionOwner(page.data());

        // 4. 标记管理员自身当前会话，供前端提示“当前设备”并禁用下线自身
        markCurrentSession(page.data());
        return page;
    }

    /**
     * 批量查询账号、真实姓名和昵称，为查到所属用户的会话补充展示信息
     *
     * @param sessions 待补充所属用户资料的会话列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private void fillSessionOwner(List<SysLoginSessionVO> sessions) {
        if (ObjectUtils.isEmpty(sessions)) {
            return;
        }
        Set<Long> userIds = sessions.stream()
            .map(SysLoginSessionVO::getUserId)
            .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, SysUserVO> userById = sysUserRepository.findVOMapByIds(userIds);
        sessions.forEach(session -> {
            SysUserVO owner = userById.get(session.getUserId());
            if (owner == null) {
                return;
            }

            sysLoginSessionAssembler.fillOwner(owner, session);
        });
    }

    /**
     * 标记当前请求所用会话：按当前访问令牌哈希定位当前登录会话主键，命中的视图对象置 {@code current=true}
     *
     * @param sessions 待标记的会话视图对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private void markCurrentSession(List<SysLoginSessionVO> sessions) {
        if (ObjectUtils.isEmpty(sessions)) {
            return;
        }
        String currentTokenValue = StpUtil.getTokenValue();
        if (StringUtils.isBlank(currentTokenValue)) {
            return;
        }
        Optional.ofNullable(sysLoginSessionRepository.findByAccessTokenHash(TokenHasher.sha256Hex(currentTokenValue)))
            .map(SysLoginSession::getId)
            .ifPresent(currentSessionId -> sessions.forEach(
                session -> session.setCurrent(Objects.equals(session.getId(), currentSessionId))));
    }

    /**
     * 列出指定用户在各租户中的全部活跃会话，供“我的设备”页面使用
     *
     * @param userId 用户ID
     * @return {@link List} 活跃会话列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    public List<SysLoginSessionVO> listMySessions(Long userId) {
        List<SysLoginSessionVO> sessions = sysLoginSessionRepository.findActiveVOByUserId(userId);
        markCurrentSession(sessions);
        return sessions;
    }

    /**
     * 提交后按访问令牌哈希吊销会话所需的不可变快照
     *
     * @param userId          用户 ID
     * @param accessTokenHash 访问令牌哈希
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private record LoginSessionRevokeTarget(Long userId, String accessTokenHash) {
    }
}
