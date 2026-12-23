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

package cn.zclabs.panova.infrastructure.idempotent;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.HashUtils;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.web.HttpRequestUtils;
import cn.zclabs.panova.infrastructure.web.IpUtils;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.BooleanUtils;
import org.apache.commons.lang3.StringUtils;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.validation.BindingResult;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;

import java.io.InputStream;
import java.io.OutputStream;
import java.security.Principal;
import java.time.Duration;
import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * {@link Idempotent} 防重切面，通过 {@link RedisClient} 原子占位并通过 {@link RedisClient#deleteIfValueEquals} 释放
 * 键格式为 {@code panova:idempotent:{prefix?}:{subject}:{keyDigest}}（{@code prefix} 为空时省略该段），
 * 切面顺序排在分布式锁与事务切面之前
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
@Order(Ordered.LOWEST_PRECEDENCE - 2)
public class IdempotentAspect {

    /**
     * 前端按需携带的幂等请求头名
     */
    public static final String HEADER_NAME = "X-Idempotency-Key";

    /**
     * 防重 Redis 键的固定前缀
     */
    private static final String KEY_PREFIX = "panova:idempotent:";

    /**
     * 未登录请求的防重用户段占位标识
     */
    private static final String ANONYMOUS_SUBJECT = "anon";

    private final RedisClient redisClient;

    /**
     * 拦截标注 {@link Idempotent} 的方法，在防重窗口内拒绝重复提交，方法抛异常时按配置原子释放防重键
     *
     * @param joinPoint  切入点
     * @param idempotent 防重注解
     * @return {@link Object} 目标方法返回值
     * @throws Throwable 目标方法执行异常或重复提交业务异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Around("@annotation(idempotent)")
    public Object around(ProceedingJoinPoint joinPoint, Idempotent idempotent) throws Throwable {
        // 1. 校验防重窗口，生成防重键和本次请求的持有标识
        long timeoutSeconds = idempotent.timeoutSeconds();
        if (timeoutSeconds < 1L) {
            throw new IllegalStateException("防重窗口时间必须至少为 1 秒");
        }
        String redisKey = buildRedisKey(joinPoint, idempotent);
        String requestToken = UuidUtils.compactUuid();

        // 2. 通过 SET NX PX 原子占位，失败说明短时间内已有相同请求被受理
        Boolean acquired = redisClient.setIfAbsent(redisKey, requestToken, Duration.ofSeconds(timeoutSeconds));
        if (BooleanUtils.isNotTrue(acquired)) {
            log.warn("拦截重复提交请求: key={}, timeoutSeconds={}", redisKey, timeoutSeconds);
            throw BizException.i18n(ResultCode.REPEAT_SUBMIT, idempotent.message());
        }

        // 3. 执行目标方法；正常返回保留防重标记至过期，抛异常且允许释放时通过 Lua 脚本按持有标识原子删除
        try {
            return joinPoint.proceed();
        } catch (Throwable ex) {
            if (idempotent.unlockOnException()) {
                releaseQuietly(redisKey, requestToken);
            }
            throw ex;
        }
    }

    /**
     * 组装防重键 {@code panova:idempotent:{prefix?}:{subject}:{keyDigest}}，{@code prefix} 为空时省略该分段
     *
     * @param joinPoint  切入点
     * @param idempotent 防重注解
     * @return {@link String} Redis 防重键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private String buildRedisKey(ProceedingJoinPoint joinPoint, Idempotent idempotent) {
        String businessPrefix = StringUtils.strip(StringUtils.trimToEmpty(idempotent.prefix()), Chars.COLON);
        String subject = currentSubject();
        String methodId = buildMethodId(joinPoint);
        String fingerprint = buildFingerprint(methodId, joinPoint.getArgs(), idempotent.mode());
        String keyDigest = HashUtils.sha256Hex(fingerprint);
        if (StringUtils.isEmpty(businessPrefix)) {
            return KEY_PREFIX + subject + Chars.COLON + keyDigest;
        }
        return KEY_PREFIX + businessPrefix + Chars.COLON + subject + Chars.COLON + keyDigest;
    }

    /**
     * 提取当前调用主体标识，已登录按用户 ID 与工作区范围拼接，未登录按客户端 IP 哈希分段隔离防重，无请求 IP 时退回 {@code anon}
     *
     * @return {@link String} 主体标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static String currentSubject() {
        UserContext context = UserContextHolder.peek();
        if (context == null || context.userId() == null) {
            String clientIp = IpUtils.getClientIp();
            if (StringUtils.isBlank(clientIp)) {
                return ANONYMOUS_SUBJECT;
            }
            return ANONYMOUS_SUBJECT + Chars.COLON + HashUtils.sha256Hex(clientIp).substring(0, 16);
        }
        Long tenantId = context.session() == null ? null : context.session().tenantId();
        return context.userId() + Chars.COLON + UserContext.Session.scope(tenantId, Chars.COLON);
    }

    /**
     * 构造目标方法稳定标识，包含参数类型列表以区分同名重载方法
     *
     * @param joinPoint 切入点
     * @return {@link String} 类名、方法名与参数类型签名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static String buildMethodId(ProceedingJoinPoint joinPoint) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Class<?>[] parameterTypes = signature.getParameterTypes();
        String parameterSignature = parameterTypes == null
            ? Chars.EMPTY
            : Arrays.stream(parameterTypes)
            .map(type -> type == null ? "null" : type.getName())
            .collect(Collectors.joining(Chars.COMMA));
        return "%s#%s(%s)".formatted(signature.getDeclaringTypeName(), signature.getName(), parameterSignature);
    }

    /**
     * 按模式生成待摘要原文：{@link IdempotentMode#TOKEN} 模式优先读取 {@code X-Idempotency-Key}，未携带时回退至参数摘要
     *
     * @param methodId 方法标识
     * @param args     方法入参
     * @param mode     防重模式
     * @return {@link String} 待摘要原文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static String buildFingerprint(String methodId, Object[] args, IdempotentMode mode) {
        if (mode == IdempotentMode.TOKEN) {
            String headerToken = readIdempotencyHeader();
            if (StringUtils.isNotBlank(headerToken)) {
                return methodId + Chars.PIPE + "token:" + headerToken;
            }
        }
        return methodId + Chars.PIPE + "params:" + serializeArgs(args);
    }

    /**
     * 读取当前 HTTP 请求的幂等请求头
     *
     * @return {@link String} 去掉首尾空白后的请求头值，无请求或为空白时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static String readIdempotencyHeader() {
        HttpServletRequest request = HttpRequestUtils.currentRequest();
        if (request == null) {
            return null;
        }
        return StringUtils.trimToNull(request.getHeader(HEADER_NAME));
    }

    /**
     * 序列化可参与防重摘要的方法参数，跳过容器流与框架绑定对象
     *
     * @param args 方法入参数组
     * @return {@link String} 稳定参数文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static String serializeArgs(Object[] args) {
        if (args == null || args.length == 0) {
            return "[]";
        }
        return Arrays.stream(args)
            .filter(arg -> !isSkippedArg(arg))
            .map(IdempotentAspect::serializeSingleArg)
            .collect(Collectors.joining(Chars.COMMA, "[", "]"));
    }

    /**
     * 按字段名递归排序序列化单个入参，避免 Map 键序差异或默认 {@code toString()} 实例哈希干扰防重摘要
     *
     * @param arg 单个方法入参
     * @return {@link String} 确定性的参数序列化文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static String serializeSingleArg(Object arg) {
        if (arg == null) {
            return "null";
        }
        JsonNode tree = JsonUtils.convertValue(arg, JsonNode.class);
        if (tree != null) {
            try {
                return JsonUtils.toSortedJson(tree);
            } catch (JacksonException ex) {
                log.warn("防重参数排序序列化失败，降级为类型标记: type={}", arg.getClass().getName(), ex);
            }
        } else {
            log.warn("防重参数无法转换为 JSON 树，降级为类型标记: type={}", arg.getClass().getName());
        }
        return "\"<unserializable:" + arg.getClass().getName() + ">\"";
    }

    /**
     * 判断参数是否为不可序列化或与业务内容无关的容器对象
     *
     * @param arg 参数值
     * @return {@code boolean} 需要跳过时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static boolean isSkippedArg(Object arg) {
        return arg instanceof ServletRequest
            || arg instanceof ServletResponse
            || arg instanceof HttpSession
            || arg instanceof Principal
            || arg instanceof MultipartFile
            || arg instanceof MultipartFile[]
            || arg instanceof InputStream
            || arg instanceof OutputStream
            || arg instanceof BindingResult;
    }

    /**
     * 原子释放防重键，释放异常仅记录日志以免掩盖原始业务异常
     *
     * @param redisKey     防重键
     * @param requestToken 当前请求持有标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private void releaseQuietly(String redisKey, String requestToken) {
        try {
            redisClient.deleteIfValueEquals(redisKey, requestToken);
        } catch (RuntimeException ex) {
            log.warn("异常后释放防重键失败: key={}", redisKey, ex);
        }
    }
}
