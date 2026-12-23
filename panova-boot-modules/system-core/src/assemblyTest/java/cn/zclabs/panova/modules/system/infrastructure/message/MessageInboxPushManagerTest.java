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

package cn.zclabs.panova.modules.system.infrastructure.message;

import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.cache.RedisTopicManager;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.capture.ApiPayloadCapturer;
import cn.zclabs.panova.infrastructure.log.exception.ExceptionLogRecorder;
import cn.zclabs.panova.infrastructure.security.session.SessionContextCache;
import cn.zclabs.panova.infrastructure.web.mvc.GlobalExceptionHandler;
import cn.zclabs.panova.modules.system.application.service.SysMessageDeliveryService;
import cn.zclabs.panova.modules.system.controller.SysMessageInboxController;
import cn.zclabs.panova.modules.system.domain.entity.SysTask;
import cn.zclabs.panova.modules.system.domain.enums.MessageInboxKind;
import cn.zclabs.panova.modules.system.api.enums.TaskStatus;
import cn.zclabs.panova.modules.system.domain.event.MessageInboxChangedEvent;
import cn.zclabs.panova.modules.system.domain.event.SysTaskChangedEvent;
import jakarta.servlet.AsyncEvent;
import jakarta.servlet.AsyncListener;
import java.util.Objects;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockAsyncContext;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.request.async.WebAsyncUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 连接超限只拒绝新连接，验证并发限额、释放名额和 SSE 接口的错误响应；到期的连接由心跳正常关闭
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-19
 */
class MessageInboxPushManagerTest {

    /** 被测连接管理 */
    private MessageInboxPushManager manager;

    /** 多实例转发，用例从中取出发布的提示再交给订阅回调 */
    private RedisTopicManager redisTopicManager;

    /** 使用实际控制器和异常处理器的 HTTP 调用 */
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        ThreadPoolTaskScheduler scheduler = mock(ThreadPoolTaskScheduler.class);
        ScheduledFuture<?> heartbeat = mock(ScheduledFuture.class);
        doReturn(heartbeat).when(scheduler).scheduleAtFixedRate(any(Runnable.class), any(Duration.class));
        redisTopicManager = mock(RedisTopicManager.class);
        manager = new MessageInboxPushManager(redisTopicManager, mock(SessionContextCache.class), scheduler);
        SysMessageDeliveryService service = mock(SysMessageDeliveryService.class);
        when(service.createInboxStream()).thenAnswer(_ -> manager.connect(7L, 10L, "token"));
        StaticMessageSource messages = new StaticMessageSource();
        messages.setUseCodeAsDefaultMessage(true);
        new I18nUtils(messages);
        mvc = MockMvcBuilders.standaloneSetup(new SysMessageInboxController(service))
            .setControllerAdvice(new GlobalExceptionHandler(mock(ExceptionLogRecorder.class), mock(ApiPayloadCapturer.class)))
            .build();
    }

    @AfterEach
    void tearDown() {
        manager.shutdown();
    }

    @Test
    void rejectsEleventhConnectionWithoutClosingExistingStreams() throws Exception {
        List<MvcResult> existing = new ArrayList<>();
        for (int index = 0; index < 10; index++) {
            existing.add(openStream());
        }

        mvc.perform(get("/sys/message-inbox/stream").accept(MediaType.TEXT_EVENT_STREAM, MediaType.APPLICATION_JSON))
            .andExpect(status().isTooManyRequests())
            .andExpect(request().asyncNotStarted())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.code").value(ResultCode.SSE_CONNECTION_LIMIT.getCode()));

        for (MvcResult result : existing) {
            assertThat(WebAsyncUtils.getAsyncManager(result.getRequest()).hasConcurrentResult()).isFalse();
        }
    }

    @Test
    void acceptsNewConnectionAfterAnExistingStreamCompletes() throws Exception {
        MvcResult first = openStream();
        for (int index = 1; index < 10; index++) {
            openStream();
        }
        MockAsyncContext context = (MockAsyncContext) Objects.requireNonNull(first.getRequest().getAsyncContext());
        for (AsyncListener listener : context.getListeners()) {
            listener.onComplete(new AsyncEvent(context));
        }

        openStream();
    }

    @Test
    void taskChangeReachesOnlyTheOwnerInTheTaskWorkspace() throws Exception {
        MvcResult stream = openStream();
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Consumer<String>> subscriber = ArgumentCaptor.forClass(Consumer.class);
        verify(redisTopicManager).subscribe(anyString(), subscriber.capture());

        manager.onTaskChanged(new SysTaskChangedEvent(task(41L, 10L, 8L)));
        manager.onTaskChanged(new SysTaskChangedEvent(task(42L, 11L, 7L)));
        manager.onTaskChanged(new SysTaskChangedEvent(task(43L, 10L, 7L)));

        // 转发后由各实例的订阅回调推送，这里把发布的提示依次交回本实例
        ArgumentCaptor<String> published = ArgumentCaptor.forClass(String.class);
        verify(redisTopicManager, times(3)).publish(eq("panova:message:inbox"), published.capture());
        published.getAllValues().forEach(subscriber.getValue());
        assertThat(stream.getResponse().getContentAsString())
            .isEqualTo("""
                event:inbox
                data: inbox

                event:task
                data: {"id":"43","status":"RUNNING","total":5,"succeeded":2,"failed":0}

                """);
    }

    @Test
    void inboxChangeMarksTodoMessagesSoOnlyTheyRefreshTodos() throws Exception {
        MvcResult stream = openStream();
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Consumer<String>> subscriber = ArgumentCaptor.forClass(Consumer.class);
        verify(redisTopicManager).subscribe(anyString(), subscriber.capture());

        manager.onInboxChanged(new MessageInboxChangedEvent(10L, Set.of(7L), MessageInboxKind.MESSAGE, "todo:5:9:approve"));
        manager.onInboxChanged(new MessageInboxChangedEvent(10L, Set.of(7L), MessageInboxKind.MESSAGE, "9:approved"));

        ArgumentCaptor<String> published = ArgumentCaptor.forClass(String.class);
        verify(redisTopicManager, times(2)).publish(eq("panova:message:inbox"), published.capture());
        published.getAllValues().forEach(subscriber.getValue());
        assertThat(stream.getResponse().getContentAsString())
            .isEqualTo("event:inbox\ndata: inbox\n\nevent:message\ndata: todo\n\nevent:message\ndata: message\n\n");
    }

    @Test
    void heartbeatCompletesExpiredStreamNormally() throws Exception {
        MvcResult stream = openStream();

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.getLoginIdByToken("token")).thenReturn(7L);
            manager.beat(Instant.now().plus(Duration.ofMinutes(31)));
        }

        // 到期由心跳正常结束，不走容器超时，接口日志不会把它记成失败
        var asyncManager = WebAsyncUtils.getAsyncManager(stream.getRequest());
        assertThat(asyncManager.hasConcurrentResult()).isTrue();
        assertThat(asyncManager.getConcurrentResult()).isNull();
    }

    @Test
    void heartbeatKeepsStreamOpenBeforeItExpires() throws Exception {
        MvcResult stream = openStream();

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.getLoginIdByToken("token")).thenReturn(7L);
            manager.beat(Instant.now().plus(Duration.ofMinutes(29)));
        }

        assertThat(WebAsyncUtils.getAsyncManager(stream.getRequest()).hasConcurrentResult()).isFalse();
        assertThat(stream.getResponse().getContentAsString()).endsWith(":ping\n\n");
    }

    @Test
    void limitIsPerUserAndSharedAcrossTheirWorkspacesAndTokens() {
        for (int index = 0; index < 10; index++) {
            manager.connect(7L, (long) index, "token-%d".formatted(index));
        }

        assertThat(manager.connect(8L, 10L, "other-user")).isNotNull();
        assertThatThrownBy(() -> manager.connect(7L, 20L, "another-token"))
            .isInstanceOfSatisfying(BizException.class,
                exception -> assertThat(exception.getResultCode()).isEqualTo(ResultCode.SSE_CONNECTION_LIMIT));
    }

    @Test
    void concurrentConnectionsCannotExceedTheLimit() throws Exception {
        // 1. 让所有连接请求等待同一信号，再一起竞争连接名额
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> attempts = new ArrayList<>();
        try (var executor = Executors.newFixedThreadPool(16)) {
            for (int index = 0; index < 24; index++) {
                attempts.add(executor.submit(() -> {
                    assertThat(start.await(5, TimeUnit.SECONDS)).isTrue();
                    try {
                        manager.connect(7L, 10L, "token");
                        return true;
                    } catch (BizException exception) {
                        assertThat(exception.getResultCode()).isEqualTo(ResultCode.SSE_CONNECTION_LIMIT);
                        return false;
                    }
                }));
            }

            // 2. 放行并等待全部请求结束，只有连接上限允许的数量能成功
            start.countDown();
            int accepted = 0;
            for (Future<Boolean> attempt : attempts) {
                if (attempt.get(5, TimeUnit.SECONDS)) {
                    accepted++;
                }
            }
            assertThat(accepted).isEqualTo(10);
        }
    }

    /**
     * 构造进行中的任务，计数固定为 5 个中成功 2 个
     *
     * @param id       任务 ID
     * @param tenantId 所属工作区
     * @param ownerId  发起人
     * @return {@link SysTask} 任务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private static SysTask task(Long id, Long tenantId, Long ownerId) {
        return SysTask.builder().id(id).tenantId(tenantId).createdBy(ownerId).status(TaskStatus.RUNNING)
            .total(5).succeeded(2).failed(0).build();
    }

    /**
     * 建立一条正常 SSE 连接，验证初始补查提示
     *
     * @return {@link MvcResult} 尚未结束的请求
     * @throws Exception 请求处理失败时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private MvcResult openStream() throws Exception {
        return mvc.perform(get("/sys/message-inbox/stream").accept(MediaType.TEXT_EVENT_STREAM, MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(request().asyncStarted())
            .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
            .andExpect(content().string("event:inbox\ndata: inbox\n\n"))
            .andReturn();
    }
}
