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

package cn.zclabs.panova.plugins.job.scheduler.bridge.client;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.context.ThreadContext;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.web.TraceHeaders;
import cn.zclabs.panova.plugins.job.scheduler.bridge.config.JobBridgeProperties;
import cn.zclabs.panova.plugins.job.scheduler.bridge.scope.JobBridgeScopeHeader;
import cn.zclabs.panova.plugins.job.scheduler.bridge.scope.JobBridgeScopeSerializer;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.slf4j.MDC;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.List;

/**
 * 面向独立调度服务 {@code panova-job-server} 的内网 HTTP JSON 代理客户端
 * <p>
 * 请求头携带共享密钥 {@code X-Panova-Job-Internal-Token} 和当前请求语言 {@code Accept-Language}，
 * 完整的数据范围快照随业务参数一起写入 JSON 正文，
 * 并在通信失败或远端返回未知结果时区分为服务不可用或待确认异常
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
@Slf4j
public class JobBridgeClient {

    /**
     * 主应用与独立调度端内网共享鉴权请求头
     */
    public static final String INTERNAL_TOKEN_HEADER = "X-Panova-Job-Internal-Token";

    /**
     * 独立使用的 JSON 序列化器，精确解码远端统一响应
     */
    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

    /**
     * 插件配置属性
     */
    private final JobBridgeProperties properties;

    /**
     * 数据范围求值与编码器
     */
    private final JobBridgeScopeSerializer scopeSerializer;

    /**
     * 出站 HTTP 客户端
     */
    private final RestClient restClient;

    /**
     * 使用插件配置创建代理客户端
     *
     * @param properties      插件配置属性
     * @param scopeSerializer 数据范围序列化器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public JobBridgeClient(JobBridgeProperties properties, JobBridgeScopeSerializer scopeSerializer) {
        this(properties, scopeSerializer, createRestClient(properties.getTimeoutSeconds()));
    }

    /**
     * 使用指定 {@link RestClient} 创建代理客户端，便于测试自定义底层行为
     *
     * @param properties      插件配置属性
     * @param scopeSerializer 数据范围序列化器
     * @param restClient      出站 HTTP 客户端
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public JobBridgeClient(JobBridgeProperties properties, JobBridgeScopeSerializer scopeSerializer, RestClient restClient) {
        this.properties = properties;
        this.scopeSerializer = scopeSerializer;
        this.restClient = restClient;
    }

    /**
     * 向独立调度端发起无返回体数据的 POST 请求
     *
     * @param path             接口路径
     * @param body             请求体，可为空
     * @param requiredWriteKey 写操作前本地必检的数据资源编码，读操作传入 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public void postVoid(String path, Object body, String requiredWriteKey) {
        execute(path, body, requiredWriteKey, false, JSON_MAPPER.constructType(Void.class));
    }

    /**
     * 向独立调度端发起返回单个对象或标量的 POST 请求
     *
     * @param path             接口路径
     * @param body             请求体，可为空
     * @param requiredWriteKey 写操作前本地必检的数据资源编码，读操作传入 null
     * @param responseType     期望的 {@code data} 字段类型
     * @param <T>              返回类型
     * @return {@code T} 远端返回的业务数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public <T> T postForObject(String path, Object body, String requiredWriteKey, Class<T> responseType) {
        return execute(path, body, requiredWriteKey, false, JSON_MAPPER.constructType(responseType));
    }

    /**
     * 向独立调度端发起返回列表数据的 POST 请求
     *
     * @param path        接口路径
     * @param body        请求体，可为空
     * @param elementType 列表元素类型
     * @param <T>         元素泛型
     * @return {@link List} 远端返回的列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public <T> List<T> postForList(String path, Object body, Class<T> elementType) {
        JavaType listType = JSON_MAPPER.getTypeFactory().constructCollectionType(List.class, elementType);
        return execute(path, body, null, false, listType);
    }

    /**
     * 向独立调度端发起分页查询 POST 请求
     *
     * @param path        接口路径
     * @param body        分页查询参数
     * @param elementType 分页元素类型
     * @param <T>         元素泛型
     * @return {@link RPage} 远端返回的分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public <T> RPage<T> postForPage(String path, Object body, Class<T> elementType) {
        JavaType pageType = JSON_MAPPER.getTypeFactory().constructParametricType(RPage.class, elementType);
        return execute(path, body, null, false, pageType);
    }

    /**
     * 向独立调度端发送任务终止请求，超时、断网或远端结果未知时统一抛出 {@link JobBridgeKillOutcomeUnknownException}
     *
     * @param path 终止接口路径
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public void postKill(String path) {
        execute(path, null, cn.zclabs.panova.plugins.job.scheduler.bridge.constants.JobDataResources.EXECUTION,
            true, JSON_MAPPER.constructType(Void.class));
    }

    /**
     * 组装内网请求头并执行 POST 代理调用，按统一响应结构解包业务数据或映射错误
     *
     * @param path                 相对路径
     * @param body                 请求体
     * @param requiredWriteKey     需要本地预校验写范围的数据资源编码，可为空
     * @param killOutcomeSensitive 是否对未知网络异常按待确认结果处理
     * @param targetType           响应 {@code data} 反序列化目标类型
     * @param <T>                  返回类型
     * @return {@code T} 业务数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private <T> T execute(String path, Object body, String requiredWriteKey,
                          boolean killOutcomeSensitive, JavaType targetType) {
        // 1. 计算当前平台用户的数据范围快照，写操作先在本地预检写权限
        JobBridgeScopeHeader scopeHeader = scopeSerializer.buildHeader();
        if (requiredWriteKey != null) {
            scopeSerializer.requireWritableScope(scopeHeader, requiredWriteKey);
        }
        String internalToken = properties.getInternalToken();
        String baseUrl = Strings.CS.removeEnd(StringUtils.trimToEmpty(properties.getServerUrl()), Chars.SLASH);
        if (StringUtils.isBlank(internalToken) || StringUtils.isBlank(baseUrl)) {
            throw BizException.i18n(ResultCode.SERVICE_UNAVAILABLE, "job.bridge.server-unavailable");
        }

        // 2. 权限树可超过 HTTP 请求头上限，与业务参数一起放在正文；浏览器不能提供这份快照
        String requestJson = serializeBody(new ManagementRequest(scopeHeader, body));
        RestClient.RequestBodySpec spec = restClient.post()
            .uri(baseUrl + path)
            .header(INTERNAL_TOKEN_HEADER, internalToken)
            .header(HttpHeaders.ACCEPT_LANGUAGE, LocaleContextHolder.getLocale().toLanguageTag());
        String traceId = MDC.get(ThreadContext.TRACE_ID_MDC_KEY);
        if (StringUtils.isNotBlank(traceId)) {
            spec.header(TraceHeaders.TRACE_ID, traceId);
        }
        spec.contentType(MediaType.APPLICATION_JSON).body(requestJson);

        // 3. 调用独立调度端并解析响应，网络异常时区分终止待确认与服务不可用
        try {
            return spec.exchange((req, res) -> parseResponse(res.getStatusCode(), res.getBody().readAllBytes(),
                killOutcomeSensitive, targetType));
        } catch (RestClientException ex) {
            log.error("调用独立调度服务失败: path={}, errorType={}", path, ex.getClass().getSimpleName(), ex);
            if (killOutcomeSensitive) {
                throw new JobBridgeKillOutcomeUnknownException(ex.getMessage(), ex);
            }
            throw BizException.i18n(ResultCode.SERVICE_UNAVAILABLE, "job.bridge.server-unavailable");
        }
    }

    /**
     * 从调度服务的响应中读取结果，失败时保留返回的状态和业务错误码
     *
     * @param status               HTTP 状态码
     * @param rawBytes             原始响应字节
     * @param killOutcomeSensitive 是否为终止操作
     * @param targetType           目标类型
     * @param <T>                  返回泛型
     * @return {@code T} 反序列化结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private static <T> T parseResponse(HttpStatusCode status, byte[] rawBytes,
                                       boolean killOutcomeSensitive, JavaType targetType) {
        // 1. 读取响应中的业务码，缺失或无法解析时，终止操作标为待确认，其他调用报服务不可用
        if (rawBytes == null || rawBytes.length == 0) {
            return failUnavailable(killOutcomeSensitive, "empty response body");
        }
        RemoteEnvelope envelope;
        try {
            envelope = JSON_MAPPER.readValue(rawBytes, RemoteEnvelope.class);
        } catch (JacksonException ex) {
            return failUnavailable(killOutcomeSensitive, "invalid response json");
        }
        if (envelope == null || envelope.code() == null) {
            return failUnavailable(killOutcomeSensitive, "missing response code");
        }

        // 2. 先识别结果待确认的终止操作，成功时读取 data，失败时保留远端的状态和错误码
        int code = envelope.code();
        if (code == ResultCode.JOB_KILL_OUTCOME_UNKNOWN.getCode()) {
            throw new JobBridgeKillOutcomeUnknownException(envelope.message());
        }
        if (status.is2xxSuccessful() && code == ResultCode.SUCCESS.getCode()) {
            if (targetType.getRawClass() == Void.class || envelope.data() == null || envelope.data().isNull()) {
                return null;
            }
            return JSON_MAPPER.convertValue(envelope.data(), targetType);
        }

        String errorMessage = StringUtils.defaultIfBlank(
            envelope.message(), I18nUtils.getMessage(ResultCode.INTERNAL_ERROR.getMessageKey()));
        throw new JobBridgeRemoteException(status, code, errorMessage);
    }

    /**
     * 响应不可用时报告错误，终止任务的调用单独标记为结果待确认
     *
     * @param killOutcomeSensitive 是否为终止操作
     * @param detail               诊断说明
     * @param <T>                  返回泛型
     * @return {@code T} 永不正常返回，仅用于类型推导
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private static <T> T failUnavailable(boolean killOutcomeSensitive, String detail) {
        if (killOutcomeSensitive) {
            throw new JobBridgeKillOutcomeUnknownException(detail);
        }
        throw BizException.i18n(ResultCode.SERVICE_UNAVAILABLE, "job.bridge.server-unavailable");
    }

    /**
     * 序列化出站请求体
     *
     * @param body 管理请求，含数据范围和业务参数
     * @return {@link String} JSON 正文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private static String serializeBody(ManagementRequest body) {
        try {
            return JSON_MAPPER.writeValueAsString(body);
        } catch (JacksonException ex) {
            throw BizException.i18n("common.json.invalid-format");
        }
    }

    /**
     * 构造带连接和读取超时的 {@link RestClient}
     *
     * @param timeoutSeconds 超时秒数
     * @return {@link RestClient} HTTP 客户端
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private static RestClient createRestClient(int timeoutSeconds) {
        Duration timeout = Duration.ofSeconds(Math.max(1, timeoutSeconds));
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(timeout);
        requestFactory.setReadTimeout(timeout);
        return RestClient.builder()
            .requestFactory(requestFactory)
            .build();
    }

    /**
     * 同一次管理调用的权限范围和业务参数，无参数的操作仍需发送范围
     *
     * @param scope 调用方的完整数据范围
     * @param payload 接口原有的业务参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private record ManagementRequest(JobBridgeScopeHeader scope, Object payload) {
    }

    /**
     * 调度服务的响应结构，先保留原始 data，再按调用方指定的类型解析
     *
     * @param code    业务状态码
     * @param data    业务数据 JSON 节点
     * @param message 错误或成功提示
     * @param success 成功标志
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private record RemoteEnvelope(Integer code, JsonNode data, String message, Boolean success) {
    }
}
