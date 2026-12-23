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

package cn.zclabs.panova.plugins.job.scheduler.bridge.controller;

import cn.zclabs.panova.infrastructure.log.capture.ApiLogMode;
import cn.zclabs.panova.infrastructure.log.capture.ApiLog;
import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.context.BackgroundIdentity;
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.modules.system.api.message.SysMessageApi;
import cn.zclabs.panova.modules.system.api.message.dto.MessageSendCommandDTO;
import cn.zclabs.panova.plugins.job.scheduler.bridge.client.JobBridgeClient;
import cn.zclabs.panova.plugins.job.scheduler.bridge.config.JobBridgeProperties;
import cn.zclabs.panova.plugins.job.scheduler.bridge.dto.JobAlarmDispatchDTO;
import cn.zclabs.panova.plugins.job.scheduler.bridge.spi.JobMessageSceneProvider;
import io.swagger.v3.oas.annotations.Hidden;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseBody;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 接收独立调度端 {@code panova-job-server} 任务失败告警回调，校验内网密钥后交由平台消息中心发送邮件告警
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-26
 */
@Slf4j
@Hidden
@ResponseBody
@ApiLog(ApiLogMode.NO_BODY)
@RequiredArgsConstructor
public class JobAlarmBridgeController {

    /**
     * 后台执行身份名称
     */
    private static final String JOB_NAME = "job-alarm";

    /**
     * 桥接插件配置属性
     */
    private final JobBridgeProperties properties;

    /**
     * 平台消息发送入口
     */
    private final ObjectProvider<SysMessageApi> sysMessageApiProvider;

    /**
     * 受理调度端失败告警并投递至消息中心
     *
     * @param token   内网共享鉴权令牌
     * @param payload 告警变量与收件人载荷
     * @return {@link ResponseEntity} 受理结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-26
     */
    @PostMapping("/internal/job-bridge/alarm")
    public ResponseEntity<R<Void>> alarm(
        @RequestHeader(value = JobBridgeClient.INTERNAL_TOKEN_HEADER, required = false) String token,
        @RequestBody(required = false) JobAlarmDispatchDTO payload) {
        // 1. 常量时间校验内网共享密钥，并提取去重后的有效告警邮箱
        if (!constantTimeEquals(token, properties.getInternalToken())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(R.fail(ResultCode.UNAUTHORIZED, I18nUtils.getMessage(ResultCode.UNAUTHORIZED.getMessageKey())));
        }
        if (payload == null || ObjectUtils.isEmpty(payload.alarmEmails())) {
            return ResponseEntity.ok(R.ok());
        }
        Set<String> emails = new LinkedHashSet<>();
        for (String email : payload.alarmEmails()) {
            if (StringUtils.isNotBlank(email)) {
                emails.add(email.trim());
            }
        }
        if (emails.isEmpty()) {
            return ResponseEntity.ok(R.ok());
        }

        // 2. 组装任务失败告警场景变量与收件人，以平台后台任务身份提交消息中心发送
        SysMessageApi sysMessageApi = sysMessageApiProvider.getIfAvailable();
        if (sysMessageApi == null) {
            throw BizException.of(ResultCode.SERVICE_UNAVAILABLE);
        }

        MessageSendCommandDTO command = MessageSendCommandDTO.of(JobMessageSceneProvider.TASK_FAILED)
            .bizKey("job-alarm:%d".formatted(payload.executionId()))
            .variable("executorName", StringUtils.abbreviate(
                StringUtils.defaultIfBlank(payload.executorName(), Chars.PLACEHOLDER),
                JobMessageSceneProvider.EXECUTOR_NAME_MAX_LENGTH))
            .variable("taskId", String.valueOf(payload.taskId()))
            .variable("taskDesc", StringUtils.abbreviate(
                StringUtils.defaultIfBlank(payload.taskDesc(), Chars.PLACEHOLDER),
                JobMessageSceneProvider.TASK_DESC_MAX_LENGTH))
            .variable("executionId", String.valueOf(payload.executionId()))
            .variable("alarmContent", StringUtils.abbreviate(
                StringUtils.defaultIfBlank(payload.alarmContent(), Chars.PLACEHOLDER),
                JobMessageSceneProvider.ALARM_CONTENT_MAX_LENGTH));
        emails.forEach(email -> command.receiver(MessageChannel.EMAIL, email, null));

        BackgroundIdentity.callAsPlatform(JOB_NAME, () -> sysMessageApi.send(command));
        log.debug("已受理调度任务失败告警并交由消息中心发送, logId={}, receiverCount={}", payload.executionId(), emails.size());
        return ResponseEntity.ok(R.ok());
    }

    /**
     * 常量时间比对内部共享密钥，任一为空白均返回 {@code false}
     *
     * @param provided 请求头传入令牌
     * @param expected 配置的预期令牌
     * @return {@code boolean} 两端均非空白且逐字节一致时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-26
     */
    private static boolean constantTimeEquals(String provided, String expected) {
        if (StringUtils.isBlank(provided) || StringUtils.isBlank(expected)) {
            return false;
        }
        return MessageDigest.isEqual(
            provided.getBytes(StandardCharsets.UTF_8),
            expected.getBytes(StandardCharsets.UTF_8));
    }
}
