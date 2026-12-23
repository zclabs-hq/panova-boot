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

import cn.zclabs.panova.common.context.BackgroundIdentity;
import cn.zclabs.panova.infrastructure.alarm.UnhandledExceptionAlarm;
import cn.zclabs.panova.infrastructure.alarm.UnhandledExceptionAlarmHook;
import cn.zclabs.panova.infrastructure.alarm.UntrustedTraceSourceAlarm;
import cn.zclabs.panova.infrastructure.alarm.UntrustedTraceSourceAlarmHook;
import cn.zclabs.panova.infrastructure.cache.CooldownBatch;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.log.LogInstance;
import cn.zclabs.panova.modules.system.api.message.SysMessageApi;
import cn.zclabs.panova.modules.system.api.message.dto.MessageSendCommandDTO;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import cn.zclabs.panova.modules.system.application.service.SysMessageSceneService;
import cn.zclabs.panova.modules.system.infrastructure.message.scene.SysAlarmMessageSceneProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.function.Function;

import static cn.zclabs.panova.modules.system.infrastructure.message.scene.SysAlarmMessageSceneProvider.abbreviateVariable;

/**
 * 在平台异步发送运行告警，Redis 按键合并 30 分钟内的次数，闲置 24 小时后丢弃累计值
 * 未知异常按指纹区分，traceId 来源告警共用一个键，发送失败仅记录日志
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-30
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SysAlarmHook implements UnhandledExceptionAlarmHook, UntrustedTraceSourceAlarmHook {

    /**
     * 同一个键两次通知的最小间隔
     */
    public static final Duration COOLDOWN = Duration.ofMinutes(30);

    /**
     * 计数键在最后一次发生后的保留时长，超过后累计次数随键过期
     */
    private static final Duration RETENTION = Duration.ofHours(24);

    /**
     * 未知异常的计数键，参数为问题指纹
     */
    private static final String EXCEPTION_KEY_TEMPLATE = "panova:alarm:exception:%s";

    /**
     * traceId 来源不可信的计数键；全系统一个，经过反向代理时来源地址是用户 IP，按地址区分会在密钥配错时每个用户各发一条
     */
    private static final String TRACE_KEY = "panova:alarm:trace-untrusted";

    /**
     * 任务名称，写入执行上下文和日志
     */
    private static final String JOB_NAME = "system-alarm";

    private final RedisClient redisClient;

    private final SysMessageSceneService sysMessageSceneService;

    private final SysMessageApi sysMessageApi;

    /**
     * 未知异常告警，按问题指纹合并
     *
     * @param alarm 告警内容，已在请求线程中取值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-30
     */
    @Async
    @Override
    public void alarm(UnhandledExceptionAlarm alarm) {
        String fingerprint = alarm.fingerprint();
        sendWithCooldown(SysAlarmMessageSceneProvider.EXCEPTION_ALARM, EXCEPTION_KEY_TEMPLATE.formatted(fingerprint),
            alarm.occurredAt(), batch -> MessageSendCommandDTO.of(SysAlarmMessageSceneProvider.EXCEPTION_ALARM)
                .bizKey("exception-alarm:%s:%d".formatted(fingerprint, alarm.occurredAt().toEpochMilli()))
                .variable("exceptionClass",
                    abbreviateVariable(alarm.exceptionClass(), SysAlarmMessageSceneProvider.EXCEPTION_CLASS_MAX_LENGTH))
                .variable("exceptionMessage",
                    abbreviateVariable(alarm.message(), SysAlarmMessageSceneProvider.EXCEPTION_MESSAGE_MAX_LENGTH))
                .variable("location", abbreviateVariable(alarm.location(), SysAlarmMessageSceneProvider.LOCATION_MAX_LENGTH))
                .variable("requestPath",
                    abbreviateVariable(alarm.requestPath(), SysAlarmMessageSceneProvider.REQUEST_PATH_MAX_LENGTH))
                .variable("instanceId", abbreviateVariable(LogInstance.ID, SysAlarmMessageSceneProvider.INSTANCE_ID_MAX_LENGTH))
                .variable("occurrenceCount", batch.count())
                .variable("firstOccurredAt", batch.firstAt())
                .variable("lastOccurredAt", alarm.occurredAt())
                .variable("traceId", abbreviateVariable(alarm.traceId(), SysAlarmMessageSceneProvider.TRACE_ID_MAX_LENGTH))
                .variable("fingerprint", fingerprint)
                .actionParam("fingerprint", fingerprint));
    }

    /**
     * traceId 来源不可信告警，全系统合并，通知带最近一次的来源地址和接口
     *
     * @param alarm 告警内容，已在请求线程中取值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-30
     */
    @Async
    @Override
    public void alarm(UntrustedTraceSourceAlarm alarm) {
        sendWithCooldown(SysAlarmMessageSceneProvider.TRACE_UNTRUSTED, TRACE_KEY, alarm.occurredAt(),
            batch -> MessageSendCommandDTO.of(SysAlarmMessageSceneProvider.TRACE_UNTRUSTED)
                .bizKey("trace-untrusted:%d".formatted(alarm.occurredAt().toEpochMilli()))
                .variable("remoteAddr",
                    abbreviateVariable(alarm.remoteAddr(), SysAlarmMessageSceneProvider.REMOTE_ADDR_MAX_LENGTH))
                .variable("requestPath",
                    abbreviateVariable(alarm.requestPath(), SysAlarmMessageSceneProvider.REQUEST_PATH_MAX_LENGTH))
                .variable("instanceId", abbreviateVariable(LogInstance.ID, SysAlarmMessageSceneProvider.INSTANCE_ID_MAX_LENGTH))
                .variable("occurrenceCount", batch.count())
                .variable("firstOccurredAt", batch.firstAt())
                .variable("lastOccurredAt", alarm.occurredAt()));
    }

    /**
     * 场景启用且不在冷却期时登记一条告警消息；任何失败都只打日志，不影响原请求
     *
     * @param scene      告警场景
     * @param key        计数键
     * @param occurredAt 发生时间，多实例间的时钟偏差只影响冷却边界
     * @param command    按累计结果组装发送命令
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-30
     */
    private void sendWithCooldown(MessageSceneDefinition scene, String key, Instant occurredAt,
                                  Function<CooldownBatch, MessageSendCommandDTO> command) {
        try {
            BackgroundIdentity.runAsPlatform(JOB_NAME, () -> {
                // 1. 场景停用就是关闭告警，不计数也不登记，避免在发送记录里留下“场景已停用”的失败消息
                if (!sysMessageSceneService.getRuntimeScene(scene.code()).enabled()) {
                    return;
                }

                // 2. 冷却期内只累计次数
                Optional<CooldownBatch> released = redisClient.incrementWithCooldown(key, occurredAt, COOLDOWN, RETENTION);

                // 3. 放行时登记消息，以本次发生时间作业务键
                released.ifPresent(batch -> sysMessageApi.send(command.apply(batch)));
            });
        } catch (RuntimeException ex) {
            log.warn("告警发送失败: scene={}, key={}, errorType={}", scene.code(), key, ex.getClass().getSimpleName(), ex);
        }
    }

}
