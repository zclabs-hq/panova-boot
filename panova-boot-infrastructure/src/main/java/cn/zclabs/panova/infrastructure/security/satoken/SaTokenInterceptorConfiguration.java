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

package cn.zclabs.panova.infrastructure.security.satoken;

import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.context.*;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.log.capture.ApiLogDraft;
import cn.zclabs.panova.infrastructure.security.WorkspaceIpAllowHook;
import cn.zclabs.panova.infrastructure.security.impersonation.ImpersonationAuditHook;
import cn.zclabs.panova.infrastructure.security.session.RequestPermissionCache;
import cn.zclabs.panova.infrastructure.security.session.SessionContextCache;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.infrastructure.security.session.UserContextProvider;
import cn.zclabs.panova.infrastructure.web.IpUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Set;

/**
 * Sa-Token 拦截器配置，提供 {@link SaInterceptor} Bean 定义
 * 路径注册与公开访问规则由 {@link cn.zclabs.panova.infrastructure.web.mvc.WebMvcInterceptorConfiguration} 管理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
@Slf4j
@Configuration
@RequiredArgsConstructor
public class SaTokenInterceptorConfiguration {

    /**
     * 退出登录与退出平台代入接口不受全请求 IP 白名单拦截，网络变化后仍能结束当前会话
     */
    private static final Set<String> IP_ALLOW_EXEMPT_PATHS = Set.of(
        "/sys/auth/logout",
        "/platform/impersonate/end");

    /**
     * 必须修改密码的用户可通过登录拦截器访问的路径，包括读取用户上下文、自助修改密码和退出登录
     * 刷新令牌接口按公开路径规则处理
     */
    private static final Set<String> PASSWORD_CHANGE_ALLOWED_PATHS = Set.of(
        "/sys/user/me/context",
        "/sys/user/me/password",
        "/sys/auth/logout");

    private final SessionContextCache sessionContextCache;
    private final UserContextCache userContextCache;
    private final UserContextProvider userContextProvider;

    private final ObjectProvider<ImpersonationAuditHook> impersonationAuditHookProvider;
    private final ObjectProvider<WorkspaceIpAllowHook> workspaceIpAllowHookProvider;

    /**
     * 校验登录并恢复会话和用户上下文，合并后写入 {@link UserContextHolder}
     * 通过强制修改密码的检查后，记录代入审计并更新接口日志中的身份
     * 登录请求优先读取缓存，缓存缺少会话或用户信息时，由此处读取原始记录并补写缓存
     * 注解鉴权交给后续 {@link #saAnnotationInterceptor()}，确保权限校验使用已恢复的租户
     *
     * @return {@link SaInterceptor} 恢复会话并检查强制修改密码的登录拦截器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @Bean
    public SaInterceptor saInterceptor() {
        return new SaInterceptor(_ -> {
            String requestPath = SaHolder.getRequest().getRequestPath();
            Long userId = StpUtil.getLoginIdAsLong();
            String tokenValue = StpUtil.getTokenValue();
            String deviceType = StpUtil.getLoginDeviceType();

            // 1. 恢复当前令牌绑定的会话，缓存缺失时从登录或代入记录恢复并写回；旧缓存没有设备类型时按令牌补上
            UserContext.Session session = sessionContextCache.get(tokenValue)
                .orElseGet(() -> loadAndCacheSession(userId, tokenValue));
            if (session.deviceType() == null) {
                session = session.withDeviceType(deviceType);
            }

            // 2. 恢复用户在当前租户下的信息，绑定上下文并先写入接口日志身份，避免后续拦截丢掉操作人
            Long tenantId = session.tenantId();
            UserContext cachedUser = userContextCache.get(userId, tenantId)
                .orElseGet(() -> userContextCache.loadAndSave(tenantId,
                    () -> userContextProvider.loadUserContext(userId, tenantId)));
            UserContext userContext = cachedUser.withSession(session);
            UserContextHolder.set(userContext);
            RequestPermissionCache.bind(tokenValue, userId, tenantId);
            captureApiLogHeader();

            // 3. 若开启全请求 IP 白名单，在业务与权限校验前校验客户端来源 IP；平台代入按平台后台白名单校验
            boolean impersonation = ImpersonationAuditHook.DEVICE_TYPE_IMPERSONATION.equals(deviceType)
                || ImpersonationAuditHook.DEVICE_TYPE_IMPERSONATION.equals(session.deviceType());
            WorkspaceIpAllowHook ipAllowHook = workspaceIpAllowHookProvider.getIfAvailable();
            if (ipAllowHook != null && !IP_ALLOW_EXEMPT_PATHS.contains(requestPath)) {
                Long allowTenantId = impersonation ? null : tenantId;
                ipAllowHook.assertRequestAllowed(allowTenantId, IpUtils.getClientIp());
            }

            // 4. 在代入审计和注解鉴权前，检查必须修改密码的用户是否访问允许的接口
            if (userContext.mustChangePassword() && !PASSWORD_CHANGE_ALLOWED_PATHS.contains(requestPath)) {
                log.info("账号被标记必须改密，拒绝访问: path={}, userId={}", requestPath, userId);
                throw BizException.i18n(ResultCode.FORBIDDEN, "auth.password.change-required");
            }

            // 5. 记录本次代入审计，并把真实操作人补入现有执行来源后刷新接口日志身份
            // 请求没有执行来源时只记录审计，避免在请求结束后留下线程值
            ImpersonationAuditHook auditHook = impersonationAuditHookProvider.getIfAvailable();
            if (auditHook != null && impersonation) {
                OriginContext origin = OriginContextHolder.get();
                auditHook.audit(tokenValue, requestPath)
                    .filter(_ -> origin != null)
                    .ifPresent(impersonator -> {
                        OriginContextHolder.set(origin.withImpersonator(impersonator));
                        captureApiLogHeader();
                    });
            }

            log.debug("令牌鉴权通过, path={}, userId={}, account={}, contextType={}",
                requestPath, userId, userContext.account(), session.contextType());
        }).isAnnotation(false);
    }

    /**
     * 将当前线程的用户与执行来源写入本次请求的接口日志草稿，保证鉴权或白名单拦截仍可定位操作人
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static void captureApiLogHeader() {
        ApiLogDraft draft = ApiLogDraft.current();
        if (draft != null) {
            draft.captureHeader(ThreadContext.capture());
        }
    }

    /**
     * 令牌没有缓存会话时，从对应的登录或代入记录恢复会话并写入缓存
     *
     * @param userId     当前登录用户 ID
     * @param tokenValue 当前访问令牌
     * @return {@link UserContext.Session} 恢复后的会话
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private UserContext.Session loadAndCacheSession(Long userId, String tokenValue) {
        UserContext.Session session = userContextProvider.loadSession(userId, tokenValue);
        sessionContextCache.save(tokenValue, session);
        log.debug("会话缓存穿透重建, userId={}, contextType={}", userId, session.contextType());
        return session;
    }

    /**
     * 处理 Sa-Token 登录、权限和角色注解，必须排在 {@link #saInterceptor()} 之后
     *
     * @return {@link SaInterceptor} 只做注解鉴权的拦截器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @Bean
    public SaInterceptor saAnnotationInterceptor() {
        return new SaInterceptor();
    }
}
