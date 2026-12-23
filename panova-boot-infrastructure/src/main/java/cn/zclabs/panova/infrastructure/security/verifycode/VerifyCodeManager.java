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

package cn.zclabs.panova.infrastructure.security.verifycode;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.util.HashUtils;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.cache.RedisScripts;
import cn.zclabs.panova.infrastructure.cache.WindowLimit;
import cn.zclabs.panova.infrastructure.security.AuthRedisKeys;
import cn.zclabs.panova.infrastructure.sensitive.SensitiveType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 按用途、渠道和目标签发与核对验证码，仅保存目标摘要、验证码摘要和剩余次数
 * 签发先检查重发与每日限额，核对通过或次数用尽时删除；发送消息由调用方负责
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-05
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VerifyCodeManager {

    /**
     * 验证码键：{@code panova:auth:verify-code:{用途}:{渠道、地址和所属用户的摘要}}，值为 Hash
     */
    private static final String CODE_KEY_TEMPLATE = AuthRedisKeys.PREFIX + "verify-code:%s:%s";

    /**
     * 验证码 Hash 中保存验证码摘要的字段，与 {@link RedisScripts#VERIFY_CODE_CHECK} 一致
     */
    private static final String DIGEST_FIELD = "h";

    /**
     * 验证码 Hash 中保存剩余尝试次数的字段，与 {@link RedisScripts#VERIFY_CODE_CHECK} 一致
     */
    private static final String ATTEMPTS_FIELD = "a";

    /**
     * 重发间隔键：{@code panova:auth:verify-code-resend:{用途}:{渠道和地址的摘要}}，按重发间隔内最多 1 次计数
     */
    private static final String RESEND_KEY_TEMPLATE = AuthRedisKeys.PREFIX + "verify-code-resend:%s:%s";

    /**
     * 目标每日次数键：{@code panova:auth:verify-code-daily:{渠道和地址的摘要}}，各用途合计
     */
    private static final String TARGET_DAILY_KEY_TEMPLATE = AuthRedisKeys.PREFIX + "verify-code-daily:%s";

    /**
     * IP 每日次数键：{@code panova:auth:verify-code-daily-ip:{IP 摘要}}，各用途合计
     */
    private static final String IP_DAILY_KEY_TEMPLATE = AuthRedisKeys.PREFIX + "verify-code-daily-ip:%s";

    /**
     * 每日次数的统计窗口，从当天第一次发送开始计时
     */
    private static final Duration DAILY_WINDOW = Duration.ofDays(1);

    /**
     * 验证码取值上限，生成 6 位数字
     */
    private static final int CODE_BOUND = 1_000_000;

    /**
     * 验证码格式
     */
    private static final String CODE_FORMAT = "%06d";

    /**
     * 生成验证码的随机数源
     */
    private final SecureRandom random = new SecureRandom();

    private final RedisClient redisClient;

    /**
     * 签发验证码；重发间隔、目标或 IP 的每日次数未通过时不签发，返回需要等待的秒数
     *
     * @param target   验证码目标
     * @param clientIp 客户端 IP
     * @param limits   有效期、重发间隔和次数上限
     * @return {@link IssueResult} 签发结果，签发成功时带验证码明文，由调用方发送后丢弃
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    public IssueResult issue(Target target, String clientIp, Limits limits) {
        // 1. 依次检查重发间隔、目标每日次数和 IP 每日次数，都通过时才一起计数
        String addressDigest = HashUtils.sha256Hex(target.addressKey());
        String ipDigest = HashUtils.sha256Hex(StringUtils.defaultIfBlank(clientIp, Chars.UNKNOWN));
        WindowLimit.Result counted = redisClient.incrementWithinLimits(List.of(
            new WindowLimit(RESEND_KEY_TEMPLATE.formatted(target.purpose().name(), addressDigest), 1, limits.resendInterval()),
            new WindowLimit(TARGET_DAILY_KEY_TEMPLATE.formatted(addressDigest), limits.dailyLimitPerTarget(), DAILY_WINDOW),
            new WindowLimit(IP_DAILY_KEY_TEMPLATE.formatted(ipDigest), limits.dailyLimitPerIp(), DAILY_WINDOW)));

        // 2. 未通过时按触发的限额返回状态，下标与上面限额的顺序对应，等待时间向上取整到秒
        if (counted.blocked()) {
            IssueStatus status = switch (counted.blockedIndex()) {
                case 0 -> IssueStatus.TOO_FREQUENT;
                case 1 -> IssueStatus.TARGET_LIMITED;
                default -> IssueStatus.IP_LIMITED;
            };
            long retryAfterSeconds = Math.max(1L, Math.ceilDiv(counted.retryAfterMillis(), TimeUnit.SECONDS.toMillis(1)));
            log.info("验证码未签发 purpose={} channel={} target={} status={} retryAfterSeconds={}", target.purpose(),
                target.channel(), target.maskedAddress(), status, retryAfterSeconds);
            return new IssueResult(status, null, retryAfterSeconds);
        }

        // 3. 生成验证码并覆盖同一目标的旧验证码，摘要以验证码键加盐，不同目标的相同验证码摘要不同
        String code = CODE_FORMAT.formatted(random.nextInt(CODE_BOUND));
        String codeKey = codeKey(target);
        redisClient.hashPutAllAndExpire(codeKey, Map.of(DIGEST_FIELD, codeDigest(codeKey, code),
            ATTEMPTS_FIELD, String.valueOf(limits.maxAttempts())), limits.ttl());
        log.info("验证码已签发 purpose={} channel={} target={}", target.purpose(), target.channel(), target.maskedAddress());
        return new IssueResult(IssueStatus.ISSUED, code, 0L);
    }

    /**
     * 校验验证码；通过后验证码立即作废，输错次数用完时同样作废
     *
     * @param target 验证码目标，需与签发时一致
     * @param code   用户提交的验证码
     * @return {@link CheckResult} 校验结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    public CheckResult check(Target target, String code) {
        if (StringUtils.isBlank(code)) {
            return CheckResult.MISMATCH;
        }
        String codeKey = codeKey(target);
        Long status = redisClient.executeScript(RedisScripts.VERIFY_CODE_CHECK, List.of(codeKey), codeDigest(codeKey, code.strip()));
        CheckResult result = CheckResult.values()[status.intValue()];
        if (result != CheckResult.PASSED) {
            log.info("验证码校验未通过 purpose={} channel={} target={} result={}", target.purpose(), target.channel(),
                target.maskedAddress(), result);
        }
        return result;
    }

    /**
     * 生成验证码键
     *
     * @param target 验证码目标
     * @return {@link String} Redis 键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    private static String codeKey(Target target) {
        return CODE_KEY_TEMPLATE.formatted(target.purpose().name(),
            HashUtils.sha256Hex("%s:%s".formatted(target.addressKey(), StringUtils.defaultString(target.owner()))));
    }

    /**
     * 计算验证码摘要
     *
     * @param codeKey 验证码键，作为盐值
     * @param code    验证码明文
     * @return {@link String} 验证码摘要
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    private static String codeDigest(String codeKey, String code) {
        return HashUtils.sha256Hex("%s:%s".formatted(codeKey, code));
    }

    /**
     * 验证码目标
     *
     * @param purpose 用途
     * @param channel 发送渠道
     * @param address 存储格式的接收地址
     * @param owner   验证码所属用户，绑定和验证身份时为用户 ID，登录时为空；所属用户不同的验证码不能互用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    public record Target(VerifyCodePurpose purpose, VerifyCodeChannel channel, String address, String owner) {

        /**
         * 渠道和地址组成的目标标识，用于重发间隔和每日次数
         *
         * @return {@link String} 目标标识
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-05
         */
        String addressKey() {
            return "%s:%s".formatted(channel.name(), address);
        }

        /**
         * 掩码后的地址，只用于日志
         *
         * @return {@link String} 掩码后的地址
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-05
         */
        String maskedAddress() {
            return (channel == VerifyCodeChannel.EMAIL ? SensitiveType.EMAIL : SensitiveType.PHONE).mask(address);
        }
    }

    /**
     * 验证码限制
     *
     * @param ttl                 有效期
     * @param resendInterval      同一目标两次发送的最小间隔
     * @param maxAttempts         最多尝试次数，输错达到次数后验证码作废
     * @param dailyLimitPerTarget 同一目标每天最多发送次数
     * @param dailyLimitPerIp     同一 IP 每天最多发送次数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    public record Limits(Duration ttl, Duration resendInterval, int maxAttempts, int dailyLimitPerTarget,
                         int dailyLimitPerIp) {
    }

    /**
     * 签发结果
     *
     * @param status            签发状态
     * @param code              签发成功时的验证码明文，其余为空
     * @param retryAfterSeconds 未签发时需要等待的秒数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    public record IssueResult(IssueStatus status, String code, long retryAfterSeconds) {

        /**
         * 是否已签发
         *
         * @return {@code boolean} true 表示已签发
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-05
         */
        public boolean issued() {
            return status == IssueStatus.ISSUED;
        }
    }

    /**
     * 签发状态
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    public enum IssueStatus {

        /**
         * 已签发
         */
        ISSUED,

        /**
         * 未到重发间隔
         */
        TOO_FREQUENT,

        /**
         * 目标当天发送次数已达上限
         */
        TARGET_LIMITED,

        /**
         * IP 当天发送次数已达上限
         */
        IP_LIMITED
    }

    /**
     * 校验结果，顺序与 {@link RedisScripts#VERIFY_CODE_CHECK} 的返回值一致
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    public enum CheckResult {

        /**
         * 验证码不存在或已过期
         */
        EXPIRED,

        /**
         * 校验通过
         */
        PASSED,

        /**
         * 验证码错误，还可以再试
         */
        MISMATCH,

        /**
         * 验证码错误且次数已用完，已作废
         */
        EXHAUSTED
    }
}
