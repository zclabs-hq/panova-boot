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

package cn.zclabs.panova.infrastructure.security.session;

import cn.dev33.satoken.dao.SaTokenDao;
import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.session.SaTerminalInfo;
import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.util.CollectionUtils;
import cn.zclabs.panova.infrastructure.security.token.TokenHasher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * 通过 Sa-Token 撤销账号、令牌的登录态，并删除对应的会话和用户缓存；只清缓存不撤销时直接调用 {@link UserContextCache#evict}
 * 业务登录记录和刷新令牌状态由业务层同步
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-22
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SessionRevocationManager {

    private final SessionContextCache sessionContextCache;
    private final UserContextCache userContextCache;

    /**
     * 逐个撤销用户的全部访问令牌并删除各令牌的会话缓存，最后清理用户上下文与权限缓存
     * 单个令牌撤销失败只记录日志，不影响其余令牌，用户缓存总会清理
     *
     * @param userId 用户 ID（即 Sa-Token 登录账号 ID）
     * @return {@code int} 撤销登录和删除会话缓存均未抛出异常的令牌数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    public int revokeUserSessions(Long userId) {
        if (ObjectUtils.isEmpty(userId)) {
            return 0;
        }

        // 1. 逐个撤销访问令牌和对应会话缓存，一个失败不影响其余令牌
        int revoked = 0;
        try {
            for (String tokenValue : StpUtil.getTokenValueListByLoginId(userId)) {
                try {
                    StpUtil.kickoutByTokenValue(tokenValue);
                    sessionContextCache.evict(tokenValue);
                    revoked++;
                } catch (RuntimeException ex) {
                    log.error("撤销单个会话失败，继续处理其余会话: userId={}", userId, ex);
                }
            }
        } catch (RuntimeException ex) {
            log.error("读取用户登录态失败，跳过撤销令牌: userId={}", userId, ex);
        }

        // 2. 即使未能撤销所有令牌，也清理用户及权限缓存
        userContextCache.evict(userId);
        if (revoked > 0) {
            log.debug("用户全部会话登录态已撤销, userId={}, 数量={}", userId, revoked);
        }
        return revoked;
    }

    /**
     * 批量撤销用户登录态并清理会话缓存与用户上下文缓存
     *
     * @param userIds 用户 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    public void revokeUserSessions(Collection<Long> userIds) {
        CollectionUtils.toUniqueSet(userIds).forEach(this::revokeUserSessions);
    }

    /**
     * 按访问令牌哈希强制撤销单个会话：匹配后强制下线，并删除该令牌的租户缓存
     *
     * @param loginId         Sa-Token 登录账号 ID（登录会话为 userId，代入会话为 targetUserId）
     * @param accessTokenHash 目标会话的 access token SHA-256 哈希
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    public void revokeSessionByAccessTokenHash(Object loginId, String accessTokenHash) {
        applySessionActionByAccessTokenHash(
            loginId, accessTokenHash, StpUtil::kickoutByTokenValue,
            "会话登录态已按 token 哈希强制撤销, loginId={}");
    }

    /**
     * 按 access token 哈希将单个会话标记为已被替换，旧令牌再访问会提示已在其他设备登录，并删除对应租户缓存
     *
     * @param loginId         Sa-Token 登录账号 ID（登录会话为 userId，代入会话为 targetUserId）
     * @param accessTokenHash 目标会话的 access token SHA-256 哈希
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    public void replaceSessionByAccessTokenHash(Object loginId, String accessTokenHash) {
        applySessionActionByAccessTokenHash(
            loginId, accessTokenHash, StpUtil::replacedByTokenValue,
            "会话登录态已按 token 哈希顶替, loginId={}");
    }

    /**
     * 按 access token 哈希普通退出单个会话，用于访问令牌轮换后清理旧令牌，不产生强制下线或会话被替换的提示
     *
     * @param loginId         Sa-Token 登录账号 ID
     * @param accessTokenHash 目标会话的 access token SHA-256 哈希
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    public void logoutSessionByAccessTokenHash(Object loginId, String accessTokenHash) {
        applySessionActionByAccessTokenHash(
            loginId, accessTokenHash, StpUtil::logoutByTokenValue,
            "旧访问令牌已按 token 哈希退出, loginId={}");
    }

    /**
     * 按哈希匹配账号令牌并变更登录态，成功后删除会话缓存，无匹配项时跳过
     * 已过期令牌直接清理账号终端记录，避免 Sa-Token 忽略已过期令牌而留下记录
     *
     * @param loginId         Sa-Token 登录账号 ID
     * @param accessTokenHash 目标会话的 access token SHA-256 哈希
     * @param sessionAction   命中令牌后执行的 Sa-Token 状态变更
     * @param logMessage      状态变更成功后的日志模板
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private void applySessionActionByAccessTokenHash(Object loginId, String accessTokenHash,
                                                     Consumer<String> sessionAction, String logMessage) {
        if (ObjectUtils.isEmpty(loginId) || StringUtils.isBlank(accessTokenHash)) {
            return;
        }
        findFirstTokenByAccessTokenHash(loginId, accessTokenHash).ifPresent(tokenValue -> {
            if (isTokenGone(tokenValue)) {
                removeTerminals(loginId, Set.of(tokenValue));
            } else {
                sessionAction.accept(tokenValue);
            }
            sessionContextCache.evict(tokenValue);
            log.debug(logMessage, loginId);
        });
    }

    /**
     * 定时清理账号会话中已失效的终端记录，有效令牌保留供撤销时查找
     * 逐终端访问 Redis，不用于实时登录请求；单个账号失败不影响其他账号
     *
     * @param loginIds Sa-Token 登录账号 ID 集合（即用户 ID）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    public void pruneExpiredTerminals(Collection<Long> loginIds) {
        CollectionUtils.toUniqueSet(loginIds).forEach(this::pruneExpiredTerminals);
    }

    /**
     * 清理单个账号会话里已经失效的终端记录
     *
     * @param loginId Sa-Token 登录账号 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private void pruneExpiredTerminals(Long loginId) {
        if (ObjectUtils.isEmpty(loginId)) {
            return;
        }
        try {
            // 1. 没有账号会话说明这个账号没有任何终端，不用处理
            SaSession session = StpUtil.getSessionByLoginId(loginId, false);
            if (session == null) {
                return;
            }

            // 2. 逐个确认终端的令牌是否还在 Redis 里，只挑出已经不存在的
            Set<String> goneTokens = session.terminalListCopy().stream()
                .map(SaTerminalInfo::getTokenValue)
                .filter(tokenValue -> StringUtils.isNotBlank(tokenValue) && isTokenGone(tokenValue))
                .collect(Collectors.toSet());
            if (goneTokens.isEmpty()) {
                return;
            }

            // 3. 删除失效终端并写回 Redis，写回前会重新读取最新的账号会话
            int removed = removeTerminals(loginId, goneTokens);
            log.debug("已清理账号会话中的失效终端, loginId={}, removed={}", loginId, removed);
        } catch (RuntimeException ex) {
            log.warn("清理账号会话中的失效终端失败, loginId={}", loginId, ex);
        }
    }

    /**
     * 按 Sa-Token 令牌映射键的剩余有效期判断记录是否已不存在
     *
     * @param tokenValue 令牌明文
     * @return {@code boolean} 令牌已不存在时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private static boolean isTokenGone(String tokenValue) {
        return StpUtil.getTokenTimeout(tokenValue) == SaTokenDao.NOT_VALUE_EXPIRE;
    }

    /**
     * 重新读取账号会话后批量移除指定终端并写回一次
     * 读写并非原子操作，并发登录新增的终端仍可能被覆盖
     *
     * @param loginId     Sa-Token 登录账号 ID
     * @param tokenValues 要删除的令牌明文
     * @return {@code int} 实际删除的终端数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private static int removeTerminals(Object loginId, Set<String> tokenValues) {
        SaSession session = StpUtil.getSessionByLoginId(loginId, false);
        if (session == null) {
            return 0;
        }
        int before = session.getTerminalList().size();
        session.getTerminalList().removeIf(terminal -> tokenValues.contains(terminal.getTokenValue()));
        int removed = before - session.getTerminalList().size();
        if (removed > 0) {
            session.update();
        }
        return removed;
    }

    /**
     * 在登录账号的 token 列表中找首个哈希匹配项；未匹配返回空
     *
     * @param loginId         登录账号 ID
     * @param accessTokenHash access token SHA-256 哈希
     * @return {@link Optional} 首个匹配的明文 token；无匹配时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private Optional<String> findFirstTokenByAccessTokenHash(Object loginId, String accessTokenHash) {
        List<String> tokenValues = StpUtil.getTokenValueListByLoginId(loginId);
        for (String tokenValue : tokenValues) {
            if (accessTokenHash.equals(TokenHasher.sha256Hex(tokenValue))) {
                return Optional.of(tokenValue);
            }
        }
        return Optional.empty();
    }
}
