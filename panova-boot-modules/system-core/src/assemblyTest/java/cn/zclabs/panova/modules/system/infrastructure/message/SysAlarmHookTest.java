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

package cn.zclabs.panova.modules.system.infrastructure.message;

import cn.zclabs.panova.infrastructure.alarm.UnhandledExceptionAlarm;
import cn.zclabs.panova.infrastructure.alarm.UntrustedTraceSourceAlarm;
import cn.zclabs.panova.infrastructure.cache.CooldownBatch;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.log.LogInstance;
import cn.zclabs.panova.modules.system.api.message.SysMessageApi;
import cn.zclabs.panova.modules.system.api.message.dto.MessageSendCommandDTO;
import cn.zclabs.panova.modules.system.application.service.SysMessageSceneService;
import cn.zclabs.panova.modules.system.domain.model.MessageSceneRuntime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证异常与不可信 traceId 告警的独立开关、冷却计数和发送失败处理
 * Redis 计数使用内存实现模拟
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-31
 */
class SysAlarmHookTest {

    /**
     * 首次发生时间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-31
     */
    private static final Instant T0 = Instant.parse("2026-10-26T01:00:00Z");

    /**
     * 各指纹的计数 Hash，模拟 Redis 中的键
     */
    private final Map<String, Map<String, Long>> hashes = new HashMap<>();

    /**
     * Redis 客户端
     */
    private final RedisClient redisClient = mock(RedisClient.class);

    /**
     * 场景配置
     */
    private final SysMessageSceneService sceneService = mock(SysMessageSceneService.class);

    /**
     * 消息发送
     */
    private final SysMessageApi messageApi = mock(SysMessageApi.class);

    /**
     * 被测告警
     */
    private final SysAlarmHook hook = new SysAlarmHook(redisClient, sceneService, messageApi);

    @BeforeEach
    void setUp() {
        when(sceneService.getRuntimeScene("system.exception.alarm")).thenReturn(new MessageSceneRuntime(true, List.of()));
        when(sceneService.getRuntimeScene("system.trace.untrusted")).thenReturn(new MessageSceneRuntime(true, List.of()));
        when(redisClient.incrementWithCooldown(anyString(), any(Instant.class), any(Duration.class), any(Duration.class)))
            .thenAnswer(invocation -> throttle(invocation.getArgument(0), invocation.getArgument(1),
                invocation.getArgument(2)));
    }

    @Test
    void firstOccurrenceSendsImmediately() {
        hook.alarm(exceptionAlarm("fp-a", T0));

        MessageSendCommandDTO command = sentCommands(1).getFirst();
        assertEquals(1L, command.variables().get("occurrenceCount"));
        assertEquals(T0, command.variables().get("firstOccurredAt"));
        assertEquals(T0, command.variables().get("lastOccurredAt"));
        assertEquals("POST /sales/order/create", command.variables().get("requestPath"));
        assertEquals("fp-a", command.actionParams().get("fingerprint"));
        assertEquals("exception-alarm:fp-a:%d".formatted(T0.toEpochMilli()), command.bizKey());
    }

    @Test
    void occurrencesWithinCooldownAreMergedIntoNextAlarm() {
        Instant second = T0.plus(Duration.ofMinutes(5));
        Instant third = T0.plus(Duration.ofMinutes(10));
        Instant afterCooldown = T0.plus(SysAlarmHook.COOLDOWN);

        hook.alarm(exceptionAlarm("fp-a", T0));
        hook.alarm(exceptionAlarm("fp-a", second));
        hook.alarm(exceptionAlarm("fp-a", third));
        verify(messageApi, times(1)).send(any());

        hook.alarm(exceptionAlarm("fp-a", afterCooldown));

        MessageSendCommandDTO next = sentCommands(2).get(1);
        assertEquals(3L, next.variables().get("occurrenceCount"));
        assertEquals(second, next.variables().get("firstOccurredAt"));
        assertEquals(afterCooldown, next.variables().get("lastOccurredAt"));
    }

    @Test
    void differentFingerprintsAreCountedSeparately() {
        hook.alarm(exceptionAlarm("fp-a", T0));
        hook.alarm(exceptionAlarm("fp-b", T0.plusSeconds(1)));

        sentCommands(2);
    }

    @Test
    void untrustedTraceSourceIsMergedAcrossSourceAddresses() {
        Instant second = T0.plus(Duration.ofMinutes(1));
        Instant afterCooldown = T0.plus(SysAlarmHook.COOLDOWN);

        hook.alarm(traceSourceAlarm("203.0.113.25", "GET /sys/user/page", T0));
        hook.alarm(traceSourceAlarm("203.0.113.26", "GET /sys/user/page", second));
        hook.alarm(traceSourceAlarm("198.51.100.7", "POST /sys/role/add", second));
        hook.alarm(traceSourceAlarm("198.51.100.8", "GET /sys/dept/tree", afterCooldown));

        List<MessageSendCommandDTO> commands = sentCommands(2);
        MessageSendCommandDTO first = commands.getFirst();
        assertEquals("system.trace.untrusted", first.sceneCode());
        assertEquals("203.0.113.25", first.variables().get("remoteAddr"));
        assertEquals("GET /sys/user/page", first.variables().get("requestPath"));
        assertEquals(LogInstance.ID, first.variables().get("instanceId"));
        assertEquals(1L, first.variables().get("occurrenceCount"));
        assertFalse(first.variables().containsKey("traceIdPresent"));
        MessageSendCommandDTO merged = commands.get(1);
        assertEquals(3L, merged.variables().get("occurrenceCount"));
        assertEquals(second, merged.variables().get("firstOccurredAt"));
        assertEquals(afterCooldown, merged.variables().get("lastOccurredAt"));
        assertEquals("198.51.100.8", merged.variables().get("remoteAddr"));
        assertEquals("GET /sys/dept/tree", merged.variables().get("requestPath"));
        assertEquals(1, hashes.size());
    }

    @Test
    void exceptionAndTraceAlarmsUseSeparateKeysAndSwitches() {
        when(sceneService.getRuntimeScene("system.exception.alarm")).thenReturn(new MessageSceneRuntime(false, List.of()));

        hook.alarm(exceptionAlarm("10.0.0.12", T0));
        hook.alarm(traceSourceAlarm("10.0.0.12", "GET /sys/user/page", T0));

        assertEquals("system.trace.untrusted", sentCommands(1).getFirst().sceneCode());
        assertEquals(1, hashes.size());
    }

    @Test
    void disabledSceneSkipsCountingAndSending() {
        when(sceneService.getRuntimeScene("system.exception.alarm")).thenReturn(new MessageSceneRuntime(false, List.of()));

        hook.alarm(exceptionAlarm("fp-a", T0));

        verify(redisClient, never()).incrementWithCooldown(anyString(), any(), any(), any());
        verify(messageApi, never()).send(any());
    }

    @Test
    void sendFailureIsOnlyLogged() {
        doThrow(new IllegalStateException("database down")).when(messageApi).send(any());

        assertDoesNotThrow(() -> hook.alarm(exceptionAlarm("fp-a", T0)));
    }

    /**
     * 断言发送次数并取出全部发送命令
     *
     * @param times 预期发送次数
     * @return {@link List} 发送命令
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-31
     */
    private List<MessageSendCommandDTO> sentCommands(int times) {
        ArgumentCaptor<MessageSendCommandDTO> captor = ArgumentCaptor.forClass(MessageSendCommandDTO.class);
        verify(messageApi, times(times)).send(captor.capture());
        return captor.getAllValues();
    }

    /**
     * 按 {@code RedisClient#incrementWithCooldown} 的语义在内存中计数，不模拟键过期
     *
     * @param key      指纹键
     * @param now      本次时间
     * @param cooldown 冷却时间
     * @return {@link Optional} 冷却期内为空，否则为累计结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-31
     */
    private Optional<CooldownBatch> throttle(String key, Instant now, Duration cooldown) {
        Map<String, Long> hash = hashes.computeIfAbsent(key, ignored -> new HashMap<>());
        long time = now.toEpochMilli();
        long count = hash.merge("count", 1L, Long::sum);
        hash.putIfAbsent("first", time);
        Long sent = hash.get("sent");
        if (sent != null && time - sent < cooldown.toMillis()) {
            return Optional.empty();
        }
        long first = hash.remove("first");
        hash.put("sent", time);
        hash.put("count", 0L);
        return Optional.of(new CooldownBatch(count, Instant.ofEpochMilli(first)));
    }

    /**
     * 构造 traceId 来源不可信告警
     *
     * @param remoteAddr  来源地址
     * @param requestPath 请求方法与路径
     * @param occurredAt  发生时间
     * @return {@link UntrustedTraceSourceAlarm} 告警内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-31
     */
    private static UntrustedTraceSourceAlarm traceSourceAlarm(String remoteAddr, String requestPath, Instant occurredAt) {
        return new UntrustedTraceSourceAlarm(remoteAddr, requestPath, occurredAt);
    }

    /**
     * 构造未处理异常告警
     *
     * @param fingerprint 指纹
     * @param occurredAt  发生时间
     * @return {@link UnhandledExceptionAlarm} 告警内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-31
     */
    private static UnhandledExceptionAlarm exceptionAlarm(String fingerprint, Instant occurredAt) {
        return new UnhandledExceptionAlarm(fingerprint, IllegalStateException.class.getName(), "boom",
            "SalesOrderService.create:128", "POST /sales/order/create", "trace-1", occurredAt);
    }
}
