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

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.modules.system.infrastructure.message.RedisMessageChannelCache;
import cn.zclabs.panova.plugins.message.channel.api.MessageSender;
import cn.zclabs.panova.plugins.message.channel.api.dto.MessageDeliveryCommandDTO;
import cn.zclabs.panova.plugins.message.channel.api.dto.MessageSendResultDTO;
import cn.zclabs.panova.plugins.message.channel.api.enums.MessageSendStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * 即时通讯通道基础支撑测试：令牌缓存 TTL、CAS 失效、并发等待中断以及 Webhook 校验与脱敏
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
class ImChannelSupportTest {

    @Test
    void tokenCacheSkipsNonPositiveTtlAndClampsShortExpiryBelowPlatformTtl() {
        InMemoryMessageChannelCache cache = new InMemoryMessageChannelCache();
        ImTokenCacheSupport support = new ImTokenCacheSupport(cache, "wecom", "app-1");

        String nonCached = support.getOrLoad(() -> ImTokenCacheSupport.TokenOutcome.ok("tok-zero", 0L));
        assertThat(nonCached).isEqualTo("tok-zero");
        assertThat(cache.get(support.cacheKey())).isNull();

        AtomicInteger calls = new AtomicInteger();
        String shortCached = support.getOrLoad(() -> {
            calls.incrementAndGet();
            return ImTokenCacheSupport.TokenOutcome.ok("tok-short", 10L);
        });
        assertThat(shortCached).isEqualTo("tok-short");
        assertThat(cache.get(support.cacheKey())).isEqualTo("tok-short");
        assertThat(support.getOrLoad(() -> {
            calls.incrementAndGet();
            return ImTokenCacheSupport.TokenOutcome.ok("tok-other", 7200L);
        })).isEqualTo("tok-short");
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    void tokenCacheCasInvalidateDoesNotDeleteNewerConcurrentToken() {
        InMemoryMessageChannelCache cache = new InMemoryMessageChannelCache();
        ImTokenCacheSupport support = new ImTokenCacheSupport(cache, "feishu", "app-2");

        cache.set(support.cacheKey(), "tok-new", Duration.ofMinutes(5));
        support.invalidate("tok-old");
        assertThat(cache.get(support.cacheKey())).isEqualTo("tok-new");

        support.invalidate("tok-new");
        assertThat(cache.get(support.cacheKey())).isNull();
    }

    @Test
    void tokenCacheInterruptedWaitRestoresInterruptFlagAndFailsRetryablyWithoutCallingLoader() throws Exception {
        InMemoryMessageChannelCache cache = new InMemoryMessageChannelCache();
        cache.tryLock("panova:lock:message:im-token:dingtalk:app-3", "other-node", Duration.ofSeconds(10));
        ImTokenCacheSupport support = new ImTokenCacheSupport(cache, "dingtalk", "app-3",
            Duration.ofSeconds(10), 5, 50L);

        AtomicBoolean loaderCalled = new AtomicBoolean(false);
        AtomicBoolean interruptRestored = new AtomicBoolean(false);
        AtomicBoolean threwRetryable = new AtomicBoolean(false);
        CountDownLatch finished = new CountDownLatch(1);

        Thread worker = new Thread(() -> {
            Thread.currentThread().interrupt();
            try {
                support.getOrLoad(() -> {
                    loaderCalled.set(true);
                    return ImTokenCacheSupport.TokenOutcome.ok("should-not-load", 7200L);
                });
            } catch (ImTokenCacheSupport.TokenFailureException ex) {
                MessageSendResultDTO result = ex.result();
                threwRetryable.set(result != null && result.status() == MessageSendStatus.RETRYABLE);
                interruptRestored.set(Thread.currentThread().isInterrupted());
            } finally {
                finished.countDown();
            }
        });
        worker.start();

        assertThat(finished.await(3, TimeUnit.SECONDS)).isTrue();
        assertThat(loaderCalled.get()).isFalse();
        assertThat(threwRetryable.get()).isTrue();
        assertThat(interruptRestored.get()).isTrue();
    }

    @Test
    void inMemoryAndRedisCacheRejectInvalidTtlAndUseCasDelete() {
        InMemoryMessageChannelCache memoryCache = new InMemoryMessageChannelCache();
        memoryCache.set("k-neg", "v", Duration.ZERO);
        assertThat(memoryCache.get("k-neg")).isNull();
        assertThat(memoryCache.tryLock("lock-bad", "owner", Duration.ZERO)).isFalse();

        RedisClient redisClient = mock(RedisClient.class);
        RedisMessageChannelCache redisCache = new RedisMessageChannelCache(redisClient);
        assertThat(redisCache.tryLock("lock-bad", "owner", Duration.ofSeconds(-1))).isFalse();
        verify(redisClient, never()).setIfAbsent("lock-bad", "owner", Duration.ofSeconds(-1));

        redisCache.deleteIfEquals("k1", "old-tok");
        verify(redisClient).deleteIfValueEquals("k1", "old-tok");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "https://oapi.dingtalk.com/robot/send%2e%2e?access_token=abc",
        "https://oapi.dingtalk.com//robot/send?access_token=abc",
        "https://oapi.dingtalk.com/robot/send/../gettoken",
        "https://oapi.dingtalk.com/robot/send/extra?access_token=abc"
    })
    void webhookValidatorRejectsTraversalEncodingDoubleSlashAndExtraSegments(String badUrl) {
        assertThatThrownBy(() -> ImWebhookValidator.validateOfficialWebhook(badUrl, "oapi.dingtalk.com", "/robot/send"))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getMessageKey())
            .isEqualTo("message.channel.im.webhook-blocked");
    }

    @Test
    void webhookValidatorEnforcesPatternAndRedactsFeishuSecretUsingMaskConstant() {
        Pattern feishuPattern = Pattern.compile("^/open-apis/bot/v2/hook/[A-Za-z0-9_-]+$");
        URI valid = ImWebhookValidator.validateOfficialWebhook(
            "https://open.feishu.cn/open-apis/bot/v2/hook/secret_token-01",
            "open.feishu.cn", feishuPattern);
        assertThat(ImWebhookValidator.redact(valid))
            .isEqualTo("https://open.feishu.cn/open-apis/bot/v2/hook/" + Chars.MASK);
    }

    @Test
    void safeReasonMasksSecretCrossingTruncationBoundaryBeforeAbbreviating() {
        String configuredSecret = "top-secret-credential-9876543210";
        String extraSecret = "extra-token-crossing-200-boundary-xyz";
        try (AbstractImMessageSender sender = new AbstractImMessageSender(
            RestClient.builder().build(), new String[] {configuredSecret}, null) {
            @Override
            public MessageSendResultDTO send(MessageDeliveryCommandDTO command) {
                return MessageSendResultDTO.accepted(null);
            }

            @Override
            public void check() {
            }
        }) {
            String padding = "a".repeat(190);
            RuntimeException rootWithConfigured = new RuntimeException(padding + configuredSecret + " tail");
            String maskedConfigured = sender.safeReason(new IllegalStateException("outer", rootWithConfigured));
            assertThat(maskedConfigured)
                .hasSizeLessThanOrEqualTo(MessageSender.REASON_MAX)
                .contains(Chars.FOUR_CHAR_MASK)
                .doesNotContain("top-sec")
                .doesNotContain(configuredSecret);

            RuntimeException rootWithExtra = new RuntimeException(padding + extraSecret + " tail");
            String maskedExtra = sender.safeReason(rootWithExtra, extraSecret);
            assertThat(maskedExtra)
                .hasSizeLessThanOrEqualTo(MessageSender.REASON_MAX)
                .contains(Chars.FOUR_CHAR_MASK)
                .doesNotContain("extra-tok")
                .doesNotContain(extraSecret);

            assertThat(sender.safeReason((Throwable) null)).isEmpty();
        }
    }
}
