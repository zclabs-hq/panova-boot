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

package cn.zclabs.panova.infrastructure.log.writer;

import cn.zclabs.panova.common.enums.LogSource;
import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.infrastructure.ipregion.IpRegionLookup;
import cn.zclabs.panova.infrastructure.log.LogProperties;
import cn.zclabs.panova.plugins.log.storage.api.LogStorage;
import cn.zclabs.panova.plugins.log.storage.api.dto.ApiLogEventDTO;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogEventDTO;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogHeaderDTO;
import cn.zclabs.panova.plugins.log.storage.api.dto.LoginLogEventDTO;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogApiDirection;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogLoginAction;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.dao.DataAccessResourceFailureException;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * 按类型批量写入，失败落到 log-fallback.jsonl
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
@ExtendWith(MockitoExtension.class)
class LogWriteWorkerTest {

    @Mock
    private LogStorage storage;

    @Mock
    private IpRegionLookup ipRegionLookup;

    @Mock
    private LogFallbackAppender fallbackAppender;

    @Test
    void flushNowBatchesByTypeAndFallsBackOnFailure() {
        when(ipRegionLookup.searchFormatted("1.1.1.1")).thenReturn("中国|上海");
        LogProperties properties = new LogProperties();
        LogBuffer buffer = new LogBuffer(properties);
        LogWriteWorker worker = worker(buffer, properties);

        buffer.offer(apiEvent(1));
        buffer.offer(apiEvent(2));
        buffer.offer(apiEvent(3));
        buffer.offer(loginEvent(1));
        buffer.offer(loginEvent(2));
        worker.flushNow();

        verify(storage).writeAll(argThat(events -> events.size() == 3
            && events.stream().allMatch(ApiLogEventDTO.class::isInstance)));
        verify(storage).writeAll(argThat(events -> events.size() == 2
            && events.stream().allMatch(LoginLogEventDTO.class::isInstance)));

        reset(storage, fallbackAppender);
        doThrow(new DataAccessResourceFailureException("down")).when(storage).writeAll(any());
        buffer.offer(apiEvent(4));
        buffer.offer(apiEvent(5));
        buffer.offer(apiEvent(6));
        buffer.offer(loginEvent(3));
        buffer.offer(loginEvent(4));
        worker.flushNow();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<LogEventDTO>> eventsCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(fallbackAppender, times(2)).appendAll(eventsCaptor.capture());
        int total = eventsCaptor.getAllValues().stream().mapToInt(Collection::size).sum();
        assertEquals(5, total);
    }

    /**
     * 绑定参数阶段抛出的运行时异常同样落到 log-fallback.jsonl
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Test
    void nonDataAccessFailureStillFallsBack() {
        LogProperties properties = new LogProperties();
        LogBuffer buffer = new LogBuffer(properties);
        LogWriteWorker worker = worker(buffer, properties);

        doThrow(new IllegalStateException("绑定参数失败")).when(storage).writeAll(any());
        buffer.offer(apiEvent(1));
        buffer.offer(apiEvent(2));
        worker.flushNow();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<LogEventDTO>> eventsCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(fallbackAppender).appendAll(eventsCaptor.capture());
        assertEquals(2, eventsCaptor.getValue().size());
    }

    /**
     * 归属地补全失败会让整批在分组阶段异常，此时整批落到 log-fallback.jsonl
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Test
    void enrichFailureFallsBackWholeBatch() {
        when(ipRegionLookup.searchFormatted(any())).thenThrow(new IllegalStateException("归属地库损坏"));
        LogProperties properties = new LogProperties();
        LogBuffer buffer = new LogBuffer(properties);
        LogWriteWorker worker = worker(buffer, properties);

        buffer.offer(apiEvent(1));
        buffer.offer(loginEvent(1));
        worker.flushNow();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<LogEventDTO>> eventsCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(fallbackAppender).appendAll(eventsCaptor.capture());
        assertEquals(2, eventsCaptor.getValue().size());
        verify(storage, never()).writeAll(any());
    }

    /**
     * 写入前按客户端 IP 补全归属地，只替换归属地；没有 IP 的事件不查询，日志头原样保留
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Test
    void flushFillsClientRegionOnlyWhenIpPresent() {
        when(ipRegionLookup.searchFormatted("1.1.1.1")).thenReturn("中国|上海");
        LogProperties properties = new LogProperties();
        LogBuffer buffer = new LogBuffer(properties);
        LogWriteWorker worker = worker(buffer, properties);
        LoginLogEventDTO withIp = loginEvent(1);
        LoginLogEventDTO withoutIp = loginEvent(2).withHeader(header(null, "known"));

        buffer.offer(withIp);
        buffer.offer(withoutIp);
        worker.flushNow();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<LogEventDTO>> eventsCaptor = ArgumentCaptor.forClass(List.class);
        verify(storage).writeAll(eventsCaptor.capture());
        List<LogEventDTO> written = eventsCaptor.getValue();
        assertEquals(withIp.header().withClientRegion("中国|上海"), written.get(0).header());
        assertSame(withoutIp.header(), written.get(1).header());
        verify(ipRegionLookup).searchFormatted("1.1.1.1");
        verifyNoMoreInteractions(ipRegionLookup);
    }

    @Test
    void batchFailureRetriesOneByOneAndOnlyFailedRowsFallback() {
        // 依次是整批写入、第一条重试、第二条重试
        doThrow(new DataAccessResourceFailureException("batch")).doThrow(new DataAccessResourceFailureException("row"))
            .doNothing().when(storage).writeAll(any());
        LogProperties properties = new LogProperties();
        LogBuffer buffer = new LogBuffer(properties);
        LogWriteWorker worker = worker(buffer, properties);
        buffer.offer(apiEvent(1));
        buffer.offer(apiEvent(2));
        worker.flushNow();
        verify(storage, times(3)).writeAll(any());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<LogEventDTO>> eventsCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(fallbackAppender).appendAll(eventsCaptor.capture());
        assertEquals(1, eventsCaptor.getValue().size());
    }

    @Test
    void missingStorageFallsBackInsteadOfEmptyWrite() {
        LogProperties properties = new LogProperties();
        LogBuffer buffer = new LogBuffer(properties);
        LogWriteWorker worker = new LogWriteWorker(
            buffer, properties, storageProvider(null),
            ipRegionLookup, fallbackAppender, new SyncTaskExecutor());
        buffer.offer(apiEvent(1));
        worker.flushNow();
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<LogEventDTO>> eventsCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(fallbackAppender).appendAll(eventsCaptor.capture());
        assertEquals(1, eventsCaptor.getValue().size());
    }

    @Test
    void errorInLoopDoesNotStopConsumer() throws InterruptedException {
        LogBuffer buffer = mock(LogBuffer.class);
        AtomicInteger polls = new AtomicInteger();
        when(buffer.poll(any())).thenAnswer(invocation -> {
            if (polls.getAndIncrement() == 0) {
                throw new Error("simulated");
            }
            throw new InterruptedException();
        });
        LogWriteWorker worker = worker(buffer, new LogProperties());
        try {
            worker.start();
        } finally {
            Thread.interrupted();
        }
        verify(buffer, times(2)).poll(any());
    }

    /**
     * 消费线程被中断后没有其他消费者，队列中剩余事件落到 log-fallback.jsonl 再退出
     *
     * @throws InterruptedException 由 mock 的 poll 声明
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Test
    void interruptedLoopDrainsRemainingToFallback() throws InterruptedException {
        LogProperties properties = new LogProperties();
        LogBuffer buffer = mock(LogBuffer.class);
        when(buffer.poll(any())).thenThrow(new InterruptedException());
        when(buffer.drainTo(any(), anyInt())).thenAnswer(invocation -> {
            Collection<LogEventDTO> target = invocation.getArgument(0);
            target.add(apiEvent(1));
            target.add(loginEvent(1));
            return 2;
        });
        LogWriteWorker worker = worker(buffer, properties);

        try {
            worker.start();
        } finally {
            Thread.interrupted();
        }

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<LogEventDTO>> eventsCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(fallbackAppender).appendAll(eventsCaptor.capture());
        assertEquals(2, eventsCaptor.getValue().size());
    }

    /**
     * 停机时缓冲已空但批次仍在写入，必须等正在写入的批次保存完成后再返回
     *
     * @throws Exception 等待失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Test
    void stopWaitsForInFlightBatch() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicBoolean flushed = new AtomicBoolean();
        doAnswer(invocation -> {
            started.countDown();
            if (!release.await(2, TimeUnit.SECONDS)) {
                throw new IllegalStateException("停机测试未释放写入");
            }
            flushed.set(true);
            return null;
        }).when(storage).writeAll(any());
        LogProperties properties = new LogProperties();
        properties.getBuffer().setFlushInterval(Duration.ofMillis(20));
        LogBuffer buffer = new LogBuffer(properties);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        LogWriteWorker worker = new LogWriteWorker(
            buffer, properties, storageProvider(storage), ipRegionLookup,
            fallbackAppender, executor::execute);
        buffer.offer(apiEvent(1));
        worker.start();
        assertTrue(started.await(2, TimeUnit.SECONDS));
        Thread stopper = new Thread(worker::stop);
        stopper.start();
        Thread.sleep(80);
        assertTrue(stopper.isAlive(), "在途批次未完成时 stop 不应返回");
        assertFalse(flushed.get());
        release.countDown();
        stopper.join(2000);
        assertFalse(stopper.isAlive());
        assertTrue(flushed.get());
        executor.shutdownNow();
    }

    /**
     * 装配日志写入后台线程
     *
     * @param buffer     缓冲
     * @param properties 配置
     * @return {@link LogWriteWorker} 日志写入后台线程
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private LogWriteWorker worker(LogBuffer buffer, LogProperties properties) {
        return new LogWriteWorker(
            buffer, properties, storageProvider(storage), ipRegionLookup,
            fallbackAppender, new SyncTaskExecutor());
    }

    /**
     * 构造日志存储来源，传入空值时模拟未启用存储插件
     *
     * @param storage 日志存储，可为空
     * @return {@link ObjectProvider} 日志存储来源
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private static ObjectProvider<LogStorage> storageProvider(LogStorage storage) {
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        if (storage != null) {
            beans.addBean("logStorage", storage);
        }
        return beans.getBeanProvider(LogStorage.class);
    }

    private static ApiLogEventDTO apiEvent(int seq) {
        Instant now = Instant.now();
        return new ApiLogEventDTO(header(), null, List.of(), LogApiDirection.INBOUND, now, "GET", "/p" + seq, "/p/{id}",
            null, 200, "200", LogResult.SUCCESS, 1, Map.of(), Map.of(), null, Map.of(), null, Map.of(), Map.of());
    }

    private static LoginLogEventDTO loginEvent(int seq) {
        return new LoginLogEventDTO(
            header(), (long) seq, 1L, "a", LogLoginAction.LOGIN, LogResult.SUCCESS, null, "ua", "PC", null, Map.of());
    }

    private static LogHeaderDTO header() {
        return header("1.1.1.1", null);
    }

    /**
     * 构造指定客户端 IP 与归属地的日志头
     *
     * @param clientIp     客户端 IP，可为空
     * @param clientRegion 归属地，可为空
     * @return {@link LogHeaderDTO} 日志头
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private static LogHeaderDTO header(String clientIp, String clientRegion) {
        Instant now = Instant.now();
        return new LogHeaderDTO(UuidUtils.generateV7(), now, now, "t", null, null, null, LogSource.WEB, clientIp, clientRegion);
    }
}
