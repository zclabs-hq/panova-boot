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

package cn.zclabs.panova.infrastructure.log.capture;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.util.Utf8Utils;
import cn.zclabs.panova.infrastructure.log.LogProperties;
import cn.zclabs.panova.infrastructure.log.capture.ApiCaptureConstants.Key;
import cn.zclabs.panova.infrastructure.log.capture.ApiCaptureConstants.Marker;
import cn.zclabs.panova.infrastructure.log.capture.ApiCaptureConstants.Meta;
import cn.zclabs.panova.infrastructure.log.capture.ApiCaptureConstants.Reason;
import cn.zclabs.panova.infrastructure.sensitive.SensitiveSerializerModifier;
import cn.zclabs.panova.infrastructure.sensitive.UnmaskAuthorizer;
import cn.zclabs.panova.infrastructure.web.TraceHeaders;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.core.*;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URLDecoder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Function;

/**
 * 采集并脱敏接口日志的正文、请求头和查询参数，正文按类型白名单和字节上限保存
 * 入站读取控制器对象，出站只解析完整 JSON；日志 JSON 转换器始终遮罩 {@code @Sensitive} 字段并省略文件和二进制内容
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-03
 */
@Slf4j
@Component
public class ApiPayloadCapturer {

    /**
     * JSON 读写时允许的最大嵌套层数，只约束转换器读写的结构，不限制对象 getter 内部的逻辑和递归
     */
    static final int MAX_NESTING_DEPTH = 64;

    /**
     * 结构化 JSON 媒体类型后缀，如 {@code application/problem+json}
     *
     * @since 1.0.0 - 2026-05-03
     */
    private static final String JSON_SUFFIX = "+json";

    /**
     * 预签名 URL 的签名参数，字符串中出现时整段替换为掩码
     *
     * @since 1.0.0 - 2026-05-03
     */
    private static final String PRESIGNED_SIGNATURE_PARAM = "x-amz-signature=";

    /**
     * 应用 JSON 转换器中脱敏模块的名称，日志转换器不复制该模块，改用始终遮罩的版本，避免同一字段注册两个脱敏序列化器
     */
    private static final String SENSITIVE_MASK_MODULE = "sensitive-mask-module";

    /**
     * 敏感键名片段，键名转小写并去掉下划线和连字符后包含任一片段即视为敏感
     *
     * @since 1.0.0 - 2026-05-03
     */
    private static final List<String> SENSITIVE_KEY_FRAGMENTS = List.of(
        "password", "secret", "token", "apikey", "credential", "privatekey", "accesskey", "cipher");

    /**
     * 敏感键名全称，键名转小写并去掉下划线和连字符后与之相同即视为敏感，覆盖调度协议中携带脚本和执行日志的字段
     *
     * @since 1.0.0 - 2026-05-03
     */
    private static final Set<String> SENSITIVE_KEYS = Set.of(
        "executorparam", "gluesource", "logcontent", "triggermsg", "handlemsg");

    /**
     * 接口日志的正文字节上限、内容类型白名单和请求头、响应头白名单
     */
    private final LogProperties properties;

    /**
     * 日志专用 JSON 转换器，复用应用的序列化模块，另外始终遮罩敏感字段并省略二进制内容
     */
    private final JsonMapper logMapper;

    /**
     * 复制应用 JSON 转换器的模块，创建日志专用转换器
     *
     * @param properties   接口日志采集配置
     * @param springMapper 容器中的 {@link JsonMapper}，已注册 {@code @Sensitive} 等模块
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    public ApiPayloadCapturer(LogProperties properties, JsonMapper springMapper) {
        this.properties = properties;
        this.logMapper = deriveLogMapper(springMapper);
    }

    /**
     * 正文采集结果
     *
     * @param text 写入日志的正文，未采集时为 {@code null}
     * @param meta 采集状态、原因和字节数等元数据，键见 {@link Meta}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    public record CapturedBody(String text, Map<String, Object> meta) {
    }

    /**
     * 把对象脱敏后按字节上限采集
     * 入站拿不到原始报文字节，{@code observed_bytes} 取脱敏后 JSON 的 UTF-8 字节数
     *
     * @param value    控制器入参或返回值
     * @param maxBytes 正文字节上限
     * @return {@link CapturedBody} 采集结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private CapturedBody captureObject(Object value, int maxBytes) {
        if (value == null) {
            return empty();
        }
        RedactionContext context = new RedactionContext();
        Object sanitized;
        try {
            sanitized = sanitizeTree(value, context);
        } catch (RuntimeException ex) {
            log.debug("对象转换失败", ex);
            return omitted(0L, Reason.PARSE_FAILED, null);
        }
        return storeSanitized(sanitized, null, maxBytes, context.transformed, null);
    }

    /**
     * 按请求正文上限采集对象，采集前核对请求 Content-Type
     *
     * @param value       控制器入参
     * @param contentType 请求 Content-Type，为空时按 {@code application/json} 判断
     * @return {@link CapturedBody} 采集结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    public CapturedBody captureRequestObject(Object value, String contentType) {
        if (!allowsInboundObject(contentType)) {
            return skipped(Reason.CONTENT_TYPE);
        }
        return captureObject(value, properties.getCapture().getApi().getRequestBodyMaxBytes());
    }

    /**
     * 按响应正文上限采集对象，采集前核对响应 Content-Type
     *
     * @param value       控制器返回值
     * @param contentType 响应 Content-Type，为空时按 {@code application/json} 判断
     * @return {@link CapturedBody} 采集结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    public CapturedBody captureResponseObject(Object value, String contentType) {
        if (!allowsInboundObject(contentType)) {
            return skipped(Reason.CONTENT_TYPE);
        }
        return captureObject(value, properties.getCapture().getApi().getResponseBodyMaxBytes());
    }

    /**
     * 投递前按实际 Content-Type 复核已采集的正文，只复核 STORED 和 TRUNCATED 状态，其他状态原样返回
     *
     * @param body        已采集的结果
     * @param contentType 实际 Content-Type
     * @return {@link CapturedBody} 允许时原样返回，不允许时改为跳过
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    public CapturedBody enforceAllowedContentType(CapturedBody body, String contentType) {
        if (body == null) {
            return empty();
        }
        Object status = body.meta() == null ? null : body.meta().get(Meta.STATUS);
        boolean hasText = LogCaptureStatus.STORED.name().equals(status) || LogCaptureStatus.TRUNCATED.name().equals(status);
        if (!hasText || allowsInboundObject(contentType)) {
            return body;
        }
        long observedBytes = body.meta().get(Meta.OBSERVED_BYTES) instanceof Number number ? number.longValue() : 0L;
        return skipped(observedBytes, Reason.CONTENT_TYPE);
    }

    /**
     * 解析出站 JSON 字节并脱敏，非 JSON 跳过，解析失败时不记录原文
     *
     * @param raw         原始字节
     * @param contentType Content-Type
     * @param maxBytes    正文字节上限
     * @return {@link CapturedBody} 采集结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    public CapturedBody captureJson(byte[] raw, String contentType, int maxBytes) {
        return captureJson(raw, raw == null ? 0 : raw.length, contentType, maxBytes);
    }

    /**
     * 解析收到的 JSON 字节并脱敏，观察到的字节数大于收到的字节数时按正文不完整处理
     * 观察字节数由调用方的读写路径统计，不一定等于 HTTP 正文总长度，本方法不判断是否读到结尾
     *
     * @param raw           收到的字节，可能只是正文开头一段
     * @param observedBytes 调用方统计到的正文字节数
     * @param contentType   Content-Type
     * @param maxBytes      正文字节上限
     * @return {@link CapturedBody} 采集结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    public CapturedBody captureJson(byte[] raw, long observedBytes, String contentType, int maxBytes) {
        // 1. 区分空正文与未采集到正文，后者保留实际观察到的字节数
        if (ArrayUtils.isEmpty(raw)) {
            return observedBytes > 0 ? omitted(observedBytes, Reason.INCOMPLETE, contentType) : empty();
        }
        long observed = Math.max(observedBytes, raw.length);

        // 2. 检查 JSON 类型和已知的采集缺失，类型不符或采集字节不足时省略正文
        String mediaType = mediaTypeOf(contentType);
        if (!allowsConfiguredMediaType(mediaType) || !isJson(mediaType)) {
            return skipped(observed, Reason.CONTENT_TYPE);
        }
        if (observed > raw.length) {
            return omitted(observed, Reason.INCOMPLETE, contentType);
        }

        // 3. 解析成功后脱敏，再按字节上限保存；解析失败时省略正文
        Object parsed = parseJsonStrict(raw, charsetOf(contentType));
        if (parsed == null) {
            return omitted(observed, Reason.PARSE_FAILED, contentType);
        }
        RedactionContext context = new RedactionContext();
        Object redacted = redactValue(parsed, context);
        return storeSanitized(redacted, observed, maxBytes, context.transformed, contentType);
    }

    /**
     * 按白名单采集请求头，跳过用于校验可信来源的请求头
     *
     * @param headerValues 按头名取全部值
     * @param headerNames  请求头名称
     * @return {@link Map} 白名单内的请求头
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    public Map<String, List<String>> headers(Function<String, Enumeration<String>> headerValues,
                                             Collection<String> headerNames) {
        return filterHeaders(headerValues, headerNames, properties.getCapture().getApi().getHeaderWhitelist());
    }

    /**
     * 按白名单采集响应头，同样跳过用于校验可信来源的头
     *
     * @param headerValues 按头名取全部值
     * @param headerNames  响应头名称
     * @return {@link Map} 白名单内的响应头
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    public Map<String, List<String>> responseHeaders(Function<String, Enumeration<String>> headerValues,
                                                     Collection<String> headerNames) {
        return filterHeaders(headerValues, headerNames, properties.getCapture().getApi().getResponseHeaderWhitelist());
    }

    /**
     * 解析查询串并遮罩敏感参数，表单正文不合并到 {@code query_params}
     *
     * @param rawQuery 原始查询串，可为 {@code null}
     * @return {@link Map} 按参数名分组的查询参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    public Map<String, List<String>> queryParamsFromRawQuery(String rawQuery) {
        Map<String, List<String>> result = parseRawQuery(rawQuery);
        result.replaceAll(ApiPayloadCapturer::maskParamValues);
        return result;
    }

    /**
     * 空正文的采集结果
     *
     * @return {@link CapturedBody} 空结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    public static CapturedBody empty() {
        return new CapturedBody(null, buildMeta(LogCaptureStatus.EMPTY, 0L, 0, null, false));
    }

    /**
     * 请求未进入控制器时的采集结果，不采集正文
     *
     * @return {@link CapturedBody} 跳过结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    public static CapturedBody notEntered() {
        return skipped(0L, Reason.NOT_ENTERED_CONTROLLER);
    }

    /**
     * 跳过采集，只记录原因
     *
     * @param reason 原因
     * @return {@link CapturedBody} 跳过结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    public static CapturedBody skipped(String reason) {
        return skipped(0L, reason);
    }

    /**
     * 组装入站和出站共用的采集信息，包括正文元数据、请求头数量和查询参数数量
     * 返回可变映射，调用方可以继续追加各自方向的键
     *
     * @param requestBody    请求正文采集结果
     * @param responseBody   响应正文采集结果
     * @param requestHeaders 按白名单过滤后的请求头
     * @param queryParams    已遮罩敏感值的查询参数
     * @return {@link Map} 采集信息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    public static Map<String, Object> baseCapture(CapturedBody requestBody, CapturedBody responseBody,
                                                  Map<String, List<String>> requestHeaders, Map<String, List<String>> queryParams) {
        Map<String, Object> capture = new LinkedHashMap<>();
        capture.put(Key.REQUEST_BODY, requestBody.meta());
        capture.put(Key.RESPONSE_BODY, responseBody.meta());
        capture.put(Key.REQUEST_HEADERS, Map.of(Key.COUNT, requestHeaders.size()));
        capture.put(Key.QUERY_PARAMS, Map.of(Key.COUNT, queryParams.size()));
        return capture;
    }

    /**
     * 判断键名是否敏感，{@code Authorization} 直接视为敏感，其他键名转小写并去掉下划线和连字符后按敏感片段和敏感全称匹配
     *
     * @param key 键名，可为 {@code null}
     * @return {@code boolean} 敏感时为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    public static boolean isSensitiveKey(String key) {
        if (key == null) {
            return false;
        }
        if (HttpHeaders.AUTHORIZATION.equalsIgnoreCase(key)) {
            return true;
        }
        String compact = key.toLowerCase(Locale.ROOT)
            .replace(Chars.UNDERSCORE, Chars.EMPTY)
            .replace(Chars.HYPHEN, Chars.EMPTY);
        return SENSITIVE_KEYS.contains(compact) || SENSITIVE_KEY_FRAGMENTS.stream().anyMatch(compact::contains);
    }

    /**
     * 判断对象正文能否采集，请求和响应共用
     * Content-Type 为空时按 {@code application/json} 判断
     *
     * @param contentType Content-Type，可为空
     * @return {@code boolean} 允许采集时为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    boolean allowsInboundObject(String contentType) {
        String mediaType = mediaTypeOf(contentType);
        return allowsConfiguredMediaType(StringUtils.defaultIfEmpty(mediaType, MediaType.APPLICATION_JSON_VALUE));
    }

    /**
     * 按主类型匹配正文内容类型白名单，忽略字符集等参数
     * 白名单为空时不采集；白名单含 {@code application/json} 时也接受 {@code +json} 结尾的类型
     *
     * @param mediaType 已规范化的主类型
     * @return {@code boolean} 允许时为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    boolean allowsConfiguredMediaType(String mediaType) {
        List<String> allowed = properties.getCapture().getApi().getBodyContentTypes();
        if (ObjectUtils.isEmpty(allowed) || StringUtils.isBlank(mediaType)) {
            return false;
        }
        return allowed.stream()
            .map(ApiPayloadCapturer::mediaTypeOf)
            .filter(StringUtils::isNotBlank)
            .anyMatch(configured -> configured.equals(mediaType)
                || MediaType.APPLICATION_JSON_VALUE.equals(configured) && isJson(mediaType));
    }

    /**
     * 用日志转换器把对象转成由 Map、List 和标量组成的嵌套结构，再替换其中的敏感值
     *
     * @param value   原值
     * @param context 本次脱敏的状态
     * @return {@link Object} 脱敏后的嵌套结构
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private Object sanitizeTree(Object value, RedactionContext context) {
        return redactValue(logMapper.convertValue(value, Object.class), context);
    }

    /**
     * 把脱敏结果写成 JSON 字符串，失败时返回 {@code null}
     *
     * @param value 脱敏结果
     * @return {@link String} JSON 字符串
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private String toJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return logMapper.writeValueAsString(value);
        } catch (Exception ex) {
            log.debug("脱敏结果序列化失败", ex);
            return null;
        }
    }

    /**
     * 复用应用 JSON 模块创建日志转换器，限制嵌套深度并始终遮罩敏感字段
     * 上传文件和二进制内容使用省略序列化器，超深异常由调用方处理
     *
     * @param springMapper 应用使用的 JSON 转换器
     * @return {@link JsonMapper} 日志专用 JSON 转换器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static JsonMapper deriveLogMapper(JsonMapper springMapper) {
        JsonFactory factory = springMapper.tokenStreamFactory()
            .rebuild()
            .streamWriteConstraints(StreamWriteConstraints.builder()
                .maxNestingDepth(MAX_NESTING_DEPTH)
                .build())
            .streamReadConstraints(StreamReadConstraints.builder()
                .maxNestingDepth(MAX_NESTING_DEPTH)
                .build())
            .build();
        JsonMapper.Builder builder = JsonMapper.builder(factory);
        springMapper.registeredModules().stream()
            .filter(module -> !SENSITIVE_MASK_MODULE.equals(module.getModuleName()))
            .forEach(builder::addModule);
        return builder
            .addModule(logSensitiveModule())
            .addModule(logCaptureModule())
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();
    }

    /**
     * 日志中始终遮罩 {@code @Sensitive} 字段，用户有没有查看明文的权限都不影响日志
     *
     * @return {@link SimpleModule} 日志脱敏模块
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static SimpleModule logSensitiveModule() {
        SimpleModule module = new SimpleModule("log-sensitive-mask-module");
        module.setSerializerModifier(new SensitiveSerializerModifier(UnmaskAuthorizer.NEVER));
        return module;
    }

    /**
     * 为上传文件和二进制类型注册序列化器，上传文件只写文件名，二进制内容写省略标记
     *
     * @return {@link SimpleModule} 日志正文采集模块
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static SimpleModule logCaptureModule() {
        SimpleModule module = new SimpleModule("log-capture-module");
        module.addSerializer(MultipartFile.class, new MultipartFileNameSerializer());
        OmittedBinarySerializer binary = new OmittedBinarySerializer();
        module.addSerializer(Resource.class, binary);
        module.addSerializer(InputStream.class, binary);
        module.addSerializer(byte[].class, binary);
        module.addSerializer(char[].class, binary);
        return module;
    }

    /**
     * 递归替换 Map 敏感键及字符串中的敏感值，其他未展开对象只保留类简名
     * 循环检测仅记录当前递归路径，共享引用不会被误判为循环
     *
     * @param value   原值
     * @param context 本次脱敏的状态
     * @return {@link Object} 脱敏后的值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private Object redactValue(Object value, RedactionContext context) {
        // 1. 先处理空值、字符串和其他标量；Optional 展开后继续按值的类型处理
        if (value == null) {
            return null;
        }
        if (value instanceof String text) {
            return sanitizeString(text, context);
        }
        if (isScalar(value)) {
            return value;
        }
        if (value instanceof Optional<?> optional) {
            return redactValue(optional.orElse(null), context);
        }

        // 2. 只检测当前递归路径中的重复引用，避免循环展开对象
        if (!context.visited.add(value)) {
            return Marker.CYCLE;
        }
        try {
            // 3. 递归处理键值和集合元素；不支持展开的对象只保留类名
            if (value instanceof Map<?, ?> map) {
                Map<String, Object> redacted = new LinkedHashMap<>();
                map.forEach((field, item) -> {
                    String key = String.valueOf(field);
                    redacted.put(key, isSensitiveKey(key) ? context.mask() : redactValue(item, context));
                });
                return redacted;
            }
            if (value instanceof Collection<?> collection) {
                List<Object> redacted = new ArrayList<>(collection.size());
                collection.forEach(item -> redacted.add(redactValue(item, context)));
                return redacted;
            }
            log.debug("脱敏遇到未转换的类型 {}", value.getClass().getName());
            return value.getClass().getSimpleName();
        } finally {
            // 离开当前分支后移除记录，让其他分支可以正常处理同一对象
            context.visited.remove(value);
        }
    }

    /**
     * 含预签名参数的字符串整体遮罩，疑似 JSON 的字符串递归脱敏
     * 内嵌 JSON 解析失败时保留原文，外层字节正文解析失败时省略
     *
     * @param text    原文
     * @param context 本次脱敏的状态
     * @return {@link Object} 脱敏结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private Object sanitizeString(String text, RedactionContext context) {
        if (text.toLowerCase(Locale.ROOT).contains(PRESIGNED_SIGNATURE_PARAM)) {
            return context.mask();
        }
        String trimmed = text.trim();
        if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) {
            return text;
        }
        Object parsed = parseJsonStrict(text.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8);
        return parsed == null ? text : redactValue(parsed, context);
    }

    /**
     * 把脱敏结果写成 JSON，再按字节上限生成采集结果，写 JSON 失败时记为 {@code parse-failed}
     *
     * @param sanitized     脱敏结果
     * @param observedBytes 原始正文字节数；为空表示按对象采集，成功时取脱敏后 JSON 的 UTF-8 字节数，失败时记为 0
     * @param maxBytes      正文字节上限
     * @param transformed   是否替换过敏感值
     * @param contentType   正文被省略时记录的内容类型，按对象采集时为 {@code null}
     * @return {@link CapturedBody} 采集结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private CapturedBody storeSanitized(Object sanitized, Long observedBytes, int maxBytes, boolean transformed,
                                        String contentType) {
        String text = toJson(sanitized);
        if (text == null) {
            return omitted(Objects.requireNonNullElse(observedBytes, 0L), Reason.PARSE_FAILED, contentType);
        }
        byte[] stored = text.getBytes(StandardCharsets.UTF_8);
        long observed = Objects.requireNonNullElse(observedBytes, (long) stored.length);
        return buildStored(text, stored, observed, maxBytes, transformed);
    }

    /**
     * 按 UTF-8 字节上限保存脱敏文本，超限时只保留开头部分，不补全 JSON 括号
     *
     * @param text        脱敏文本
     * @param stored      脱敏文本的 UTF-8 字节
     * @param observed    观察字节数，按对象采集时取脱敏后 JSON 的大小，按字节采集时沿用调用方的统计
     * @param maxBytes    正文字节上限
     * @param transformed 是否替换过敏感值
     * @return {@link CapturedBody} 采集结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static CapturedBody buildStored(String text, byte[] stored, long observed, int maxBytes,
                                            boolean transformed) {
        if (stored.length <= maxBytes) {
            return new CapturedBody(text, buildMeta(LogCaptureStatus.STORED, observed, stored.length, null, transformed));
        }
        int cut = Utf8Utils.prefixLength(stored, maxBytes);
        if (cut <= 0) {
            return new CapturedBody(null, buildMeta(LogCaptureStatus.OMITTED, observed, 0, Reason.TOO_LARGE, transformed));
        }
        String sliced = new String(stored, 0, cut, StandardCharsets.UTF_8);
        return new CapturedBody(sliced, buildMeta(LogCaptureStatus.TRUNCATED, observed, cut, Reason.TOO_LARGE, transformed));
    }

    /**
     * 省略正文，只记录原因
     *
     * @param observed    观察到的字节数
     * @param reason      原因
     * @param contentType Content-Type
     * @return {@link CapturedBody} 省略结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static CapturedBody omitted(long observed, String reason, String contentType) {
        log.debug("接口正文已省略 reason={} contentType={} observedBytes={}", reason, contentType, observed);
        return new CapturedBody(null, buildMeta(LogCaptureStatus.OMITTED, observed, 0, reason, false));
    }

    /**
     * 跳过采集，记录原因和观察到的字节数
     *
     * @param observed 观察到的字节数
     * @param reason   原因
     * @return {@link CapturedBody} 跳过结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static CapturedBody skipped(long observed, String reason) {
        return new CapturedBody(null, buildMeta(LogCaptureStatus.SKIPPED, observed, 0, reason, false));
    }

    /**
     * 组装正文元数据，只有键名或签名参数规则替换过值时才写入 transformed
     *
     * @param status        采集状态
     * @param observedBytes 观察到的字节数
     * @param storedBytes   写入日志的字节数
     * @param reason        原因
     * @param transformed   是否替换过敏感值
     * @return {@link Map} 正文元数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static Map<String, Object> buildMeta(LogCaptureStatus status, long observedBytes, int storedBytes,
                                                 String reason, boolean transformed) {
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put(Meta.STATUS, status.name());
        if (reason != null) {
            meta.put(Meta.REASON, reason);
        }
        meta.put(Meta.OBSERVED_BYTES, observedBytes);
        meta.put(Meta.STORED_BYTES, storedBytes);
        if (transformed) {
            meta.put(Meta.TRANSFORMED, true);
        }
        return meta;
    }

    /**
     * 严格解析单个 JSON 值，格式错误、多余内容或 JSON 字面量 null 均返回 {@code null}
     *
     * @param raw     原始字节
     * @param charset 字符集
     * @return {@link Object} 解析结果，不符合要求时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private Object parseJsonStrict(byte[] raw, Charset charset) {
        try (JsonParser parser = createJsonParser(raw, charset)) {
            return logMapper.readValue(parser, Object.class);
        } catch (Exception ex) {
            log.debug("严格解析 JSON 失败", ex);
            return null;
        }
    }

    /**
     * 按字符集创建 JSON 解析器
     *
     * @param raw     原始字节
     * @param charset 字符集
     * @return {@link JsonParser} 解析器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private JsonParser createJsonParser(byte[] raw, Charset charset) {
        if (StandardCharsets.UTF_8.equals(charset)) {
            return logMapper.createParser(raw);
        }
        return logMapper.createParser(new InputStreamReader(new ByteArrayInputStream(raw), charset));
    }

    /**
     * 取 Content-Type 的主类型，去掉参数并转为小写
     *
     * @param contentType Content-Type
     * @return {@link String} 主类型，为空时返回空串
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static String mediaTypeOf(String contentType) {
        if (StringUtils.isBlank(contentType)) {
            return Chars.EMPTY;
        }
        return StringUtils.substringBefore(contentType, Chars.SEMICOLON).trim().toLowerCase(Locale.ROOT);
    }

    /**
     * 判断主类型是否为 JSON，包括 {@code +json} 结尾的类型
     *
     * @param mediaType 主类型
     * @return {@code boolean} 是 JSON 时为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static boolean isJson(String mediaType) {
        return MediaType.APPLICATION_JSON_VALUE.equals(mediaType) || mediaType.endsWith(JSON_SUFFIX);
    }

    /**
     * 从 Content-Type 取字符集，交给 Spring 解析，未声明或无法解析时用 UTF-8
     *
     * @param contentType Content-Type
     * @return {@link Charset} 字符集
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static Charset charsetOf(String contentType) {
        if (StringUtils.isBlank(contentType)) {
            return StandardCharsets.UTF_8;
        }
        try {
            return ObjectUtils.getIfNull(MediaType.parseMediaType(contentType).getCharset(), StandardCharsets.UTF_8);
        } catch (InvalidMediaTypeException ex) {
            log.debug("Content-Type 无法解析，字符集改用 UTF-8 contentType={}", contentType, ex);
            return StandardCharsets.UTF_8;
        }
    }

    /**
     * 按白名单过滤请求头或响应头，先排除用于校验可信来源的头
     * 大小写不同的同名头合并到白名单中的写法下，值保持原顺序
     *
     * @param headerValues 按头名取全部值
     * @param headerNames  头名称
     * @param whitelist    头名称白名单
     * @return {@link Map} 白名单内的头
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static Map<String, List<String>> filterHeaders(Function<String, Enumeration<String>> headerValues,
                                                           Collection<String> headerNames, List<String> whitelist) {
        Map<String, List<String>> result = new LinkedHashMap<>();
        if (headerNames == null) {
            return result;
        }
        for (String name : headerNames) {
            if (name == null || name.equalsIgnoreCase(TraceHeaders.TRACE_SOURCE)) {
                continue;
            }
            String canonical = matchWhitelist(name, whitelist);
            Enumeration<String> values = canonical == null ? null : headerValues.apply(name);
            if (values != null) {
                result.computeIfAbsent(canonical, _ -> new ArrayList<>()).addAll(Collections.list(values));
            }
        }
        return result;
    }

    /**
     * 忽略大小写匹配白名单，返回白名单中的写法
     *
     * @param name      请求头或响应头名称
     * @param whitelist 允许采集的名称列表
     * @return {@link String} 命中的白名单写法，未命中时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static String matchWhitelist(String name, List<String> whitelist) {
        return whitelist.stream()
            .filter(name::equalsIgnoreCase)
            .findFirst()
            .orElse(null);
    }

    /**
     * 把原始查询串拆成按参数名分组的多值表，不合并表单正文
     *
     * @param rawQuery 原始查询串
     * @return {@link Map} 可修改的多值参数表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static Map<String, List<String>> parseRawQuery(String rawQuery) {
        Map<String, List<String>> result = new LinkedHashMap<>();
        if (StringUtils.isBlank(rawQuery)) {
            return result;
        }
        for (String pair : StringUtils.split(rawQuery, Chars.AMPERSAND)) {
            String key = decodeQueryPart(StringUtils.substringBefore(pair, Chars.EQUALS));
            String value = decodeQueryPart(StringUtils.substringAfter(pair, Chars.EQUALS));
            result.computeIfAbsent(key, ignored -> new ArrayList<>()).add(value);
        }
        return result;
    }

    /**
     * 按 UTF-8 解码查询串中的一段，失败时保留原文
     *
     * @param part 查询串中的参数名或参数值
     * @return {@link String} 解码结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static String decodeQueryPart(String part) {
        try {
            return URLDecoder.decode(part, StandardCharsets.UTF_8);
        } catch (RuntimeException ex) {
            log.debug("查询串分段解码失败，保留原文 part={}", part, ex);
            return part;
        }
    }

    /**
     * 敏感参数的每个值替换为掩码，其他参数原样复制
     *
     * @param key    参数名
     * @param values 参数值
     * @return {@link List} 可修改的参数值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static List<String> maskParamValues(String key, List<String> values) {
        if (!isSensitiveKey(key)) {
            return new ArrayList<>(values);
        }
        return new ArrayList<>(Collections.nCopies(values.size(), Chars.MASK));
    }

    /**
     * 判断是否为标量，按 Spring 的简单值类型判断，标量不再展开
     *
     * @param value 值
     * @return {@code boolean} 是标量时为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static boolean isScalar(Object value) {
        return BeanUtils.isSimpleValueType(value.getClass());
    }

    /**
     * 一次脱敏的状态，记录是否替换过敏感值，以及当前递归路径上的对象
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static final class RedactionContext {

        /**
         * 当前递归路径上的对象，按引用判断是否相同
         */
        private final Set<Object> visited = Collections.newSetFromMap(new IdentityHashMap<>());

        /**
         * 是否替换过敏感值
         */
        private boolean transformed;

        /**
         * 标记已发生替换，并返回掩码文本
         *
         * @return {@link String} 掩码文本
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-03
         */
        private String mask() {
            transformed = true;
            return Chars.MASK;
        }
    }

    /**
     * 上传文件只记录原始文件名
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static final class MultipartFileNameSerializer extends ValueSerializer<MultipartFile> {

        /**
         * 只写上传文件的原始名称，不读取文件内容，没有名称时写 JSON null
         *
         * @param value 上传文件
         * @param gen   JSON 输出器
         * @param ctxt  序列化上下文，本方法不使用
         * @throws JacksonException JSON 写入失败时
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-03
         */
        @Override
        public void serialize(MultipartFile value, JsonGenerator gen, SerializationContext ctxt)
            throws JacksonException {
            String filename = value.getOriginalFilename();
            if (filename == null) {
                gen.writeNull();
                return;
            }
            gen.writeString(filename);
        }
    }

    /**
     * 把二进制内容写成省略标记，原始内容不进入日志
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static final class OmittedBinarySerializer extends ValueSerializer<Object> {

        /**
         * 写入固定的省略对象代替资源或字节内容，不读取原数据
         *
         * @param value 被省略的原值，本方法不读取
         * @param gen   JSON 输出器
         * @param ctxt  序列化上下文，本方法不使用
         * @throws JacksonException JSON 写入失败时
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-03
         */
        @Override
        public void serialize(Object value, JsonGenerator gen, SerializationContext ctxt) throws JacksonException {
            gen.writeStartObject();
            gen.writeStringProperty(Marker.OMITTED, Marker.BINARY);
            gen.writeEndObject();
        }
    }
}
