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

package cn.zclabs.panova.infrastructure.security.login;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.util.HashUtils;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.cache.RedisScripts;
import cn.zclabs.panova.infrastructure.security.AuthRedisKeys;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * 累计登录身份的连续失败次数，每达到次数上限的整数倍就锁定，锁定时长逐次翻倍直至上限
 * 失败计数保留至到期或主动清除，登录成功和管理员解锁按调用方要求清除
 * IP 计数只决定是否要求行为验证码，不锁定 IP，也不随单个用户登录成功清零
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-15
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LoginLockManager {

    /**
     * 失败计数键：{@code panova:auth:login-fail:{身份摘要}}
     */
    private static final String FAILURE_KEY_TEMPLATE = AuthRedisKeys.PREFIX + "login-fail:%s";

    /**
     * 锁定标记键：{@code panova:auth:login-lock:{身份摘要}}
     */
    private static final String LOCK_KEY_TEMPLATE = AuthRedisKeys.PREFIX + "login-lock:%s";

    /**
     * IP 失败计数键：{@code panova:auth:login-fail-ip:{IP 摘要}}
     */
    private static final String IP_FAILURE_KEY_TEMPLATE = AuthRedisKeys.PREFIX + "login-fail-ip:%s";

    private final RedisClient redisClient;

    /**
     * 查询登录身份剩余的锁定时长
     *
     * @param subject 登录身份
     * @return {@code long} 剩余锁定秒数；未锁定时为 0
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    public long getLockRemainingSeconds(String subject) {
        Long ttl = redisClient.getExpireSeconds(digestKey(LOCK_KEY_TEMPLATE, subject));
        return ttl != null && ttl > 0 ? ttl : 0L;
    }

    /**
     * 查询登录身份当前的连续失败次数
     *
     * @param subject 登录身份
     * @return {@code long} 连续失败次数；没有记录或已过期时为 0
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    public long getFailureCount(String subject) {
        return Objects.requireNonNullElse(redisClient.getLong(digestKey(FAILURE_KEY_TEMPLATE, subject)), 0L);
    }

    /**
     * 查询客户端 IP 在计数窗口内的失败次数
     *
     * @param clientIp 客户端 IP
     * @return {@code long} 失败次数；没有记录或已过期时为 0
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    public long getIpFailureCount(String clientIp) {
        return Objects.requireNonNullElse(redisClient.getLong(digestKey(IP_FAILURE_KEY_TEMPLATE, clientIp)), 0L);
    }

    /**
     * 记录客户端 IP 的一次登录凭据校验失败；只计数，不锁定
     *
     * @param clientIp 客户端 IP
     * @param window   计数窗口，从该 IP 第一次失败开始计时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    public void recordIpFailure(String clientIp, Duration window) {
        redisClient.incrementInWindow(digestKey(IP_FAILURE_KEY_TEMPLATE, clientIp), 1L, window);
    }

    /**
     * 记录一次登录凭据校验失败，连续失败次数每达到上限的整数倍就锁定该身份一次，锁定时长逐次翻倍
     *
     * @param subject       登录身份
     * @param retention     连续失败次数的保留时长，每次失败重新计时
     * @param maxFailures   每连续失败多少次锁定一次
     * @param firstLockTime 第一次锁定的时长
     * @param maxLockTime   锁定时长上限
     * @return {@link FailureStatus} 本次是否锁定、距离下一次锁定还剩几次以及锁定时长
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    public FailureStatus recordFailure(String subject, Duration retention, int maxFailures, Duration firstLockTime,
                                       Duration maxLockTime) {
        // 1. 用身份摘要生成键，在同一 Lua 脚本中累计失败、更新有效期并按需锁定
        String digest = HashUtils.sha256Hex(subject);
        List<String> keys = List.of(FAILURE_KEY_TEMPLATE.formatted(digest), LOCK_KEY_TEMPLATE.formatted(digest));
        List<?> result = redisClient.executeScript(RedisScripts.LOGIN_FAILURE_RECORD, keys, String.valueOf(retention.toSeconds()),
            String.valueOf(maxFailures), String.valueOf(firstLockTime.toSeconds()), String.valueOf(maxLockTime.toSeconds()));

        // 2. 核对脚本结果后返回剩余次数与锁定时长，本次触发锁定时记录日志
        if (result.size() != 2) {
            throw new IllegalStateException("登录失败计数脚本返回值异常: %s".formatted(result));
        }
        FailureStatus status = new FailureStatus(((Number) result.get(0)).intValue(), ((Number) result.get(1)).longValue());
        if (status.locked()) {
            log.warn("登录连续失败次数达到上限，已临时锁定 subjectDigest={} lockSeconds={}", digest, status.lockSeconds());
        }
        return status;
    }

    /**
     * 登录身份启用且密码校验通过后清除失败计数，不解除已有锁定
     *
     * @param subject 登录身份
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    public void clearFailures(String subject) {
        redisClient.delete(digestKey(FAILURE_KEY_TEMPLATE, subject));
    }

    /**
     * 管理员解锁：同时删除锁定标记和连续失败次数，下一次锁定重新按第一次的时长计算，登录时也不再因账号失败次数要求验证码
     * IP 失败计数不属于某个身份，不在此清除
     *
     * @param subject 登录身份
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    public void unlock(String subject) {
        String digest = HashUtils.sha256Hex(subject);
        redisClient.delete(List.of(LOCK_KEY_TEMPLATE.formatted(digest), FAILURE_KEY_TEMPLATE.formatted(digest)));
    }

    /**
     * 用原值的摘要填充键模板，键名中不出现账号或 IP 明文
     *
     * @param template 键模板，只有一个 {@code %s}
     * @param value    登录身份或客户端 IP，取不到 IP 时为 null
     * @return {@link String} Redis 键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    private static String digestKey(String template, String value) {
        // 取不到 IP 的请求共用一个计数键，与验证码签发的 IP 计数一致
        return template.formatted(HashUtils.sha256Hex(Objects.toString(value, Chars.UNKNOWN)));
    }

    /**
     * 记录一次失败后的锁定状态
     *
     * @param remainingFailures 距离下一次锁定还能失败的次数；为 0 表示本次已锁定
     * @param lockSeconds       本次已锁定时为锁定秒数，未锁定时为下一次锁定将持续的秒数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    public record FailureStatus(int remainingFailures, long lockSeconds) {

        /**
         * 本次失败是否触发了锁定
         *
         * @return {@code boolean} true 表示已锁定
         * @author payne.zhuang
         * @since 1.0.0 - 2026-03-15
         */
        public boolean locked() {
            return remainingFailures == 0;
        }
    }
}
