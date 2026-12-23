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

package cn.zclabs.panova.plugins.oauth.login.api.support;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.plugins.oauth.login.api.OAuthLoginException;
import org.apache.commons.lang3.StringUtils;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 扫码登录插件共用的 JSON HTTP 客户端，授权码仅能使用一次，因此不重试，也不跟随重定向
 * 响应按平台错误码判断结果，错误信息仅包含主机和路径
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-29
 */
public final class OAuthHttpClient {

    /**
     * 建立连接的超时时间
     */
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);

    /**
     * 单次请求的超时时间，登录请求要等平台返回，不宜过长
     */
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);

    /**
     * JSON 请求体的内容类型
     */
    private static final String CONTENT_TYPE_JSON = "application/json; charset=utf-8";

    /**
     * 共用的 JDK HTTP 客户端
     */
    private final HttpClient httpClient = HttpClient.newBuilder()
        .connectTimeout(CONNECT_TIMEOUT)
        .followRedirects(HttpClient.Redirect.NEVER)
        .build();

    /**
     * 发送 GET 请求并解析 JSON 响应
     *
     * @param url          完整地址，查询参数已编码
     * @param headers      请求头
     * @param responseType 响应类型
     * @param <T>          响应类型
     * @return {@code T} 解析后的响应
     * @throws OAuthLoginException 网络错误或响应无法解析
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    public <T> T get(String url, Map<String, String> headers, Class<T> responseType) {
        return send(newRequest(url, headers).GET().build(), responseType);
    }

    /**
     * 发送 JSON 请求体的 POST 请求并解析 JSON 响应
     *
     * @param url          完整地址
     * @param body         请求体，按 JSON 序列化
     * @param headers      请求头
     * @param responseType 响应类型
     * @param <T>          响应类型
     * @return {@code T} 解析后的响应
     * @throws OAuthLoginException 网络错误或响应无法解析
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    public <T> T postJson(String url, Object body, Map<String, String> headers, Class<T> responseType) {
        HttpRequest request = newRequest(url, headers)
            .header("Content-Type", CONTENT_TYPE_JSON)
            .POST(HttpRequest.BodyPublishers.ofString(JsonUtils.toJson(body), StandardCharsets.UTF_8))
            .build();
        return send(request, responseType);
    }

    /**
     * 在接口地址后拼接查询参数，键和值都按 UTF-8 编码
     *
     * @param baseUrl 不带查询串的接口地址
     * @param params  查询参数，按传入顺序拼接
     * @return {@link String} 带查询串的完整地址
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    public static String url(String baseUrl, Map<String, String> params) {
        return params.entrySet().stream()
            .map(entry -> encode(entry.getKey()) + Chars.EQUALS + encode(entry.getValue()))
            .collect(Collectors.joining(Chars.AMPERSAND, baseUrl + Chars.QUESTION_MARK, Chars.EMPTY));
    }

    /**
     * 创建带超时和请求头的请求
     *
     * @param url     完整地址
     * @param headers 请求头
     * @return {@link HttpRequest.Builder} 请求构建器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    private static HttpRequest.Builder newRequest(String url, Map<String, String> headers) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
            .timeout(REQUEST_TIMEOUT)
            .header("Accept", "application/json");
        headers.forEach(builder::header);
        return builder;
    }

    /**
     * 发送请求并解析响应
     *
     * @param request      请求
     * @param responseType 响应类型
     * @param <T>          响应类型
     * @return {@code T} 解析后的响应
     * @throws OAuthLoginException 网络错误、请求被中断或响应无法解析
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    private <T> T send(HttpRequest request, Class<T> responseType) {
        String target = request.uri().getHost() + request.uri().getPath();
        HttpResponse<String> response;
        try {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException ex) {
            throw new OAuthLoginException("请求平台接口失败 %s: %s".formatted(target, ex.getClass().getSimpleName()), ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new OAuthLoginException("请求平台接口被中断 %s".formatted(target), ex);
        }
        T parsed = JsonUtils.fromJson(response.body(), responseType);
        if (parsed == null) {
            throw new OAuthLoginException("平台接口返回内容无法解析 %s status=%d".formatted(target, response.statusCode()));
        }
        return parsed;
    }

    /**
     * 按 UTF-8 编码查询参数
     *
     * @param value 原值，为空时按空串处理
     * @return {@link String} 编码后的值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    private static String encode(String value) {
        return URLEncoder.encode(StringUtils.defaultString(value), StandardCharsets.UTF_8);
    }
}
