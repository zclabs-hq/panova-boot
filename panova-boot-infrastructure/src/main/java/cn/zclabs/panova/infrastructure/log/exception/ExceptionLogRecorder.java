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

package cn.zclabs.panova.infrastructure.log.exception;

import cn.zclabs.panova.common.context.ThreadContext;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.Utf8Utils;
import cn.zclabs.panova.infrastructure.alarm.UnhandledExceptionAlarm;
import cn.zclabs.panova.infrastructure.alarm.UnhandledExceptionAlarmHook;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.LogDispatcher;
import cn.zclabs.panova.infrastructure.log.LogInstance;
import cn.zclabs.panova.infrastructure.log.LogProperties;
import cn.zclabs.panova.infrastructure.web.HttpRequestUtils;
import cn.zclabs.panova.infrastructure.web.IpUtils;
import cn.zclabs.panova.plugins.log.storage.api.dto.ExceptionLogEventDTO;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogHeaderDTO;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.MessageSource;
import org.springframework.context.NoSuchMessageException;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * 对异常分类、脱敏并截断后写入日志缓冲，未处理的 500 异常另行告警
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ExceptionLogRecorder {

    private final LogDispatcher logDispatcher;

    private final LogProperties properties;

    private final ObjectProvider<UnhandledExceptionAlarmHook> unhandledExceptionAlarmHookProvider;

    private final MessageSource messageSource;

    /**
     * 记录入站请求处理中捕获的异常
     *
     * @param ex 异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    public void record(Throwable ex) {
        captureAndEnqueue(ex, null, false);
    }

    /**
     * 记录未处理、最终返回 500 的请求异常，并交给告警；只由全局异常处理的通用分支调用
     *
     * @param ex 异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    public void recordUnhandled(Throwable ex) {
        captureAndEnqueue(ex, null, true);
    }

    /**
     * 记录出站调用异常，依赖故障的指纹会带上对端
     *
     * @param ex   异常
     * @param peer 对端
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    public void recordOutbound(Throwable ex, String peer) {
        captureAndEnqueue(ex, peer, false);
    }

    /**
     * 分类并投递异常日志，记录失败只打错误日志，不影响原业务异常的处理
     *
     * @param ex        异常
     * @param peer      对端，可空
     * @param unhandled 是否为未处理的 500 异常，是时交给告警
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    private void captureAndEnqueue(Throwable ex, String peer, boolean unhandled) {
        try {
            // 1. 不在采集范围内、也不需要告警的类型直接跳过，不再打印堆栈
            ExceptionClassifier.Classification classification = ExceptionClassifier.classify(ex, peer);
            LogProperties.ExceptionCapture config = properties.getCapture().getException();
            boolean captured = config.getIncludeTypes().contains(classification.type());
            if (!captured && !unhandled) {
                return;
            }

            // 2. 未处理异常先交给告警，告警不受采集类型影响；业务异常按简体中文翻译，空白消息回退为异常类简名与发生位置
            String message = ExceptionSanitizer.sanitizeMessage(messageOf(ex, classification), config.getMessageMaxBytes());
            ThreadContext threadContext = ThreadContext.capture();
            LogHeaderDTO header = LogHeaderDTO.capture(threadContext, Instant.now(), IpUtils.getClientIp());
            if (unhandled) {
                notifyAlarm(classification, message, header);
            }
            if (!captured) {
                return;
            }

            // 3. 堆栈先脱敏再截断，上下文补充定位信息
            ExceptionSanitizer.SanitizedStackTrace stackTrace = ExceptionSanitizer.sanitizeStackTrace(ex, config.getStackMaxBytes());
            Map<String, Object> context = LogHeaderDTO.commonContext(threadContext, LogInstance.ID);
            context.put("location", classification.location());
            context.put("stack_truncated", stackTrace.truncated());
            context.put("fingerprint_input", classification.fingerprintInput());
            if (peer != null) {
                context.put("peer", peer);
            }
            if (ex instanceof BizException bizException) {
                context.put("message_key", effectiveMessageKey(bizException));
                Object[] messageArgs = bizException.getMessageArgs();
                if (messageArgs.length > 0) {
                    context.put("message_args", sanitizeMessageArgs(messageArgs, config.getMessageMaxBytes()));
                }
            }

            // 4. 投递到日志缓冲
            logDispatcher.dispatchException(ExceptionLogEventDTO.builder()
                .header(header)
                .module(classification.module())
                .exceptionType(classification.type())
                .errorCode(classification.errorCode())
                .exceptionClass(classification.exceptionClass())
                .rootClass(classification.rootClass())
                .message(message)
                .stackTrace(stackTrace.text())
                .fingerprint(classification.fingerprint())
                .context(context)
                .build());
        } catch (RuntimeException error) {
            log.error("异常日志记录失败", error);
        }
    }

    /**
     * 在请求线程中组装告警内容后交给告警回调；告警失败只打日志，不影响异常日志和原请求的响应
     *
     * @param classification 分类结果
     * @param message        脱敏、截断后的异常消息
     * @param header         日志头
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    private void notifyAlarm(ExceptionClassifier.Classification classification, String message, LogHeaderDTO header) {
        UnhandledExceptionAlarmHook hook = unhandledExceptionAlarmHookProvider.getIfAvailable();
        if (hook == null) {
            return;
        }

        try {
            // 在当前请求线程取得路径，告警实现无需再读取请求上下文
            HttpServletRequest request = HttpRequestUtils.currentRequest();
            String requestPath = request == null ? null
                : "%s %s".formatted(request.getMethod(), request.getRequestURI());

            hook.alarm(UnhandledExceptionAlarm.builder()
                .fingerprint(classification.fingerprint())
                .exceptionClass(classification.exceptionClass())
                .message(message)
                .location(classification.location())
                .requestPath(requestPath)
                .traceId(header.traceId())
                .occurredAt(header.occurredAt())
                .build());
        } catch (RuntimeException error) {
            // 告警失败不影响原请求和异常日志的处理
            log.warn("未处理异常告警提交失败: fingerprint={}, errorType={}",
                classification.fingerprint(), error.getClass().getSimpleName(), error);
        }
    }

    /**
     * 读取异常日志使用的原始消息；业务异常按固定简体中文翻译，缺失词条时回退为消息键及参数，空白消息回退为异常类简名与发生位置
     *
     * @param ex             异常
     * @param classification 异常分类与位置结果
     * @return {@link String} 可写入日志的消息原文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private String messageOf(Throwable ex, ExceptionClassifier.Classification classification) {
        if (ex instanceof BizException bizException) {
            String key = effectiveMessageKey(bizException);
            try {
                String translated = messageSource.getMessage(key, bizException.getMessageArgs(), I18nUtils.LOG_LOCALE);
                if (StringUtils.isNotBlank(translated)) {
                    return translated;
                }
            } catch (NoSuchMessageException | IllegalArgumentException exTranslation) {
                log.warn("异常日志消息的国际化键不存在或格式无效，按原始消息记录: messageKey={}", key, exTranslation);
            }
        }
        String rawMessage = ex.getMessage();
        return StringUtils.isNotBlank(rawMessage) ? rawMessage : fallbackMessage(ex, classification);
    }

    /**
     * 异常本身缺少可读消息时，用异常类简名和首个应用栈帧位置拼出回退说明
     *
     * @param ex             异常
     * @param classification 异常分类与位置结果
     * @return {@link String} 异常类简名及可选的发生位置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static String fallbackMessage(Throwable ex, ExceptionClassifier.Classification classification) {
        String simpleName = StringUtils.defaultIfBlank(ex.getClass().getSimpleName(), classification.exceptionClass());
        return classification.location().equals(classification.exceptionClass())
            ? simpleName
            : "%s (%s)".formatted(simpleName, classification.location());
    }

    /**
     * 提取业务异常生效的消息键，未自定义时沿用结果码默认键
     *
     * @param bizException 业务异常
     * @return {@link String} 消息键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static String effectiveMessageKey(BizException bizException) {
        return StringUtils.defaultIfBlank(bizException.getMessageKey(), bizException.getResultCode().getMessageKey());
    }

    /**
     * 将业务异常格式化参数逐个转为字符串并脱敏、按字节上限截断，保留空参数占位
     *
     * @param args     原始消息参数
     * @param maxBytes 单项字节上限
     * @return {@link List} 脱敏后的参数文本列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static List<String> sanitizeMessageArgs(Object[] args, int maxBytes) {
        return Arrays.stream(args)
            .map(arg -> arg == null ? null : Utf8Utils.truncate(ExceptionSanitizer.redact(String.valueOf(arg)), maxBytes))
            .toList();
    }
}
