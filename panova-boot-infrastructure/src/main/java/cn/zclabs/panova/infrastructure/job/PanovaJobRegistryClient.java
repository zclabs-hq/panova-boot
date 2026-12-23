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

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.infrastructure.job.protocol.*;
import com.google.common.base.Splitter;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 基于 Spring {@link RestClient} 的调度中心协议客户端
 * <p>
 * 负责向调度中心发送节点注册心跳、优雅停机注销和任务执行结果回调，
 * 支持逗号分隔的多个调度中心地址顺序故障转移，并始终携带分组身份与通信令牌请求头
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
@Slf4j
public class PanovaJobRegistryClient {

    /**
     * 调度端注册心跳路径
     */
    private static final String REGISTRY_PATH = "/api/registry";

    /**
     * 调度端停机注销路径
     */
    private static final String REGISTRY_REMOVE_PATH = "/api/registryRemove";

    /**
     * 调度端执行结果回调路径
     */
    private static final String CALLBACK_PATH = "/api/callback";

    /**
     * 调度端已处理整批，data 携带无法匹配执行记录的 ID
     */
    private static final int CALLBACK_GONE = 410;

    /**
     * 规范化后的调度中心基地址列表
     */
    private final List<String> adminBaseUrls;

    /**
     * 执行器通信令牌
     */
    private final String accessToken;

    /**
     * 执行器应用标识
     */
    private final String appName;

    /**
     * 出站 HTTP 客户端
     */
    private final RestClient restClient;

    /**
     * 创建调度中心协议客户端
     *
     * @param properties 执行器配置属性
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public PanovaJobRegistryClient(JobExecutorProperties properties) {
        this(properties, createRestClient(properties.getTimeout()));
    }

    /**
     * 使用指定 {@link RestClient} 创建客户端，便于测试注入定制客户端
     *
     * @param properties 执行器配置属性
     * @param restClient Spring RestClient 实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public PanovaJobRegistryClient(JobExecutorProperties properties, RestClient restClient) {
        this.adminBaseUrls = parseAdminUrls(properties.getAdminAddresses());
        this.accessToken = properties.getAccessToken();
        this.appName = properties.getAppName();
        this.restClient = restClient;
    }

    /**
     * 向调度中心注册当前执行器节点地址
     *
     * @param executorAddress 执行器可访问的协议基地址
     * @return {@code boolean} 任一调度中心确认接收时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public boolean register(String executorAddress) {
        if (StringUtils.isBlank(executorAddress)) {
            return false;
        }
        JobRegistryPayload payload = new JobRegistryPayload(
            JobProtocolHeaders.REGISTRY_GROUP_EXECUTOR, appName, executorAddress);
        return postWithFailover(REGISTRY_PATH, payload) != null;
    }

    /**
     * 从调度中心注销当前执行器节点地址
     *
     * @param executorAddress 执行器可访问的协议基地址
     * @return {@code boolean} 任一调度中心确认接收时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public boolean unregister(String executorAddress) {
        if (StringUtils.isBlank(executorAddress)) {
            return false;
        }
        JobRegistryPayload payload = new JobRegistryPayload(
            JobProtocolHeaders.REGISTRY_GROUP_EXECUTOR, appName, executorAddress);
        return postWithFailover(REGISTRY_REMOVE_PATH, payload) != null;
    }

    /**
     * 向调度中心批量回传任务执行结果
     *
     * @param items 执行结果条目集合
     * @return {@link Optional} 缺省时保留整批重试，否则返回需隔离的记录 ID，其余记录均已确认
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public Optional<Set<Long>> callback(List<JobCallbackItemPayload> items) {
        if (ObjectUtils.isEmpty(items)) {
            return Optional.of(Set.of());
        }
        JobProtocolResponse<?> reply = postWithFailover(CALLBACK_PATH, new JobCallbackPayload(List.copyOf(items)));
        if (reply == null) {
            return Optional.empty();
        }
        if (reply.isSuccess()) {
            return Optional.of(Set.of());
        }
        Long[] ids = reply.data() instanceof String data ? JobProtocolCodec.fromJson(data, Long[].class) : null;
        if (ids == null || ids.length == 0 || Arrays.stream(ids).anyMatch(Objects::isNull)) {
            return Optional.empty();
        }
        Set<Long> unmatched = Set.copyOf(Arrays.asList(ids));
        // 失配清单必须属于本次发送的批次，否则不能据此确认任何记录
        return items.stream().map(JobCallbackItemPayload::logId).collect(Collectors.toSet()).containsAll(unmatched)
            ? Optional.of(unmatched) : Optional.empty();
    }

    /**
     * 按调度中心地址列表顺序发送协议 POST 请求，首个返回成功码的地址即中止重试
     *
     * @param path    协议相对路径
     * @param payload 请求载体对象
     * @return {@link JobProtocolResponse} 已确认的响应，所有节点失败时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    private JobProtocolResponse<?> postWithFailover(String path, Object payload) {
        // 1. 将协议请求载荷序列化为 JSON 文本
        String jsonBody = JobProtocolCodec.toJson(payload);
        if (jsonBody == null) {
            return null;
        }

        // 2. 按调度中心地址列表顺序发起请求，任一节点返回成功即结束
        for (String baseUrl : adminBaseUrls) {
            String targetUrl = baseUrl + path;
            try {
                String responseBody = restClient.post()
                    .uri(targetUrl)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(JobProtocolHeaders.ACCESS_TOKEN, accessToken)
                    .header(JobProtocolHeaders.APP_NAME, appName)
                    .body(jsonBody)
                    .retrieve()
                    .body(String.class);
                JobProtocolResponse<?> parsed = JobProtocolCodec.fromJson(responseBody, JobProtocolResponse.class);
                if (parsed != null && (parsed.isSuccess() || (CALLBACK_PATH.equals(path) && parsed.code() == CALLBACK_GONE))) {
                    return parsed;
                }
                log.warn("调度中心返回失败响应: url={}, code={}, msg={}", targetUrl,
                    parsed == null ? null : parsed.code(), parsed == null ? null : parsed.msg());
            } catch (Exception ex) {
                log.warn("调度中心请求失败，准备尝试下一节点: url={}, error={}", targetUrl, ex.getMessage());
            }
        }
        return null;
    }

    /**
     * 解析并规范化逗号分隔的调度中心基地址列表
     *
     * @param adminAddresses 配置的调度中心地址串
     * @return {@link List} 去除末尾斜杠后的地址列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private static List<String> parseAdminUrls(String adminAddresses) {
        if (StringUtils.isBlank(adminAddresses)) {
            return List.of();
        }
        return Splitter.on(Chars.COMMA).trimResults().omitEmptyStrings().splitToList(adminAddresses).stream()
            .map(url -> Strings.CS.removeEnd(url, Chars.SLASH))
            .toList();
    }

    /**
     * 构造带连接和读取超时的默认 {@link RestClient}
     *
     * @param timeoutSeconds 超时时间（秒）
     * @return {@link RestClient} 客户端实例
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
}
