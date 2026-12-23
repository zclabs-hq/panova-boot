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

package cn.zclabs.panova.infrastructure.job;

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.job.protocol.*;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * 主应用的内网任务执行接口，兼容 XXL-JOB 3.5.0 的 {@code ExecutorBiz} HTTP JSON 协议
 * <p>
 * 暴露 {@code /internal/job-executor/{beat,idleBeat,trigger,kill,log}}，强制常量时间校验
 * {@code XXL-JOB-ACCESS-TOKEN} 与 {@code XXL-JOB-APPNAME}，仅支持 BEAN 模式
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
@Slf4j
@Hidden
@RestController
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "panova.job.executor", name = "enabled", havingValue = "true")
public class PanovaJobExecutorController {

    private final JobExecutorProperties properties;

    private final PanovaJobExecutorEngine executorEngine;

    /**
     * 受理调度中心下发的执行器协议请求并按动作名路由处理
     *
     * @param request     当前 HTTP 请求，用于校验请求方法
     * @param action      协议动作段（beat / idleBeat / trigger / kill / log）
     * @param accessToken 调度中心传递的通信令牌
     * @param appName     调度中心传递的执行器应用标识
     * @param requestBody 原始 JSON 请求体
     * @return {@link ResponseEntity} HTTP 200 及 XXL-JOB 3.5.0 格式的 JSON 响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @RequestMapping("/internal/job-executor/{action}")
    public ResponseEntity<String> handle(HttpServletRequest request,
                                         @PathVariable("action") String action,
                                         @RequestHeader(value = JobProtocolHeaders.ACCESS_TOKEN, required = false) String accessToken,
                                         @RequestHeader(value = JobProtocolHeaders.APP_NAME, required = false) String appName,
                                         @RequestBody(required = false) String requestBody) {
        if (!"POST".equalsIgnoreCase(request.getMethod())) {
            return jsonResponse(JobProtocolResponse.fail(I18nUtils.getMessage("job.executor.method-invalid")));
        }
        if (StringUtils.isBlank(action)) {
            return jsonResponse(JobProtocolResponse.fail(I18nUtils.getMessage("job.executor.action-required")));
        }
        if (StringUtils.isBlank(accessToken) || StringUtils.isBlank(appName)) {
            return jsonResponse(JobProtocolResponse.fail(I18nUtils.getMessage("job.executor.auth-required")));
        }
        if (!constantTimeEquals(accessToken, properties.getAccessToken())
            || !constantTimeEquals(appName, properties.getAppName())) {
            return jsonResponse(JobProtocolResponse.fail(I18nUtils.getMessage("job.executor.auth-invalid")));
        }

        JobProtocolResponse<?> response = dispatch(action, requestBody);
        return jsonResponse(response);
    }

    /**
     * 处理协议入口未单独捕获的异常，保持协议约定返回 HTTP 200 与失败原因
     *
     * @param ex 异常对象
     * @return {@link ResponseEntity} 协议失败响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<String> handleException(Exception ex) {
        if (ex instanceof BizException business) {
            return jsonResponse(JobProtocolResponse.fail(I18nUtils.getMessage("job.executor.invoke-failed",
                I18nUtils.getMessage(business))));
        }
        log.error("执行器调用失败", ex);
        return jsonResponse(JobProtocolResponse.fail(I18nUtils.getMessage("common.internal-error")));
    }

    /**
     * 解析 JSON 请求体并派发到执行引擎对应动作
     *
     * @param action      协议动作段
     * @param requestBody 原始 JSON 文本
     * @return {@link JobProtocolResponse} 协议响应模型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    private JobProtocolResponse<?> dispatch(String action, String requestBody) {
        return switch (action) {
            case "beat" -> JobProtocolResponse.success();
            case "idleBeat" -> {
                JobIdleBeatPayload payload = JobProtocolCodec.fromJson(requestBody, JobIdleBeatPayload.class);
                yield payload == null
                    ? JobProtocolResponse.fail(I18nUtils.getMessage("job.executor.idle-request-invalid"))
                    : executorEngine.idleBeat(payload.jobId());
            }
            case "trigger" -> {
                JobTriggerPayload payload = JobProtocolCodec.fromJson(requestBody, JobTriggerPayload.class);
                yield payload == null
                    ? JobProtocolResponse.fail(I18nUtils.getMessage("job.executor.trigger-request-invalid"))
                    : executorEngine.trigger(payload);
            }
            case "kill" -> {
                JobKillPayload payload = JobProtocolCodec.fromJson(requestBody, JobKillPayload.class);
                yield payload == null
                    ? JobProtocolResponse.fail(I18nUtils.getMessage("job.executor.kill-request-invalid"))
                    : executorEngine.kill(payload.jobId());
            }
            case "log" -> {
                JobLogQueryPayload payload = JobProtocolCodec.fromJson(requestBody, JobLogQueryPayload.class);
                yield payload == null
                    ? JobProtocolResponse.fail(I18nUtils.getMessage("job.executor.log-request-invalid"))
                    : executorEngine.readLog(payload);
            }
            default -> JobProtocolResponse.fail(I18nUtils.getMessage("job.executor.action-unsupported", action));
        };
    }

    /**
     * 以独立 Jackson 实例写出标准协议 JSON，不受 Web 全局响应修饰规则影响
     *
     * @param response 协议响应对象
     * @return {@link ResponseEntity} HTTP 200 JSON 响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private static ResponseEntity<String> jsonResponse(JobProtocolResponse<?> response) {
        String fallback = "{\"code\":500,\"msg\":%s,\"data\":null}".formatted(
            JobProtocolCodec.toJson(I18nUtils.getMessage("job.executor.serialize-failed")));
        String body = JobProtocolCodec.toJson(response, fallback);
        return ResponseEntity.ok()
            .contentType(MediaType.APPLICATION_JSON)
            .body(body);
    }

    /**
     * 使用常量时间比对通信令牌与标识，避免时序侧信道泄露
     *
     * @param provided 请求头传入值
     * @param expected 配置的预期值
     * @return {@code boolean} 均非空白且逐字节一致时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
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
