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

package cn.zclabs.panova.plugins.message.channel.api.support;

import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.plugins.message.channel.api.dto.MessageSendResultDTO;
import cn.zclabs.panova.plugins.message.channel.api.spi.MessageChannelCache;
import org.apache.commons.lang3.StringUtils;

import java.io.Serial;
import java.time.Duration;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * 即时通讯应用令牌缓存与分布式锁刷新工具
 * <p>
 * 令牌键格式为 {@code panova:message:im-token:{provider}:{channelCode}}，
 * 写入时提前 5 分钟过期以便自动刷新，并在并发刷新时通过短期互斥锁减少重复请求
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
public final class ImTokenCacheSupport {

    /**
     * 令牌缓存键前缀
     */
    public static final String TOKEN_KEY_PREFIX = "panova:message:im-token:";

    /**
     * 令牌刷新锁键前缀
     */
    private static final String LOCK_KEY_PREFIX = "panova:lock:message:im-token:";

    /**
     * 提前刷新余量，到期前 5 分钟视为过期
     */
    private static final Duration REFRESH_MARGIN = Duration.ofMinutes(5);

    /**
     * 缓存最小有效期，避免平台返回过短有效期时写入无效 TTL
     */
    private static final Duration MIN_TTL = Duration.ofSeconds(30);

    /**
     * 默认刷新互斥锁租约时长，覆盖默认连接与读取超时
     */
    private static final Duration DEFAULT_LOCK_TTL = Duration.ofSeconds(15);

    /**
     * 默认未抢到锁时的等待重试次数（共 10 秒，覆盖 3 秒连接加 5 秒读取的默认 HTTP 超时与余量）
     */
    private static final int DEFAULT_WAIT_RETRIES = 100;

    /**
     * 默认每次等待其他节点完成刷新的休眠毫秒数
     */
    private static final long DEFAULT_WAIT_MILLIS = 100L;

    /**
     * 刷新互斥锁最大租约秒数
     */
    private static final long MAX_LOCK_SECONDS = 120L;

    /**
     * 缓存与锁扩展实现
     */
    private final MessageChannelCache cache;

    /**
     * 平台标识，如 wecom、feishu、dingtalk
     */
    private final String provider;

    /**
     * 渠道账号编码
     */
    private final String channelCode;

    /**
     * 刷新互斥锁租约时长
     */
    private final Duration lockTtl;

    /**
     * 等待其他节点完成刷新的重试次数
     */
    private final int waitRetries;

    /**
     * 每次等待其他节点完成刷新的休眠毫秒数
     */
    private final long waitMillis;

    /**
     * 创建应用令牌缓存工具，使用默认等待策略
     *
     * @param cache       缓存实现，未提供时使用进程内缓存
     * @param provider    平台标识
     * @param channelCode 渠道账号编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public ImTokenCacheSupport(MessageChannelCache cache, String provider, String channelCode) {
        this(cache, provider, channelCode, DEFAULT_LOCK_TTL, DEFAULT_WAIT_RETRIES, DEFAULT_WAIT_MILLIS);
    }

    /**
     * 按配置 HTTP 超时创建应用令牌缓存工具，使等待窗口覆盖远端请求耗时并保留余量
     *
     * @param cache                 缓存实现，未提供时使用进程内缓存
     * @param provider              平台标识
     * @param channelCode           渠道账号编码
     * @param connectTimeoutSeconds HTTP 连接超时秒数
     * @param readTimeoutSeconds    HTTP 读取超时秒数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public ImTokenCacheSupport(MessageChannelCache cache, String provider, String channelCode,
                               int connectTimeoutSeconds, int readTimeoutSeconds) {
        this(cache, provider, channelCode,
            Duration.ofSeconds(Math.min(MAX_LOCK_SECONDS,
                Math.max(DEFAULT_LOCK_TTL.toSeconds(), (long) connectTimeoutSeconds + readTimeoutSeconds + 5L))),
            (int) Math.min(600L, Math.max(10L, ((long) connectTimeoutSeconds + readTimeoutSeconds + 2L) * 10L)),
            DEFAULT_WAIT_MILLIS);
    }

    /**
     * 创建可自定义锁租约和等待策略的应用令牌缓存工具，供单元测试覆盖快速等待超时的场景
     *
     * @param cache       缓存实现，未提供时使用进程内缓存
     * @param provider    平台标识
     * @param channelCode 渠道账号编码
     * @param lockTtl     互斥锁租约时长
     * @param waitRetries 等待重试次数
     * @param waitMillis  单次等待休眠毫秒数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public ImTokenCacheSupport(MessageChannelCache cache, String provider, String channelCode,
                               Duration lockTtl, int waitRetries, long waitMillis) {
        this.cache = Objects.requireNonNullElseGet(cache, InMemoryMessageChannelCache::new);
        this.provider = provider;
        this.channelCode = channelCode;
        this.lockTtl = (lockTtl == null || lockTtl.isNegative() || lockTtl.isZero()) ? DEFAULT_LOCK_TTL : lockTtl;
        this.waitRetries = Math.max(0, waitRetries);
        this.waitMillis = Math.max(1L, waitMillis);
    }

    /**
     * 读取实际使用的缓存实现
     *
     * @return {@link MessageChannelCache} 缓存实现
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public MessageChannelCache cache() {
        return cache;
    }

    /**
     * 令牌缓存键
     *
     * @return {@link String} 完整缓存键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public String cacheKey() {
        return "%s%s:%s".formatted(TOKEN_KEY_PREFIX, provider, channelCode);
    }

    /**
     * 读取缓存令牌，未命中时加互斥锁加载并缓存
     *
     * @param loader 远端令牌获取器
     * @return {@link String} 可用的应用令牌
     * @throws TokenFailureException 远端获取令牌失败时抛出，携带已分类的发送结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public String getOrLoad(Supplier<TokenOutcome> loader) {
        // 1. 优先读取共享缓存，命中有效令牌后直接返回
        String key = cacheKey();
        String cached = cache.get(key);
        if (StringUtils.isNotBlank(cached)) {
            return cached;
        }

        // 2. 缓存未命中时尝试加锁，持锁后再查一次缓存，仍然缺失才请求令牌
        String lockKey = "%s%s:%s".formatted(LOCK_KEY_PREFIX, provider, channelCode);
        String owner = UuidUtils.compactUuid();
        if (cache.tryLock(lockKey, owner, lockTtl)) {
            try {
                // 二次检查，避免刚拿到锁时前一个持锁者已经写回新令牌
                String refreshed = cache.get(key);
                if (StringUtils.isNotBlank(refreshed)) {
                    return refreshed;
                }
                return fetchAndStore(key, loader);
            } finally {
                cache.unlock(lockKey, owner);
            }
        }

        // 3. 未取得锁时等待其他线程写入缓存，超时后直接请求令牌
        for (int i = 0; i < waitRetries; i++) {
            try {
                Thread.sleep(waitMillis);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new TokenFailureException(
                    MessageSendResultDTO.retryable("message.send.im.token-interrupted"));
            }
            String waited = cache.get(key);
            if (StringUtils.isNotBlank(waited)) {
                return waited;
            }
        }
        return fetchAndStore(key, loader);
    }

    /**
     * 仅在缓存当前值仍等于本次失效令牌时删除，避免误删其他并发线程刚写入的新令牌
     *
     * @param failedToken 已确认失效的令牌，为空白时直接忽略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public void invalidate(String failedToken) {
        if (StringUtils.isBlank(failedToken)) {
            return;
        }
        cache.deleteIfEquals(cacheKey(), failedToken);
    }

    /**
     * 请求新令牌，并按预留的刷新时间设置缓存有效期
     *
     * @param key    缓存键
     * @param loader 远端令牌获取器
     * @return {@link String} 新令牌
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private String fetchAndStore(String key, Supplier<TokenOutcome> loader) {
        TokenOutcome loaded = loader.get();
        if (!loaded.success()) {
            throw new TokenFailureException(loaded.failureResult());
        }
        long expiresInSeconds = loaded.expiresInSeconds();
        if (expiresInSeconds > 0L) {
            long reusableSeconds = Math.min(expiresInSeconds,
                Math.max(expiresInSeconds - REFRESH_MARGIN.toSeconds(), MIN_TTL.toSeconds()));
            cache.set(key, loaded.token(), Duration.ofSeconds(reusableSeconds));
        }
        return loaded.token();
    }

    /**
     * 远端获取应用令牌的结果
     *
     * @param success          是否成功
     * @param retryable        失败时是否可重试
     * @param token            应用令牌
     * @param expiresInSeconds 平台返回的有效秒数
     * @param code             失败时的错误码
     * @param reason           失败时已脱敏的原因
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public record TokenOutcome(boolean success, boolean retryable, String token, long expiresInSeconds,
                               String code, String reason) {

        /**
         * 构造成功结果
         *
         * @param token            应用令牌
         * @param expiresInSeconds 有效秒数
         * @return {@link TokenOutcome} 成功结果
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-06
         */
        public static TokenOutcome ok(String token, long expiresInSeconds) {
            return new TokenOutcome(true, false, token, expiresInSeconds, null, null);
        }

        /**
         * 构造失败结果
         *
         * @param retryable 是否可重试
         * @param code      错误码
         * @param reason    已脱敏的原因
         * @return {@link TokenOutcome} 失败结果
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-06
         */
        public static TokenOutcome failure(boolean retryable, String code, String reason) {
            return new TokenOutcome(false, retryable, null, 0L, code, reason);
        }

        /**
         * 把失败结果转换为投递结果
         *
         * @return {@link MessageSendResultDTO} 可重试或不可重试的投递结果
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-06
         */
        public MessageSendResultDTO failureResult() {
            return retryable
                ? MessageSendResultDTO.retryable("message.send.im.token", code)
                : MessageSendResultDTO.failed("message.send.im.token", code);
        }
    }

    /**
     * 获取令牌失败时抛出的控制异常，携带已分类的投递结果
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static final class TokenFailureException extends RuntimeException {

        /**
         * 序列化版本号
         */
        @Serial
        private static final long serialVersionUID = -2781649305718264932L;

        /**
         * 分类后的投递结果
         */
        private final transient MessageSendResultDTO result;

        /**
         * 创建令牌失败异常
         *
         * @param result 分类后的投递结果
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-06
         */
        private TokenFailureException(MessageSendResultDTO result) {
            super("im token failed");
            this.result = result;
        }

        /**
         * 读取分类后的投递结果
         *
         * @return {@link MessageSendResultDTO} 投递结果
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-06
         */
        public MessageSendResultDTO result() {
            return result;
        }
    }
}
