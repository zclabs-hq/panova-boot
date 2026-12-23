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

import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.cache.RedisScripts;
import cn.zclabs.panova.infrastructure.cache.WindowLimit;
import cn.zclabs.panova.infrastructure.security.verifycode.VerifyCodeManager.CheckResult;
import cn.zclabs.panova.infrastructure.security.verifycode.VerifyCodeManager.IssueResult;
import cn.zclabs.panova.infrastructure.security.verifycode.VerifyCodeManager.IssueStatus;
import cn.zclabs.panova.infrastructure.security.verifycode.VerifyCodeManager.Limits;
import cn.zclabs.panova.infrastructure.security.verifycode.VerifyCodeManager.Target;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证码签发与校验：键名不含地址明文，用途和所属用户不同的验证码互不通用，限额按顺序映射为签发状态
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-05
 */
@ExtendWith(MockitoExtension.class)
class VerifyCodeManagerTest {

    /**
     * 测试使用的接收地址
     */
    private static final String ADDRESS = "zhangsan@example.com";

    /**
     * 测试使用的客户端 IP
     */
    private static final String CLIENT_IP = "203.0.113.7";

    /**
     * 默认限制：5 分钟有效，60 秒重发，5 次尝试，目标每天 10 次，IP 每天 50 次
     */
    private static final Limits LIMITS = new Limits(Duration.ofMinutes(5), Duration.ofSeconds(60), 5, 10, 50);

    @Mock
    private RedisClient redisClient;

    /**
     * 被测对象
     */
    private VerifyCodeManager manager;

    @BeforeEach
    void setUp() {
        manager = new VerifyCodeManager(redisClient);
    }

    @Test
    @SuppressWarnings("unchecked")
    void issueCountsLimitsThenWritesDigest() {
        when(redisClient.incrementWithinLimits(anyList())).thenReturn(WindowLimit.Result.PASSED);

        IssueResult result = manager.issue(bindTarget("7"), CLIENT_IP, LIMITS);

        assertThat(result.issued()).isTrue();
        assertThat(result.code()).matches("\\d{6}");
        ArgumentCaptor<List<WindowLimit>> limits = ArgumentCaptor.forClass(List.class);
        verify(redisClient).incrementWithinLimits(limits.capture());
        assertThat(limits.getValue()).extracting(WindowLimit::limit).containsExactly(1L, 10L, 50L);
        assertThat(limits.getValue()).extracting(WindowLimit::window)
            .containsExactly(Duration.ofSeconds(60), Duration.ofDays(1), Duration.ofDays(1));
        assertThat(limits.getValue().getFirst().key()).startsWith("panova:auth:verify-code-resend:BIND:");

        ArgumentCaptor<String> codeKey = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Map<String, String>> fields = ArgumentCaptor.forClass(Map.class);
        verify(redisClient).hashPutAllAndExpire(codeKey.capture(), fields.capture(), eq(Duration.ofMinutes(5)));
        assertThat(codeKey.getValue()).startsWith("panova:auth:verify-code:BIND:");
        assertThat(fields.getValue()).containsEntry("a", "5").containsOnlyKeys("h", "a");
        assertThat(fields.getValue().get("h")).hasSize(64);
    }

    @Test
    void blockedLimitMapsToStatusWithoutWritingCode() {
        when(redisClient.incrementWithinLimits(anyList())).thenReturn(new WindowLimit.Result(0, 41_200L),
            new WindowLimit.Result(1, 3_600_000L), new WindowLimit.Result(2, 1L));

        IssueResult tooFrequent = manager.issue(bindTarget("7"), CLIENT_IP, LIMITS);
        IssueResult targetLimited = manager.issue(bindTarget("7"), CLIENT_IP, LIMITS);
        IssueResult ipLimited = manager.issue(bindTarget("7"), CLIENT_IP, LIMITS);

        assertThat(tooFrequent.status()).isEqualTo(IssueStatus.TOO_FREQUENT);
        assertThat(tooFrequent.code()).isNull();
        assertThat(tooFrequent.retryAfterSeconds()).isEqualTo(42L);
        assertThat(targetLimited.status()).isEqualTo(IssueStatus.TARGET_LIMITED);
        assertThat(targetLimited.retryAfterSeconds()).isEqualTo(3600L);
        assertThat(ipLimited.status()).isEqualTo(IssueStatus.IP_LIMITED);
        assertThat(ipLimited.retryAfterSeconds()).isEqualTo(1L);
        verify(redisClient, never()).hashPutAllAndExpire(anyString(), anyMap(), any(Duration.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void keysHideAddressAndCodeKeyDependsOnPurposeAndOwner() {
        when(redisClient.incrementWithinLimits(anyList())).thenReturn(WindowLimit.Result.PASSED);

        manager.issue(bindTarget("7"), CLIENT_IP, LIMITS);
        manager.issue(bindTarget("8"), CLIENT_IP, LIMITS);
        manager.issue(new Target(VerifyCodePurpose.STEP_UP, VerifyCodeChannel.EMAIL, ADDRESS, "7"), CLIENT_IP, LIMITS);

        ArgumentCaptor<List<WindowLimit>> limits = ArgumentCaptor.forClass(List.class);
        verify(redisClient, times(3)).incrementWithinLimits(limits.capture());
        ArgumentCaptor<String> codeKeys = ArgumentCaptor.forClass(String.class);
        verify(redisClient, times(3)).hashPutAllAndExpire(codeKeys.capture(), anyMap(), any(Duration.class));
        assertThat(codeKeys.getAllValues()).doesNotHaveDuplicates()
            .noneMatch(key -> key.contains("zhangsan") || key.contains(CLIENT_IP));
        assertThat(limits.getAllValues().stream().flatMap(List::stream).map(WindowLimit::key))
            .noneMatch(key -> key.contains("zhangsan") || key.contains(CLIENT_IP));
        // 每日次数按渠道和地址合计各用途
        assertThat(limits.getAllValues().stream().map(list -> list.get(1).key()).distinct()).hasSize(1);
    }

    @Test
    @SuppressWarnings("unchecked")
    void checkSubmitsTheDigestWrittenAtIssue() {
        when(redisClient.incrementWithinLimits(anyList())).thenReturn(WindowLimit.Result.PASSED);
        IssueResult issued = manager.issue(bindTarget("7"), CLIENT_IP, LIMITS);
        ArgumentCaptor<String> codeKey = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Map<String, String>> fields = ArgumentCaptor.forClass(Map.class);
        verify(redisClient).hashPutAllAndExpire(codeKey.capture(), fields.capture(), any(Duration.class));
        when(redisClient.executeScript(eq(RedisScripts.VERIFY_CODE_CHECK), anyList(), any(String[].class))).thenReturn(1L);

        assertThat(manager.check(bindTarget("7"), " %s ".formatted(issued.code()))).isEqualTo(CheckResult.PASSED);

        verify(redisClient).executeScript(RedisScripts.VERIFY_CODE_CHECK, List.of(codeKey.getValue()),
            fields.getValue().get("h"));
    }

    @Test
    void checkMapsScriptResult() {
        when(redisClient.executeScript(eq(RedisScripts.VERIFY_CODE_CHECK), anyList(), any(String[].class)))
            .thenReturn(1L, 2L, 3L, 0L);

        assertThat(manager.check(bindTarget("7"), "123456")).isEqualTo(CheckResult.PASSED);
        assertThat(manager.check(bindTarget("7"), "123456")).isEqualTo(CheckResult.MISMATCH);
        assertThat(manager.check(bindTarget("7"), "123456")).isEqualTo(CheckResult.EXHAUSTED);
        assertThat(manager.check(bindTarget("7"), "123456")).isEqualTo(CheckResult.EXPIRED);
        assertThat(manager.check(bindTarget("7"), " ")).isEqualTo(CheckResult.MISMATCH);
    }

    /**
     * 绑定邮箱的验证码目标
     *
     * @param owner 所属用户 ID
     * @return {@link Target} 验证码目标
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    private static Target bindTarget(String owner) {
        return new Target(VerifyCodePurpose.BIND, VerifyCodeChannel.EMAIL, ADDRESS, owner);
    }
}
