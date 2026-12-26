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

package cn.zclabs.panova.infrastructure.log.login;

import cn.zclabs.panova.common.context.ThreadContext;
import cn.zclabs.panova.infrastructure.log.LogDispatcher;
import cn.zclabs.panova.infrastructure.log.LogInstance;
import cn.zclabs.panova.infrastructure.web.HttpRequestUtils;
import cn.zclabs.panova.infrastructure.web.IpUtils;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogHeaderDTO;
import cn.zclabs.panova.plugins.log.storage.api.dto.LoginLogEventDTO;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogLoginAction;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogResult;
import lombok.Builder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

/**
 * 根据认证身份和会话快照记录登录事件，采集失败不改变业务结果
 * 认证类事件使用本次认证用户作操作人，管理员操作、到期和代入事件保留上下文中的发起人
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LoginLogRecorder {

    /**
     * 不追加事件字段，只保留基础上下文
     */
    private static final Consumer<Map<String, Object>> NO_EXTRA_CONTEXT = context -> {
    };

    private final LogDispatcher logDispatcher;

    /**
     * 登录成功
     *
     * @param session          登录会话
     * @param sessionExpiredAt 会话过期时间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    public void loginSucceeded(Session session, Instant sessionExpiredAt) {
        write(LogLoginAction.LOGIN, LogResult.SUCCESS, session, null, null,
            info -> info.withActor(session.userId(), session.account()).withTenant(session.tenantId()),
            context -> putIfPresent(context, "session_expired_at", Objects.toString(sessionExpiredAt, null)));
    }

    /**
     * 登录被拒，userId 允许为空
     *
     * @param userId      用户 ID
     * @param account     账号
     * @param errorCode   业务错误码字符串
     * @param loginDevice 登录端
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    public void loginRejected(Long userId, String account, String errorCode, String loginDevice) {
        Session subject = Session.builder().userId(userId).account(account).loginDevice(loginDevice).build();
        write(LogLoginAction.LOGIN, LogResult.REJECTED, subject, errorCode, null,
            info -> info.withActor(userId, account), NO_EXTRA_CONTEXT);
    }

    /**
     * 刷新令牌成功
     *
     * @param session          刷新后的会话
     * @param sessionExpiredAt 会话过期时间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    public void refreshed(Session session, Instant sessionExpiredAt) {
        write(LogLoginAction.REFRESH, LogResult.SUCCESS, session, null, null,
            info -> info.withActor(session.userId(), session.account()).withTenant(session.tenantId()),
            context -> putIfPresent(context, "session_expired_at", Objects.toString(sessionExpiredAt, null)));
    }

    /**
     * 刷新令牌被拒，userId 允许为空
     *
     * @param userId    用户 ID
     * @param account   账号
     * @param errorCode 业务错误码字符串
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    public void refreshRejected(Long userId, String account, String errorCode) {
        Session subject = Session.builder().userId(userId).account(account).build();
        write(LogLoginAction.REFRESH, LogResult.REJECTED, subject, errorCode, null,
            info -> info.withActor(userId, account), NO_EXTRA_CONTEXT);
    }

    /**
     * 切换租户成功
     *
     * @param session      切换后的会话，租户为目标租户
     * @param fromTenantId 原租户
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    public void tenantSwitched(Session session, Long fromTenantId) {
        // 目标租户写入 tenant_id 列，context 只补原租户
        write(LogLoginAction.SWITCH_TENANT, LogResult.SUCCESS, session, null, null,
            info -> info.withActor(session.userId(), session.account()).withTenant(session.tenantId()),
            context -> putIfPresent(context, "from_tenant_id", fromTenantId));
    }

    /**
     * 退出登录，会话 ID 和租户允许为空
     *
     * @param session 退出的会话
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    public void loggedOut(Session session) {
        write(LogLoginAction.LOGOUT, LogResult.SUCCESS, session, null, null,
            info -> info.withActor(session.userId(), session.account()).withTenant(session.tenantId()),
            NO_EXTRA_CONTEXT);
    }

    /**
     * 记录会话吊销，被操作的用户写入事件主体，日志操作人保留当前线程上下文中的身份
     *
     * @param session 被吊销的会话
     * @param reason  吊销原因，取 {@code LoginSessionRevokeReason.name()}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    public void revoked(Session session, String reason) {
        write(LogLoginAction.REVOKE, LogResult.SUCCESS, session, null, null,
            info -> info.withTenant(session.tenantId()),
            context -> putIfPresent(context, "revoke_reason", reason));
    }

    /**
     * 记录会话被新登录顶替，新登录还没有建立用户上下文，日志操作人取新登录的用户
     *
     * @param session          被顶替的会话
     * @param reason           吊销原因，取 {@code LoginSessionRevokeReason.REPLACED.name()}
     * @param replacedByUserId 新登录的用户 ID
     * @param extraContext     追加到事件上下文的排查字段，例如 {@code replaced_by_session_id}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    public void replaced(Session session, String reason, Long replacedByUserId, Map<String, ?> extraContext) {
        write(LogLoginAction.REVOKE, LogResult.SUCCESS, session, null, null,
            info -> info.withActor(replacedByUserId, null).withTenant(session.tenantId()),
            context -> {
                extraContext.forEach((key, value) -> putIfPresent(context, key, value));
                putIfPresent(context, "revoke_reason", reason);
            });
    }

    /**
     * 记录会话到期，会话是事件主体，日志操作人保留当前线程上下文中的身份
     *
     * @param session   到期的会话
     * @param expiredAt 到期时间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    public void expired(Session session, Instant expiredAt) {
        // 会话 ID 和登录端已有对应列，context 只补到期时间
        write(LogLoginAction.EXPIRE, LogResult.SUCCESS, session, null, null,
            info -> info.withTenant(session.tenantId()),
            context -> putIfPresent(context, "expired_at", Objects.toString(expiredAt, null)));
    }

    /**
     * 记录刷新令牌重放，参数用户是凭证对应的事件主体，不用它覆盖日志操作人
     *
     * @param userId              事件主体用户 ID
     * @param account             事件主体账号
     * @param revokedSessionCount 被吊销的会话数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    public void tokenReuseDetected(Long userId, String account, int revokedSessionCount) {
        Session subject = Session.builder().userId(userId).account(account).build();
        write(LogLoginAction.TOKEN_REUSE, LogResult.REJECTED, subject, null, null,
            UnaryOperator.identity(), context -> context.put("revoked_session_count", revokedSessionCount));
    }

    /**
     * 记录代入开始，操作人沿用公共上下文中的发起人，目标用户保存在事件主体字段
     *
     * @param impersonationSessionId 代入会话 ID
     * @param targetUserId           被代入用户 ID
     * @param targetAccount          被代入账号
     * @param targetTenantId         目标租户
     * @param expiredAt              代入过期时间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    public void impersonationStarted(Long impersonationSessionId, Long targetUserId, String targetAccount,
                                     Long targetTenantId, Instant expiredAt) {
        Session subject = Session.builder().userId(targetUserId).account(targetAccount).build();
        write(LogLoginAction.IMPERSONATE_START, LogResult.SUCCESS, subject, null, impersonationSessionId,
            info -> info.withTenant(targetTenantId),
            context -> putIfPresent(context, "impersonation_expired_at", Objects.toString(expiredAt, null)));
    }

    /**
     * 记录代入结束，操作人沿用公共上下文中的发起人，目标用户保存在事件主体字段
     *
     * @param impersonationSessionId 代入会话 ID
     * @param targetUserId           被代入用户 ID
     * @param targetAccount          被代入账号
     * @param targetTenantId         目标租户
     * @param endStatus              结束状态编码，取 ImpersonationStatus 的 code
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    public void impersonationEnded(Long impersonationSessionId, Long targetUserId, String targetAccount,
                                   Long targetTenantId, Integer endStatus) {
        Session subject = Session.builder().userId(targetUserId).account(targetAccount).build();
        write(LogLoginAction.IMPERSONATE_END, LogResult.SUCCESS, subject, null, impersonationSessionId,
            info -> info.withTenant(targetTenantId),
            context -> putIfPresent(context, "end_status", endStatus));
    }

    /**
     * 各登录事件共用的组装和投递逻辑；记录失败只打告警，不影响认证流程
     *
     * @param action                 登录动作
     * @param result                 结果
     * @param subject                事件主体的会话、用户、账号和登录端，没有会话时会话 ID 为空
     * @param errorCode              业务错误码
     * @param impersonationSessionId 代入会话 ID
     * @param header                 调整日志操作人和租户
     * @param extraContext           向事件上下文追加字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private void write(LogLoginAction action, LogResult result, Session subject, String errorCode,
                       Long impersonationSessionId, UnaryOperator<LogHeaderDTO> header,
                       Consumer<Map<String, Object>> extraContext) {
        try {
            // 1. 一次读取线程上下文，生成日志头和公共 context 项后追加本事件的字段
            ThreadContext threadContext = ThreadContext.capture();
            LogHeaderDTO captured = LogHeaderDTO.capture(threadContext, Instant.now(), IpUtils.getClientIp());
            Map<String, Object> context = LogHeaderDTO.commonContext(threadContext, LogInstance.ID);
            extraContext.accept(context);

            // 2. 按事件调整操作人和租户后入队
            logDispatcher.dispatchLogin(LoginLogEventDTO.builder()
                .header(header.apply(captured))
                .sessionId(subject.sessionId())
                .userId(subject.userId())
                .account(subject.account())
                .action(action)
                .result(result)
                .errorCode(errorCode)
                .userAgent(currentUserAgent())
                .loginDevice(subject.loginDevice())
                .impersonationSessionId(impersonationSessionId)
                .context(context)
                .build());
        } catch (RuntimeException ex) {
            log.warn("登录日志记录失败, action={}, sessionId={}, userId={}, account={}",
                action, subject.sessionId(), subject.userId(), subject.account(), ex);
        }
    }

    /**
     * 值不为空时才写入上下文
     *
     * @param context 上下文
     * @param key     键
     * @param value   值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private static void putIfPresent(Map<String, Object> context, String key, Object value) {
        if (value == null) {
            return;
        }

        context.put(key, value);
    }

    /**
     * 读取当前请求的 User-Agent；没有请求上下文时返回空
     *
     * @return {@link String} User-Agent
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private static String currentUserAgent() {
        if (HttpRequestUtils.currentRequest() == null) {
            return null;
        }
        return IpUtils.truncateUserAgent(IpUtils.getUserAgent());
    }

    /**
     * 登录日志记录的会话，登录、刷新、切换租户、退出、吊销和到期都按同一组字段写入事件主体
     *
     * @param sessionId   会话 ID，退出时可能为空
     * @param userId      事件主体用户 ID
     * @param account     事件主体账号，调用方没有账号时为空
     * @param tenantId    事件主体租户，切换租户时为目标租户
     * @param loginDevice 会话登录端，缺少会话记录时可为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Builder
    public record Session(Long sessionId, Long userId, String account, Long tenantId, String loginDevice) {
    }
}
