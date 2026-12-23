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

import cn.zclabs.panova.common.context.ThreadContext;
import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.infrastructure.log.LogInstance;
import cn.zclabs.panova.infrastructure.web.HttpRequestUtils;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogHeaderDTO;
import jakarta.servlet.http.HttpServletRequest;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 保存一次入站请求的日志草稿，由过滤器、身份校验和正文采集组件分别补充
 * 同步与异步处理共用请求属性，请求结束时由 {@link HttpAccessLogFilter} 写入一次
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-03
 */
@Getter
public final class ApiLogDraft {

    /**
     * 请求属性名
     */
    private static final String ATTRIBUTE = ApiLogDraft.class.getName();

    /**
     * 接口日志 ID，请求线程上记录的操作日志用它关联本次请求
     */
    private final UUID apiLogId;

    /**
     * 请求开始时间
     */
    private final Instant startedAt;

    /**
     * 容器确认的客户端 IP，重新生成日志头时沿用
     */
    private final String clientIp;

    /**
     * 请求结束时只写一次的标记，同步返回、异步分派和完成回调共用
     */
    @Getter(AccessLevel.NONE)
    private final AtomicBoolean finished = new AtomicBoolean(false);

    /**
     * 日志头，请求开始时不含身份，登录校验与代入审计之后替换为含身份的版本
     */
    private volatile LogHeaderDTO header;

    /**
     * 与日志头同时生成的公共 context 项
     */
    private volatile Map<String, Object> context;

    /**
     * 接口名称、权限码和记录方式，没有匹配到控制器方法时为 {@link ApiOperationMetadata#EMPTY}
     */
    @Setter
    private volatile ApiOperationMetadata operation = ApiOperationMetadata.EMPTY;

    /**
     * 请求正文采集结果，未采集时为 {@code null}
     */
    @Setter
    private volatile ApiPayloadCapturer.CapturedBody requestBody;

    /**
     * 响应正文采集结果，未采集时为 {@code null}
     */
    @Setter
    private volatile ApiPayloadCapturer.CapturedBody responseBody;

    /**
     * 统一响应中的业务码，未采集时为 {@code null}
     */
    @Setter
    private volatile String bizCode;

    /**
     * 请求是否进入过控制器方法
     */
    private volatile boolean enteredController;

    /**
     * 新建草稿，日志头由调用方随后生成
     *
     * @param startedAt 请求开始时间
     * @param clientIp  客户端 IP
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private ApiLogDraft(Instant startedAt, String clientIp) {
        this.apiLogId = UuidUtils.generateV7();
        this.startedAt = startedAt;
        this.clientIp = clientIp;
    }

    /**
     * 请求开始时新建草稿并保存到请求属性，日志头按当前线程上下文生成，此时还没有登录身份
     *
     * @param request  当前请求
     * @param clientIp 容器确认的客户端 IP
     * @return {@link ApiLogDraft} 新建的草稿
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    public static ApiLogDraft start(HttpServletRequest request, String clientIp) {
        ApiLogDraft draft = new ApiLogDraft(Instant.now(), clientIp);
        draft.captureHeader(ThreadContext.capture());
        request.setAttribute(ATTRIBUTE, draft);
        return draft;
    }

    /**
     * 读取请求中的草稿
     *
     * @param request 当前请求
     * @return {@link ApiLogDraft} 草稿；过滤器跳过的请求没有草稿，返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    public static ApiLogDraft of(HttpServletRequest request) {
        return request.getAttribute(ATTRIBUTE) instanceof ApiLogDraft draft ? draft : null;
    }

    /**
     * 读取当前请求线程上的草稿
     *
     * @return {@link ApiLogDraft} 草稿；不在请求线程上或请求没有草稿时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    public static ApiLogDraft current() {
        HttpServletRequest request = HttpRequestUtils.currentRequest();
        return request == null ? null : of(request);
    }

    /**
     * 按线程上下文重新生成日志头和公共 context 项，日志 ID 固定为本次请求的接口日志 ID
     * 登录拦截器在代入审计之后调用，此后的日志头带有操作人、租户和代入的真实操作人
     *
     * @param context 当前线程上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    public void captureHeader(ThreadContext context) {
        this.header = LogHeaderDTO.capture(context, startedAt, clientIp).withId(apiLogId);
        this.context = LogHeaderDTO.commonContext(context, LogInstance.ID);
    }

    /**
     * 标记请求已进入控制器方法
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    public void markEnteredController() {
        this.enteredController = true;
    }

    /**
     * 尝试取得写入权，同一请求只有第一次调用返回 {@code true}
     *
     * @return {@code boolean} 本次应写入接口日志时为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    public boolean tryFinish() {
        return finished.compareAndSet(false, true);
    }
}
