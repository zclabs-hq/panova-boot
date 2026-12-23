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

package cn.zclabs.panova.plugins.message.channel.api.support;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.plugins.message.channel.api.MessageSender;
import cn.zclabs.panova.plugins.message.channel.api.dto.MessageDeliveryCommandDTO;
import cn.zclabs.panova.plugins.message.channel.api.dto.MessageSendResultDTO;
import cn.zclabs.panova.plugins.message.channel.api.enums.MessageChannelDeliveryMode;
import cn.zclabs.panova.plugins.message.channel.api.spi.MessageChannelCache;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.ToLongFunction;
import java.util.regex.Pattern;

/**
 * 即时通讯消息发送器共享基类，统一管理底层 HTTP 客户端生命周期、错误归类、异常脱敏及令牌探测逻辑
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@Slf4j
public abstract class AbstractImMessageSender implements MessageSender {

    /**
     * 默认跳转按钮文案
     */
    protected static final String DEFAULT_ACTION_LABEL = "查看详情";

    /**
     * 默认消息通知标题
     */
    protected static final String DEFAULT_NOTICE_TITLE = "通知提醒";

    /**
     * 平台接口通用成功错误码
     */
    private static final int PLATFORM_SUCCESS = 0;

    /**
     * 需要参与错误原因脱敏的密钥与敏感地址片段
     */
    private final String[] secrets;

    /**
     * 发起 HTTP 请求的 RestClient
     */
    private final RestClient restClient;

    /**
     * 底层 JDK HttpClient 实例，由本类创建时持有并在关闭发送器时释放
     */
    private final HttpClient httpClient;

    /**
     * 应用令牌缓存，仅应用模式使用
     */
    private final ImTokenCacheSupport tokenCache;

    /**
     * 使用 Spring 提供的 RestClient 构建器创建发送器，固定连接与读取超时并禁用重定向
     *
     * @param restClientBuilder     Spring 容器提供的 RestClient 构建器
     * @param connectTimeoutSeconds 连接超时秒数
     * @param readTimeoutSeconds    读取超时秒数
     * @param secrets               需要脱敏的敏感配置值
     * @param tokenCache            应用令牌缓存，群机器人模式可为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected AbstractImMessageSender(RestClient.Builder restClientBuilder, int connectTimeoutSeconds,
                                      int readTimeoutSeconds, String[] secrets, ImTokenCacheSupport tokenCache) {
        this.httpClient = createHttpClient(connectTimeoutSeconds);
        this.restClient = buildRestClient(restClientBuilder, this.httpClient, readTimeoutSeconds);
        this.secrets = ArrayUtils.nullToEmpty(secrets);
        this.tokenCache = tokenCache;
    }

    /**
     * 使用外部注入的 RestClient 创建发送器，供单元测试注入受控客户端
     *
     * @param restClient 受控 RestClient 实例
     * @param secrets    需要脱敏的敏感配置值
     * @param tokenCache 应用令牌缓存，群机器人模式可为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected AbstractImMessageSender(RestClient restClient, String[] secrets, ImTokenCacheSupport tokenCache) {
        this.httpClient = null;
        this.restClient = Objects.requireNonNull(restClient, "restClient must not be null");
        this.secrets = ArrayUtils.nullToEmpty(secrets);
        this.tokenCache = tokenCache;
    }

    @Override
    public void close() {
        if (httpClient != null) {
            httpClient.close();
        }
    }

    /**
     * 获取底层 RestClient
     *
     * @return {@link RestClient} HTTP 客户端
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected final RestClient restClient() {
        return restClient;
    }

    /**
     * 获取应用令牌缓存
     *
     * @return {@link ImTokenCacheSupport} 应用令牌缓存，群机器人模式为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected final ImTokenCacheSupport tokenCache() {
        return tokenCache;
    }

    /**
     * 按投递模式构建应用令牌缓存，群机器人模式返回空
     *
     * @param mode                  投递模式
     * @param cache                 缓存扩展
     * @param provider              平台标识
     * @param channelCode           渠道账号编码
     * @param connectTimeoutSeconds 连接超时秒数
     * @param readTimeoutSeconds    读取超时秒数
     * @return {@link ImTokenCacheSupport} 应用令牌缓存，非应用模式返回空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected static ImTokenCacheSupport buildTokenCache(MessageChannelDeliveryMode mode, MessageChannelCache cache,
                                                         String provider, String channelCode,
                                                         int connectTimeoutSeconds, int readTimeoutSeconds) {
        return mode == MessageChannelDeliveryMode.APP
            ? new ImTokenCacheSupport(cache, provider, channelCode, connectTimeoutSeconds, readTimeoutSeconds)
            : null;
    }

    /**
     * 收集需要脱敏的配置密钥与 Webhook 敏感地址片段
     *
     * @param webhook         已校验的 Webhook 地址，应用模式可为空
     * @param includeRawQuery 是否额外包含原始查询串（用于 URL 查询参数携带令牌的平台）
     * @param extraSecrets    其他需要脱敏的密钥值
     * @return {@code String[]} 需要脱敏的敏感文本数组
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected static String[] collectSecrets(URI webhook, boolean includeRawQuery, String... extraSecrets) {
        String[] base = ArrayUtils.nullToEmpty(extraSecrets);
        if (webhook == null) {
            return base;
        }
        return includeRawQuery
            ? ArrayUtils.addAll(base, webhook.toString(), webhook.getRawQuery())
            : ArrayUtils.add(base, webhook.toString());
    }

    /**
     * 按投递模式分发消息发送逻辑
     *
     * @param mode      投递模式
     * @param command   投递命令
     * @param botSender 群机器人发送逻辑
     * @param appSender 企业应用发送逻辑
     * @return {@link MessageSendResultDTO} 发送结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected final MessageSendResultDTO dispatchSend(MessageChannelDeliveryMode mode,
                                                      MessageDeliveryCommandDTO command,
                                                      Function<MessageDeliveryCommandDTO, MessageSendResultDTO> botSender,
                                                      Function<MessageDeliveryCommandDTO, MessageSendResultDTO> appSender) {
        if (mode == MessageChannelDeliveryMode.BOT) {
            return botSender.apply(command);
        }
        return appSender.apply(command);
    }

    /**
     * 按投递模式分发通道连通性检查（精确路径白名单）
     *
     * @param mode         投递模式
     * @param webhookUri   群机器人 Webhook 地址
     * @param allowedHost  允许的官方域名
     * @param expectedPath 允许的精确路径
     * @param tokenFetcher 企业应用令牌获取逻辑
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected final void dispatchCheck(MessageChannelDeliveryMode mode, URI webhookUri, String allowedHost,
                                       String expectedPath,
                                       Supplier<ImTokenCacheSupport.TokenOutcome> tokenFetcher) {
        if (mode == MessageChannelDeliveryMode.BOT) {
            // 群机器人不做主动推送，仅再次确认 Webhook 符合官方白名单
            checkBotWebhook(webhookUri, allowedHost, expectedPath);
            return;
        }
        checkAppToken(tokenFetcher);
    }

    /**
     * 按投递模式分发通道连通性检查（正则路径白名单）
     *
     * @param mode         投递模式
     * @param webhookUri   群机器人 Webhook 地址
     * @param allowedHost  允许的官方域名
     * @param pathPattern  允许的路径正则表达式
     * @param tokenFetcher 企业应用令牌获取逻辑
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected final void dispatchCheck(MessageChannelDeliveryMode mode, URI webhookUri, String allowedHost,
                                       Pattern pathPattern,
                                       Supplier<ImTokenCacheSupport.TokenOutcome> tokenFetcher) {
        if (mode == MessageChannelDeliveryMode.BOT) {
            // 群机器人不做主动推送，仅再次确认 Webhook 符合官方白名单
            checkBotWebhook(webhookUri, allowedHost, pathPattern);
            return;
        }
        checkAppToken(tokenFetcher);
    }

    /**
     * 向群机器人 Webhook 发起 JSON POST 请求，并统一处理空响应与 HTTP/网络异常
     *
     * @param targetUri        实际请求地址（如带签名参数的 Webhook URI）
     * @param body             请求体对象
     * @param responseType     响应反序列化类型
     * @param platformLabel    平台中文名称，用于异常日志区分来源
     * @param channelCode      渠道账号编码
     * @param retryableCodes   可重试错误码集合
     * @param codeExtractor    错误码提取函数
     * @param messageExtractor 错误说明提取函数
     * @param <R>              响应体反序列化类型
     * @return {@link MessageSendResultDTO} 发送结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected final <R> MessageSendResultDTO postBotJson(URI targetUri, Object body, Class<R> responseType,
                                                         String platformLabel, String channelCode,
                                                         Set<Integer> retryableCodes,
                                                         Function<R, Integer> codeExtractor,
                                                         Function<R, String> messageExtractor) {
        try {
            String raw = postJson(targetUri, body);
            R response = JsonUtils.fromJson(raw, responseType);
            if (response == null) {
                return MessageSendResultDTO.retryable("message.send.im.empty");
            }
            Integer code = codeExtractor.apply(response);
            if (Integer.valueOf(PLATFORM_SUCCESS).equals(code)) {
                return MessageSendResultDTO.accepted(null);
            }
            return classifyError(retryableCodes, code, messageExtractor.apply(response));
        } catch (RestClientResponseException ex) {
            return classifyHttpException(ex);
        } catch (ResourceAccessException ex) {
            log.warn("{}群机器人请求异常, channelCode={}, target={}",
                platformLabel, channelCode, ImWebhookValidator.redact(targetUri));
            return MessageSendResultDTO.retryable("message.send.im.request");
        } catch (RuntimeException ex) {
            log.warn("{}群机器人发送异常, channelCode={}, target={}",
                platformLabel, channelCode, ImWebhookValidator.redact(targetUri));
            return MessageSendResultDTO.retryable("message.send.im.request");
        }
    }

    /**
     * 在应用令牌缓存与单次失效刷新重试保护下执行企业应用投递逻辑
     *
     * @param tokenFetcher    远端令牌获取逻辑
     * @param appMessageLabel 日志平台消息名称（如“钉钉工作通知”）
     * @param channelCode     渠道账号编码
     * @param executor        单次尝试发送逻辑
     * @return {@link MessageSendResultDTO} 发送结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected final MessageSendResultDTO executeWithAppToken(Supplier<ImTokenCacheSupport.TokenOutcome> tokenFetcher,
                                                             String appMessageLabel, String channelCode,
                                                             AppTokenExecutor executor) {
        return executeWithAppToken(tokenFetcher, appMessageLabel, channelCode, executor,
            (ex, token, firstAttempt) -> AppTokenStep.done(classifyHttpException(ex, token)));
    }

    /**
     * 在应用令牌缓存与单次失效刷新重试保护下执行企业应用投递逻辑，支持自定义 HTTP 异常响应体解析
     *
     * @param tokenFetcher     远端令牌获取逻辑
     * @param appMessageLabel  日志平台消息名称（如“飞书应用消息”）
     * @param channelCode      渠道账号编码
     * @param executor         单次尝试发送逻辑
     * @param httpErrorHandler HTTP 状态异常响应处理逻辑
     * @return {@link MessageSendResultDTO} 发送结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected final MessageSendResultDTO executeWithAppToken(Supplier<ImTokenCacheSupport.TokenOutcome> tokenFetcher,
                                                             String appMessageLabel, String channelCode,
                                                             AppTokenExecutor executor,
                                                             AppHttpErrorHandler httpErrorHandler) {
        for (int attempt = 0; attempt < 2; attempt++) {
            boolean firstAttempt = attempt == 0;
            String token;
            try {
                token = tokenCache().getOrLoad(tokenFetcher);
            } catch (ImTokenCacheSupport.TokenFailureException ex) {
                return ex.result();
            } catch (RuntimeException ex) {
                return MessageSendResultDTO.retryable("message.send.im.request");
            }

            try {
                AppTokenStep step = executor.execute(token, firstAttempt);
                if (step.refreshToken()) {
                    if (firstAttempt) {
                        tokenCache().invalidate(token);
                        continue;
                    }
                    if (step.result() != null) {
                        return step.result();
                    }
                    break;
                }
                return step.result();
            } catch (RestClientResponseException ex) {
                AppTokenStep step = httpErrorHandler.handle(ex, token, firstAttempt);
                if (step.refreshToken()) {
                    if (firstAttempt) {
                        tokenCache().invalidate(token);
                        continue;
                    }
                    if (step.result() != null) {
                        return step.result();
                    }
                    break;
                }
                return step.result();
            } catch (ResourceAccessException ex) {
                log.warn("{}请求异常, channelCode={}", appMessageLabel, channelCode);
                return MessageSendResultDTO.retryable("message.send.im.request");
            } catch (RuntimeException ex) {
                log.warn("{}发送异常, channelCode={}", appMessageLabel, channelCode);
                return MessageSendResultDTO.retryable("message.send.im.request");
            }
        }
        return MessageSendResultDTO.failed("message.send.im.refresh-failed");
    }

    /**
     * 解析应用消息响应 JSON，归类成功结果、令牌失效刷新或业务错误
     *
     * @param raw                HTTP 原始响应文本
     * @param responseType       响应反序列化类型
     * @param token              本次使用的应用令牌
     * @param firstAttempt       是否首次尝试
     * @param tokenInvalidCodes  触发令牌刷新的错误码集合
     * @param retryableCodes     可重试错误码集合
     * @param codeExtractor      错误码提取函数
     * @param messageExtractor   错误说明提取函数
     * @param messageIdExtractor 平台消息 ID 提取函数
     * @param <R>                响应反序列化类型
     * @return {@link AppTokenStep} 单次尝试步骤结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected final <R> AppTokenStep classifyAppResponse(String raw, Class<R> responseType, String token,
                                                         boolean firstAttempt, Set<Integer> tokenInvalidCodes,
                                                         Set<Integer> retryableCodes,
                                                         Function<R, Integer> codeExtractor,
                                                         Function<R, String> messageExtractor,
                                                         Function<R, String> messageIdExtractor) {
        R response = JsonUtils.fromJson(raw, responseType);
        if (response == null) {
            return AppTokenStep.done(MessageSendResultDTO.retryable("message.send.im.empty"));
        }
        Integer code = codeExtractor.apply(response);
        if (Integer.valueOf(PLATFORM_SUCCESS).equals(code)) {
            return AppTokenStep.done(MessageSendResultDTO.accepted(messageIdExtractor.apply(response)));
        }
        if (firstAttempt && code != null && tokenInvalidCodes.contains(code)) {
            return AppTokenStep.refresh();
        }
        return AppTokenStep.done(classifyError(retryableCodes, code, messageExtractor.apply(response), token));
    }

    /**
     * 解析应用发送异常中的 JSON 错误体（如飞书 4xx 状态码携带业务错误码的场景）
     *
     * @param ex                HTTP 响应异常
     * @param responseType      错误响应反序列化类型
     * @param token             本次使用的应用令牌
     * @param firstAttempt      是否首次尝试
     * @param tokenInvalidCodes 触发令牌刷新的错误码集合
     * @param retryableCodes    可重试错误码集合
     * @param codeExtractor     错误码提取函数
     * @param messageExtractor  错误说明提取函数
     * @param <R>               错误响应反序列化类型
     * @return {@link AppTokenStep} 单次尝试步骤结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected final <R> AppTokenStep classifyAppHttpJsonError(RestClientResponseException ex, Class<R> responseType,
                                                              String token, boolean firstAttempt,
                                                              Set<Integer> tokenInvalidCodes,
                                                              Set<Integer> retryableCodes,
                                                              Function<R, Integer> codeExtractor,
                                                              Function<R, String> messageExtractor) {
        String responseBody = ex.getResponseBodyAsString();
        R errorResponse = StringUtils.isBlank(responseBody) ? null : JsonUtils.fromJson(responseBody, responseType);
        if (errorResponse != null) {
            Integer errorCode = codeExtractor.apply(errorResponse);
            if (errorCode != null) {
                if (firstAttempt && tokenInvalidCodes.contains(errorCode)) {
                    return AppTokenStep.refresh();
                }
                if (retryableCodes.contains(errorCode)) {
                    return AppTokenStep.done(
                        classifyError(retryableCodes, errorCode, messageExtractor.apply(errorResponse), token));
                }
            }
        }
        return AppTokenStep.done(classifyHttpException(ex, token));
    }

    /**
     * 发起 JSON POST 请求并读取响应文本
     *
     * @param uri  目标地址
     * @param body 请求体对象
     * @return {@link String} 响应文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected final String postJson(URI uri, Object body) {
        return restClient().post()
            .uri(uri)
            .contentType(MediaType.APPLICATION_JSON)
            .body(body)
            .retrieve()
            .body(String.class);
    }

    /**
     * 发起携带 Bearer 认证头的 JSON POST 请求并读取响应文本
     *
     * @param uri   目标地址
     * @param token Bearer 应用令牌
     * @param body  请求体对象
     * @return {@link String} 响应文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected final String postBearerJson(URI uri, String token, Object body) {
        return restClient().post()
            .uri(uri)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .body(body)
            .retrieve()
            .body(String.class);
    }

    /**
     * 调用平台获取标准 GET 应用令牌接口并解析 {@link StandardTokenResponse}
     *
     * @param uri            完整令牌请求地址
     * @param retryableCodes 可重试错误码集合
     * @return {@link ImTokenCacheSupport.TokenOutcome} 令牌获取结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected final ImTokenCacheSupport.TokenOutcome fetchStandardToken(URI uri, Set<Integer> retryableCodes) {
        return fetchToken(
            () -> restClient().get().uri(uri).retrieve().body(String.class),
            StandardTokenResponse.class,
            retryableCodes,
            StandardTokenResponse::errcode,
            StandardTokenResponse::errmsg,
            StandardTokenResponse::accessToken,
            StandardTokenResponse::expiresIn);
    }

    /**
     * 统一执行应用令牌请求、反序列化及成功与异常归类
     *
     * @param rawFetcher         远端令牌响应原始文本获取逻辑
     * @param responseType       响应反序列化类型
     * @param retryableCodes     可重试错误码集合
     * @param codeExtractor      错误码提取函数
     * @param messageExtractor   错误说明提取函数
     * @param tokenExtractor     应用令牌提取函数
     * @param expiresInExtractor 有效秒数提取函数
     * @param <R>                响应反序列化类型
     * @return {@link ImTokenCacheSupport.TokenOutcome} 令牌获取结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected final <R> ImTokenCacheSupport.TokenOutcome fetchToken(Supplier<String> rawFetcher,
                                                                    Class<R> responseType,
                                                                    Set<Integer> retryableCodes,
                                                                    Function<R, Integer> codeExtractor,
                                                                    Function<R, String> messageExtractor,
                                                                    Function<R, String> tokenExtractor,
                                                                    ToLongFunction<R> expiresInExtractor) {
        try {
            String raw = rawFetcher.get();
            R response = JsonUtils.fromJson(raw, responseType);
            if (response == null) {
                return ImTokenCacheSupport.TokenOutcome.failure(true, Chars.PLACEHOLDER, "empty response");
            }
            Integer code = codeExtractor.apply(response);
            String token = tokenExtractor.apply(response);
            if (Integer.valueOf(PLATFORM_SUCCESS).equals(code) && StringUtils.isNotBlank(token)) {
                return ImTokenCacheSupport.TokenOutcome.ok(token, expiresInExtractor.applyAsLong(response));
            }
            return classifyTokenFailure(retryableCodes, code, messageExtractor.apply(response));
        } catch (RestClientResponseException ex) {
            return classifyTokenHttpException(ex);
        } catch (RuntimeException ex) {
            return classifyTokenException(ex);
        }
    }

    /**
     * 拼接消息标题、正文及可选跳转链接
     *
     * @param subject     标题
     * @param content     正文
     * @param actionLabel 可选按钮文案，空白时回退默认值
     * @param actionUrl   可选跳转链接
     * @param markdown    是否按 Markdown 语法拼接
     * @return {@link String} 拼接后的消息文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected static String joinTitleAndContent(String subject, String content, String actionLabel,
                                                String actionUrl, boolean markdown) {
        StringBuilder sb = new StringBuilder();
        if (StringUtils.isNotBlank(subject)) {
            if (markdown) {
                sb.append("### ").append(subject).append(Chars.NEWLINE);
            } else {
                sb.append(subject).append(Chars.NEWLINE);
            }
        }
        if (StringUtils.isNotBlank(content)) {
            sb.append(content);
        }
        if (StringUtils.isNotBlank(actionUrl)) {
            if (!sb.isEmpty()) {
                sb.append(Chars.NEWLINE);
            }
            String label = StringUtils.defaultIfBlank(actionLabel, DEFAULT_ACTION_LABEL);
            if (markdown) {
                sb.append("[").append(label).append("](").append(actionUrl).append(")");
            } else {
                sb.append(label).append(Chars.FULL_WIDTH_COLON).append(actionUrl);
            }
        }
        return sb.toString();
    }

    /**
     * 判断提醒目标是否为 {@code @所有人} 标识（不区分大小写兼容 {@code all} 与 {@code @all}）
     *
     * @param target 提醒目标文本
     * @return {@code boolean} 为全员提醒标识返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected static boolean isAtAllTarget(String target) {
        return "all".equalsIgnoreCase(target) || "@all".equalsIgnoreCase(target);
    }

    /**
     * 检查群机器人 Webhook 地址是否满足精确路径白名单，不做主动推送
     *
     * @param webhookUri   已配置 Webhook URI
     * @param allowedHost  允许的官方域名
     * @param expectedPath 允许的精确路径
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected final void checkBotWebhook(URI webhookUri, String allowedHost, String expectedPath) {
        ImWebhookValidator.validateOfficialWebhook(webhookUri == null ? null : webhookUri.toString(),
            allowedHost, expectedPath);
    }

    /**
     * 检查群机器人 Webhook 地址是否满足正则路径白名单，不做主动推送
     *
     * @param webhookUri  已配置 Webhook URI
     * @param allowedHost 允许的官方域名
     * @param pathPattern 允许的路径正则表达式
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected final void checkBotWebhook(URI webhookUri, String allowedHost, Pattern pathPattern) {
        ImWebhookValidator.validateOfficialWebhook(webhookUri == null ? null : webhookUri.toString(),
            allowedHost, pathPattern);
    }

    /**
     * 探测应用模式凭证连通性，获取失败时转换为统一渠道测试异常
     *
     * @param tokenFetcher 远端令牌获取逻辑
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected final void checkAppToken(Supplier<ImTokenCacheSupport.TokenOutcome> tokenFetcher) {
        try {
            ImTokenCacheSupport.TokenOutcome outcome = tokenFetcher.get();
            if (!outcome.success()) {
                throw BizException.i18n("message.channel.test.rejected", outcome.code());
            }
        } catch (BizException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw BizException.i18n("message.channel.test.failed");
        }
    }

    /**
     * 构造携带 {@code access_token} 查询参数并完成编码的请求地址
     *
     * @param baseUrl 接口基础地址
     * @param token   应用令牌
     * @return {@link URI} 编码后的完整请求地址
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected static URI buildAccessTokenUri(String baseUrl, String token) {
        return UriComponentsBuilder.fromUriString(baseUrl)
            .queryParam("access_token", token)
            .build()
            .encode()
            .toUri();
    }

    /**
     * 按平台业务错误码归类为可重试或不可重试失败结果，错误码缺失时视为可重试异常
     *
     * @param retryableCodes 可重试错误码集合
     * @param code           平台返回的错误码，可能为空
     * @param message        平台返回的错误说明
     * @param extraSecrets   本次调用产生的额外敏感文本
     * @return {@link MessageSendResultDTO} 归类后的发送结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected final MessageSendResultDTO classifyError(Set<Integer> retryableCodes, Integer code, String message,
                                                       String... extraSecrets) {
        if (code == null) {
            return ImSendResults.ofPlatformError(true, Chars.PLACEHOLDER, safeReason(message, extraSecrets));
        }
        return ImSendResults.ofPlatformError(retryableCodes.contains(code), String.valueOf(code),
            safeReason(message, extraSecrets));
    }

    /**
     * 按 HTTP 响应状态码归类发送异常并脱敏敏感信息
     *
     * @param ex           HTTP 响应异常
     * @param extraSecrets 额外需要脱敏的敏感文本
     * @return {@link MessageSendResultDTO} 归类后的发送结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected final MessageSendResultDTO classifyHttpException(RestClientResponseException ex, String... extraSecrets) {
        return ImSendResults.ofHttpStatus(ex.getStatusCode().value(), safeReason(ex, extraSecrets));
    }

    /**
     * 将换取应用令牌接口返回的业务错误码归类为令牌获取结果，错误码缺失时允许重试
     *
     * @param retryableCodes 可重试错误码集合
     * @param code           平台错误码，可能为空
     * @param message        平台错误说明
     * @return {@link ImTokenCacheSupport.TokenOutcome} 令牌获取结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected final ImTokenCacheSupport.TokenOutcome classifyTokenFailure(Set<Integer> retryableCodes, Integer code,
                                                                          String message) {
        if (code == null) {
            return ImTokenCacheSupport.TokenOutcome.failure(true, Chars.PLACEHOLDER, safeReason(message));
        }
        return ImTokenCacheSupport.TokenOutcome.failure(retryableCodes.contains(code), String.valueOf(code),
            safeReason(message));
    }

    /**
     * 将换取应用令牌时的 HTTP 状态异常归类为令牌获取结果
     *
     * @param ex HTTP 响应异常
     * @return {@link ImTokenCacheSupport.TokenOutcome} 令牌获取结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected final ImTokenCacheSupport.TokenOutcome classifyTokenHttpException(RestClientResponseException ex) {
        int status = ex.getStatusCode().value();
        return ImTokenCacheSupport.TokenOutcome.failure(ImSendResults.isRetryableStatus(status),
            String.valueOf(status), safeReason(ex));
    }

    /**
     * 将换取应用令牌时的运行时网络异常归类为可重试令牌获取结果
     *
     * @param ex 运行时异常
     * @return {@link ImTokenCacheSupport.TokenOutcome} 可重试令牌获取结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected final ImTokenCacheSupport.TokenOutcome classifyTokenException(RuntimeException ex) {
        return ImTokenCacheSupport.TokenOutcome.failure(true, Chars.PLACEHOLDER, safeReason(ex));
    }

    /**
     * 提取异常根本原因原始文本并脱敏配置密钥、令牌及 Webhook 参数，脱敏后再压平空白并截断
     *
     * @param ex           异常
     * @param extraSecrets 额外敏感文本
     * @return {@link String} 脱敏后的单行原因
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected final String safeReason(Throwable ex, String... extraSecrets) {
        Throwable root = ExceptionUtils.getRootCause(ex);
        if (root == null) {
            return Chars.EMPTY;
        }
        String raw = StringUtils.defaultIfBlank(root.getMessage(), root.getClass().getSimpleName());
        return safeReason(raw, extraSecrets);
    }

    /**
     * 脱敏文本原因，屏蔽配置密钥、令牌与敏感参数
     *
     * @param raw          原始文本
     * @param extraSecrets 额外敏感文本
     * @return {@link String} 脱敏后的单行原因
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected final String safeReason(String raw, String... extraSecrets) {
        return ImWebhookValidator.sanitizeReason(raw, ArrayUtils.addAll(secrets, extraSecrets));
    }

    /**
     * 创建受限超时的 JDK HttpClient 并禁用自动重定向
     *
     * @param connectTimeoutSeconds 连接超时秒数
     * @return {@link HttpClient} HTTP 客户端实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static HttpClient createHttpClient(int connectTimeoutSeconds) {
        return HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(connectTimeoutSeconds))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    }

    /**
     * 基于给定 HttpClient 与读取超时构建 RestClient
     *
     * @param builder            RestClient 构建器
     * @param httpClient         底层 HttpClient
     * @param readTimeoutSeconds 读取超时秒数
     * @return {@link RestClient} 客户端实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static RestClient buildRestClient(RestClient.Builder builder, HttpClient httpClient, int readTimeoutSeconds) {
        RestClient.Builder effectiveBuilder = Objects.requireNonNullElseGet(builder, RestClient::builder);
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(readTimeoutSeconds));
        return effectiveBuilder.clone().requestFactory(factory).build();
    }

    /**
     * 应用令牌执行单次尝试逻辑的函数式接口
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @FunctionalInterface
    protected interface AppTokenExecutor {

        /**
         * 使用当前应用令牌执行一次业务调用
         *
         * @param token        当前可用的应用令牌
         * @param firstAttempt 是否为首次尝试
         * @return {@link AppTokenStep} 本次执行步骤结果
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-06
         */
        AppTokenStep execute(String token, boolean firstAttempt);
    }

    /**
     * 应用请求遇到 HTTP 状态异常时的处理逻辑接口
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @FunctionalInterface
    protected interface AppHttpErrorHandler {

        /**
         * 处理 HTTP 响应状态异常并决定返回失败结果或触发令牌刷新
         *
         * @param ex           HTTP 响应异常
         * @param token        本次使用的应用令牌
         * @param firstAttempt 是否为首次尝试
         * @return {@link AppTokenStep} 异常处理后的步骤结果
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-06
         */
        AppTokenStep handle(RestClientResponseException ex, String token, boolean firstAttempt);
    }

    /**
     * 单次应用令牌尝试的执行结果，指示直接返回投递结果或清缓存刷新令牌后重试
     *
     * @param refreshToken 是否因令牌失效需要清理缓存并尝试刷新
     * @param result       已确定的投递结果（令牌刷新用尽时也可作为兜底返回）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    protected record AppTokenStep(boolean refreshToken, MessageSendResultDTO result) {

        /**
         * 构造已完成且无需刷新令牌的结果步骤
         *
         * @param result 投递结果
         * @return {@link AppTokenStep} 完成步骤
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-06
         */
        public static AppTokenStep done(MessageSendResultDTO result) {
            return new AppTokenStep(false, result);
        }

        /**
         * 构造需要刷新令牌的步骤（无兜底失败结果）
         *
         * @return {@link AppTokenStep} 令牌刷新步骤
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-06
         */
        public static AppTokenStep refresh() {
            return new AppTokenStep(true, null);
        }

        /**
         * 构造需要刷新令牌的步骤，并携带重试耗尽时直接返回的已分类失败结果
         *
         * @param fallbackResult 非首次尝试时直接返回的失败结果
         * @return {@link AppTokenStep} 令牌刷新步骤
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-06
         */
        public static AppTokenStep refreshOr(MessageSendResultDTO fallbackResult) {
            return new AppTokenStep(true, fallbackResult);
        }
    }

    /**
     * 标准应用令牌响应结构，适用于钉钉与企业微信 {@code errcode/errmsg/access_token/expires_in} 响应格式
     *
     * @param errcode     错误码，0 表示成功
     * @param errmsg      错误说明
     * @param accessToken 应用令牌
     * @param expiresIn   有效秒数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    protected record StandardTokenResponse(Integer errcode, String errmsg,
                                           @JsonProperty("access_token") String accessToken,
                                           @JsonProperty("expires_in") long expiresIn) {
    }
}
