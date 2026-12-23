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

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nTestSupport;
import cn.zclabs.panova.infrastructure.job.protocol.JobCallbackItemPayload;
import cn.zclabs.panova.infrastructure.job.protocol.JobLogQueryPayload;
import cn.zclabs.panova.infrastructure.job.protocol.JobProtocolCodec;
import cn.zclabs.panova.infrastructure.job.protocol.JobProtocolHeaders;
import cn.zclabs.panova.infrastructure.job.protocol.JobTriggerPayload;
import org.awaitility.core.ConditionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 验证 {@link PanovaJobExecutorEngine} 的 BEAN 模式限定、生产并发隔离、阻塞策略、
 * 执行超时与线程退出隔离、主动终止及持久化回调补偿行为
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
class PanovaJobExecutorEngineTest {

    /**
     * 用于验证生产线程池配置的工厂
     */
    private final PanovaJobAutoConfiguration autoConfig = new PanovaJobAutoConfiguration();

    /**
     * 同时只运行一个任务的执行器配置
     */
    private final JobExecutorProperties singleWorkerProperties = new JobExecutorProperties();

    /**
     * 临时日志根目录
     */
    @TempDir
    private Path logRoot;

    /**
     * 模拟调度中心回调客户端
     */
    private PanovaJobRegistryClient registryClient;

    /**
     * 执行器工作线程池
     */
    private ThreadPoolTaskExecutor workerExecutor;

    /**
     * 独立派发线程池
     */
    private ThreadPoolTaskExecutor dispatchExecutor;

    /**
     * 独立回调线程池
     */
    private ThreadPoolTaskExecutor callbackExecutor;

    /**
     * 超时监控调度器
     */
    private ThreadPoolTaskScheduler jobScheduler;

    /**
     * 处理器注册表
     */
    private PanovaJobRegistry jobRegistry;

    /**
     * 本地文件日志存储
     */
    private PanovaJobFileLogger fileLogger;

    /**
     * 本地持久化回调存储
     */
    private PanovaJobFileCallbackStore callbackStore;

    /**
     * 待测执行引擎
     */
    private PanovaJobExecutorEngine engine;

    /**
     * 夹具容器
     */
    private AnnotationConfigApplicationContext beanContext;

    @BeforeEach
    void setUp() {
        singleWorkerProperties.setMaxConcurrency(1);
        singleWorkerProperties.setLogPath(logRoot.toString());
        I18nTestSupport.initialize();
        LocaleContextHolder.setLocale(Locale.US);
        registryClient = mock(PanovaJobRegistryClient.class);
        when(registryClient.callback(anyList())).thenReturn(Optional.of(Set.of()));

        workerExecutor = new ThreadPoolTaskExecutor();
        workerExecutor.setCorePoolSize(2);
        workerExecutor.setMaxPoolSize(4);
        workerExecutor.setThreadNamePrefix("test-job-worker-");
        workerExecutor.initialize();

        dispatchExecutor = new ThreadPoolTaskExecutor();
        dispatchExecutor.setCorePoolSize(1);
        dispatchExecutor.setMaxPoolSize(1);
        dispatchExecutor.setQueueCapacity(64);
        dispatchExecutor.setThreadNamePrefix("test-job-dispatch-");
        dispatchExecutor.initialize();

        callbackExecutor = new ThreadPoolTaskExecutor();
        callbackExecutor.setCorePoolSize(2);
        callbackExecutor.setMaxPoolSize(4);
        callbackExecutor.setQueueCapacity(64);
        callbackExecutor.setThreadNamePrefix("test-job-cb-");
        callbackExecutor.initialize();

        jobScheduler = new ThreadPoolTaskScheduler();
        jobScheduler.setPoolSize(2);
        jobScheduler.setThreadNamePrefix("test-job-sched-");
        jobScheduler.initialize();

        beanContext = new AnnotationConfigApplicationContext();
        beanContext.register(SampleJobs.class);
        beanContext.refresh();

        jobRegistry = new PanovaJobRegistry();
        jobRegistry.scan(beanContext, "org.springframework.");

        fileLogger = new PanovaJobFileLogger(logRoot.toString(), 7);
        fileLogger.initDirectories();
        callbackStore = new PanovaJobFileCallbackStore(logRoot.toString());
        callbackStore.initDirectories();
        engine = new PanovaJobExecutorEngine(jobRegistry, fileLogger, callbackStore, registryClient,
            workerExecutor, dispatchExecutor, callbackExecutor, jobScheduler);
    }

    @AfterEach
    void tearDown() {
        engine.shutdown();
        beanContext.close();
        callbackExecutor.shutdown();
        dispatchExecutor.shutdown();
        workerExecutor.shutdown();
        jobScheduler.shutdown();
        PanovaJobContext.clear();
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void unmatchedCallbackIsKeptSeparatelyAndNextBatchIsDelivered() throws IOException {
        for (long id = 1; id <= 51; id++) {
            callbackStore.save(new JobCallbackItemPayload(id, id, 200, "done"));
        }
        when(registryClient.callback(anyList())).thenReturn(Optional.of(Set.of(1L))).thenReturn(Optional.of(Set.of()));
        engine.flushPendingCallbacks();
        assertThat(callbackStore.pendingCount()).isZero();
        assertThat(Files.readString(Path.of(logRoot.toString(), "callback-retry", "1.json.unmatched")))
            .contains("done");
        verify(registryClient, times(2)).callback(anyList());
    }

    @Test
    void damagedUtf8FileIsIsolatedWhileValidCallbackIsRecovered() throws IOException {
        callbackStore.save(new JobCallbackItemPayload(2L, 2L, 200, "done"));
        Path directory = Path.of(logRoot.toString(), "callback-retry");
        Files.write(Path.of(directory.toString(), "1.json"), new byte[]{(byte) 0xc3, 0x28});
        var recovered = new PanovaJobFileCallbackStore(logRoot.toString());
        assertThat(recovered.peekBatch(50)).extracting(JobCallbackItemPayload::logId).containsExactly(2L);
        assertThat(Path.of(directory.toString(), "1.json.corrupt")).exists();
    }

    @Test
    void rejectsMissingOrNonPositiveLogIdsBeforeReservationAndExecution() {
        JobTriggerPayload missingLogId = JobProtocolCodec.fromJson("""
            {"jobId":1,"executorHandler":"countingJob","glueType":"BEAN"}
            """, JobTriggerPayload.class);
        assertThat(missingLogId).isNotNull();

        for (JobTriggerPayload request : List.of(
            missingLogId,
            trigger(2, "countingJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 0L, ""),
            trigger(3, "countingJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, -1L, ""))) {
            var response = engine.trigger(request);
            assertThat(response.isSuccess()).isFalse();
            assertThat(response.msg()).isEqualTo("Invalid trigger request");
            assertThat(engine.isBusy(request.jobId())).isFalse();
        }

        assertThat(beanContext.getBean(SampleJobs.class).countingJobRuns).hasValue(0);
        assertThat(callbackStore.reservedCount()).isZero();
        assertThat(callbackStore.pendingCount()).isZero();
        verifyNoInteractions(registryClient);
    }

    @Test
    void rejectsNonBeanModeAndUnknownHandlers() {
        var glueResponse = engine.trigger(trigger(1, "fastJob", "GLUE_GROOVY",
            JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 1001L, ""));
        assertThat(glueResponse.isSuccess()).isFalse();
        assertThat(glueResponse.msg()).contains("GLUE");

        var missingResponse = engine.trigger(trigger(2, "missingJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
            JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 1002L, ""));
        assertThat(missingResponse.isSuccess()).isFalse();
        assertThat(missingResponse.msg()).contains("not found");
    }

    @Test
    void localizesRequestErrorsButKeepsAsyncResultsAndExecutionLogsChinese() {
        LocaleContextHolder.setLocale(Locale.SIMPLIFIED_CHINESE);
        assertThat(engine.trigger(trigger(901, "missing", JobProtocolHeaders.GLUE_TYPE_BEAN,
            JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 19_001L, "")).msg())
            .isEqualTo("未找到任务处理器：missing");
        LocaleContextHolder.setLocale(Locale.US);
        assertThat(engine.trigger(trigger(901, "missing", JobProtocolHeaders.GLUE_TYPE_BEAN,
            JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 19_001L, "")).msg())
            .isEqualTo("Job handler not found: missing");

        long triggerTime = System.currentTimeMillis();
        assertThat(engine.trigger(new JobTriggerPayload(901, "businessFailureJob", "",
            JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 19_001L, triggerTime,
            JobProtocolHeaders.GLUE_TYPE_BEAN, null, 0, 0, 1)).isSuccess()).isTrue();
        assertThat(engine.trigger(trigger(902, "rawFailureJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
            JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 19_002L, "")).isSuccess()).isTrue();

        ArgumentCaptor<List<JobCallbackItemPayload>> captor = ArgumentCaptor.captor();
        verify(registryClient, timeout(5000).times(2)).callback(captor.capture());
        List<JobCallbackItemPayload> results = captor.getAllValues().stream().flatMap(List::stream).toList();
        assertThat(results).anyMatch(item -> item.logId() == 19_001L
            && item.handleCode() == PanovaJobContext.HANDLE_CODE_FAIL
            && "请填写「审批人」".equals(item.handleMsg()));
        assertThat(results).anyMatch(item -> item.logId() == 19_002L
            && "任务执行失败：raw-driver-detail".equals(item.handleMsg()));
        String logContent = fileLogger.readLines(19_001L, triggerTime, 1, false).logContent();
        assertThat(logContent).contains("开始执行任务，处理器=businessFailureJob", "BizException");
    }

    @Test
    void serialExecutionQueuesTriggersInOrderAndWritesLogFile() throws Exception {
        SampleJobs bean = beanContext.getBean(SampleJobs.class);
        bean.serialLatch = new CountDownLatch(2);

        long now = System.currentTimeMillis();
        assertThat(engine.trigger(new JobTriggerPayload(10, "fastJob", "first",
            JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 2001L, now,
            JobProtocolHeaders.GLUE_TYPE_BEAN, null, 0L, 0, 1)).isSuccess()).isTrue();
        assertThat(engine.trigger(new JobTriggerPayload(10, "fastJob", "second",
            JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 2002L, now,
            JobProtocolHeaders.GLUE_TYPE_BEAN, null, 0L, 0, 1)).isSuccess()).isTrue();

        assertThat(bean.serialLatch.await(5, TimeUnit.SECONDS)).isTrue();
        waitUntilIdle(engine, 10);
        assertThat(bean.paramsSeen).containsExactly("first", "second");
        assertThat(bean.initCount).hasValue(1);

        var logResponse = engine.readLog(new JobLogQueryPayload(2001L, now, 1));
        assertThat(logResponse.isSuccess()).isTrue();
        assertThat(logResponse.data().logContent()).contains("fastJob param=first");
        assertThat(PanovaJobContext.current()).isNull();
    }

    @Test
    void discardLaterRejectsWhenBusyAndIdleBeatReflectsBusyState() throws Exception {
        SampleJobs bean = beanContext.getBean(SampleJobs.class);
        bean.blockEntered = new CountDownLatch(1);
        bean.blockRelease = new CountDownLatch(1);

        assertThat(engine.trigger(trigger(20, "blockingJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
            JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 3001L, "hold")).isSuccess()).isTrue();
        assertThat(bean.blockEntered.await(5, TimeUnit.SECONDS)).isTrue();

        assertThat(engine.idleBeat(20).isSuccess()).isFalse();
        var discarded = engine.trigger(trigger(20, "blockingJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
            JobProtocolHeaders.BLOCK_STRATEGY_DISCARD_LATER, 0, 3002L, "drop"));
        assertThat(discarded.isSuccess()).isFalse();
        assertThat(discarded.msg()).contains("Discard Later");

        bean.blockRelease.countDown();
        waitUntilIdle(engine, 20);
        assertThat(engine.idleBeat(20).isSuccess()).isTrue();
    }

    @Test
    void coverEarlyAndKillAbortActiveExecutionAndSendFailureCallbacks() throws Exception {
        SampleJobs bean = beanContext.getBean(SampleJobs.class);
        bean.blockEntered = new CountDownLatch(1);
        bean.blockRelease = new CountDownLatch(1);

        assertThat(engine.trigger(trigger(30, "blockingJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
            JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 4001L, "old")).isSuccess()).isTrue();
        assertThat(bean.blockEntered.await(5, TimeUnit.SECONDS)).isTrue();

        bean.blockEntered = new CountDownLatch(1);
        assertThat(engine.trigger(trigger(30, "blockingJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
            JobProtocolHeaders.BLOCK_STRATEGY_COVER_EARLY, 0, 4002L, "new")).isSuccess()).isTrue();
        assertThat(bean.blockEntered.await(5, TimeUnit.SECONDS)).isTrue();

        var killResponse = engine.kill(30);
        assertThat(killResponse.isSuccess()).isTrue();
        waitUntilIdle(engine, 30);

        ArgumentCaptor<List<JobCallbackItemPayload>> captor = ArgumentCaptor.captor();
        verify(registryClient, timeout(5000).atLeast(2)).callback(captor.capture());
        List<JobCallbackItemPayload> callbacks = captor.getAllValues().stream().flatMap(List::stream).toList();
        assertThat(callbacks).anyMatch(item -> item.logId() == 4001L
            && item.handleCode() == PanovaJobContext.HANDLE_CODE_FAIL);
        assertThat(callbacks).anyMatch(item -> item.logId() == 4002L
            && item.handleCode() == PanovaJobContext.HANDLE_CODE_FAIL);
    }

    @Test
    void marksTimeoutCallbackAndRetriesPersistedCallbacksOnFlush() throws Exception {
        SampleJobs bean = beanContext.getBean(SampleJobs.class);
        bean.blockEntered = new CountDownLatch(1);
        bean.blockRelease = new CountDownLatch(1);
        when(registryClient.callback(anyList())).thenReturn(Optional.empty()).thenReturn(Optional.of(Set.of()));

        assertThat(engine.trigger(trigger(40, "blockingJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
            JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 1, 5001L, "slow")).isSuccess()).isTrue();
        assertThat(bean.blockEntered.await(5, TimeUnit.SECONDS)).isTrue();

        waitUntilIdle(engine, 40);
        waitUntilPendingCount(callbackStore, 1);
        engine.flushPendingCallbacks();

        ArgumentCaptor<List<JobCallbackItemPayload>> captor = ArgumentCaptor.captor();
        verify(registryClient, times(2)).callback(captor.capture());
        List<JobCallbackItemPayload> callbacks = captor.getAllValues().stream().flatMap(List::stream).toList();
        assertThat(callbacks).anyMatch(item -> item.logId() == 5001L
            && item.handleCode() == PanovaJobContext.HANDLE_CODE_TIMEOUT);
        assertThat(callbackStore.pendingCount()).isZero();
    }

    @Test
    void productionConcurrencyOneDoesNotDeadlockOnCallbacksOrSerialAndCrossJobDispatch() throws Exception {
        SingleWorkerEngine fixture = startSingleWorkerEngine(autoConfig.panovaJobDispatchExecutor(singleWorkerProperties),
            callbackStore, registryClient);
        PanovaJobExecutorEngine prodEngine = fixture.engine();
        try {
            SampleJobs bean = beanContext.getBean(SampleJobs.class);
            bean.serialLatch = new CountDownLatch(4);

            // 1. maxConcurrency=1 下单任务、同槽位串行与跨任务并发均不得在提交回调或下一任务时死锁
            assertThat(prodEngine.trigger(trigger(101, "fastJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 9001L, "s1")).isSuccess()).isTrue();
            assertThat(prodEngine.trigger(trigger(101, "fastJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 9002L, "s2")).isSuccess()).isTrue();
            assertThat(prodEngine.trigger(trigger(102, "fastJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 9003L, "c1")).isSuccess()).isTrue();
            assertThat(prodEngine.trigger(trigger(103, "fastJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 9004L, "c2")).isSuccess()).isTrue();

            assertThat(bean.serialLatch.await(5, TimeUnit.SECONDS)).isTrue();
            waitUntilIdle(prodEngine, 101);
            waitUntilIdle(prodEngine, 102);
            waitUntilIdle(prodEngine, 103);

            ArgumentCaptor<List<JobCallbackItemPayload>> captor = ArgumentCaptor.captor();
            verify(registryClient, timeout(5000).times(4)).callback(captor.capture());
            List<JobCallbackItemPayload> callbacks = captor.getAllValues().stream().flatMap(List::stream).toList();
            assertThat(callbacks).extracting(JobCallbackItemPayload::logId)
                .containsExactlyInAnyOrder(9001L, 9002L, 9003L, 9004L);
            assertThat(callbacks).allMatch(item -> item.handleCode() == PanovaJobContext.HANDLE_CODE_SUCCESS);
        } finally {
            fixture.shutdown();
        }
    }

    @Test
    void dispatchQueueSaturationRejectsExplicitlyWithoutDeadlockingRunningTasks() throws Exception {
        SingleWorkerEngine fixture = startSingleWorkerEngine(singleSlotDispatch("tiny-dispatch-"),
            callbackStore, registryClient);
        PanovaJobExecutorEngine boundedEngine = fixture.engine();
        try {
            SampleJobs bean = beanContext.getBean(SampleJobs.class);
            bean.blockEntered = new CountDownLatch(1);
            bean.blockRelease = new CountDownLatch(1);
            bean.serialLatch = new CountDownLatch(1);

            // 1. 占用唯一工作并发名额与唯一派发线程，再填满队列容量 1
            assertThat(boundedEngine.trigger(trigger(110, "blockingJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 9101L, "hold")).isSuccess()).isTrue();
            assertThat(bean.blockEntered.await(5, TimeUnit.SECONDS)).isTrue();

            assertThat(boundedEngine.trigger(trigger(111, "fastJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 9102L, "queued-1")).isSuccess()).isTrue();

            // 2. 继续提交超出队列上限的任务时，若未阻塞在 dispatch 线程则应明确拒绝而不是卡死
            boolean rejected = false;
            for (int idx = 0; idx < 3; idx++) {
                var resp = boundedEngine.trigger(trigger(112 + idx, "fastJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                    JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 9103L + idx, "overflow"));
                if (!resp.isSuccess()) {
                    rejected = true;
                    assertThat(resp.msg()).contains("full");
                    break;
                }
            }
            assertThat(rejected).isTrue();

            bean.blockRelease.countDown();
            assertThat(bean.serialLatch.await(5, TimeUnit.SECONDS)).isTrue();
            waitUntilIdle(boundedEngine, 110);
            waitUntilIdle(boundedEngine, 111);
        } finally {
            fixture.shutdown();
        }
    }

    @Test
    void timeoutWithUninterruptibleHandlerReportsOnceImmediatelyAndKeepsSerialSlotBusyUntilExit() throws Exception {
        SampleJobs bean = beanContext.getBean(SampleJobs.class);
        bean.uninterruptibleEntered = new CountDownLatch(1);
        bean.uninterruptibleRelease = new CountDownLatch(1);
        bean.serialLatch = new CountDownLatch(1);

        assertThat(engine.trigger(trigger(60, "uninterruptibleJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
            JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 1, 6001L, "stuck")).isSuccess()).isTrue();
        assertThat(bean.uninterruptibleEntered.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(engine.trigger(trigger(60, "fastJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
            JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 6002L, "after-stuck")).isSuccess()).isTrue();

        // 1. 线程仍在运行时先报告超时，后续任务继续排队
        ArgumentCaptor<List<JobCallbackItemPayload>> firstCaptor = ArgumentCaptor.captor();
        verify(registryClient, timeout(5000).times(1)).callback(firstCaptor.capture());
        assertThat(firstCaptor.getValue()).hasSize(1);
        assertThat(firstCaptor.getValue().getFirst().logId()).isEqualTo(6001L);
        assertThat(firstCaptor.getValue().getFirst().handleCode()).isEqualTo(PanovaJobContext.HANDLE_CODE_TIMEOUT);

        assertThat(engine.isBusy(60)).isTrue();
        assertThat(engine.idleBeat(60).isSuccess()).isFalse();
        assertThat(bean.paramsSeen).isEmpty();

        // 2. 等线程退出后再执行排队的 6002，6001 的超时回调只发送一次
        bean.uninterruptibleRelease.countDown();
        assertThat(bean.serialLatch.await(5, TimeUnit.SECONDS)).isTrue();
        waitUntilIdle(engine, 60);

        ArgumentCaptor<List<JobCallbackItemPayload>> allCaptor = ArgumentCaptor.captor();
        verify(registryClient, timeout(5000).times(2)).callback(allCaptor.capture());
        List<JobCallbackItemPayload> all = allCaptor.getAllValues().stream().flatMap(List::stream).toList();
        assertThat(all.stream().filter(item -> item.logId() == 6001L).count()).isEqualTo(1);
        assertThat(all).anyMatch(item -> item.logId() == 6002L
            && item.handleCode() == PanovaJobContext.HANDLE_CODE_SUCCESS);
        assertThat(bean.paramsSeen).containsExactly("after-stuck");
    }

    @Test
    void timeoutBeforeExecutionStartsNeverInvokesHandlerAndReleasesSlot() throws Exception {
        SingleWorkerEngine fixture = startSingleWorkerEngine(autoConfig.panovaJobDispatchExecutor(singleWorkerProperties),
            callbackStore, registryClient);
        PanovaJobExecutorEngine prodEngine = fixture.engine();
        try {
            SampleJobs bean = beanContext.getBean(SampleJobs.class);
            bean.blockEntered = new CountDownLatch(1);
            bean.blockRelease = new CountDownLatch(1);
            bean.serialLatch = new CountDownLatch(1);

            // 1. 任务 70 占满 maxConcurrency=1
            assertThat(prodEngine.trigger(trigger(70, "blockingJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 7001L, "hold")).isSuccess()).isTrue();
            assertThat(bean.blockEntered.await(5, TimeUnit.SECONDS)).isTrue();

            // 2. 任务 71 尚未获得并发名额即超时，应立即回报一次超时并释放槽位，后续也不会调用处理器
            assertThat(prodEngine.trigger(trigger(71, "countingJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 1, 7002L, "never-start")).isSuccess()).isTrue();

            ArgumentCaptor<List<JobCallbackItemPayload>> firstCaptor = ArgumentCaptor.captor();
            verify(registryClient, timeout(5000).times(1)).callback(firstCaptor.capture());
            assertThat(firstCaptor.getValue().getFirst().logId()).isEqualTo(7002L);
            assertThat(firstCaptor.getValue().getFirst().handleCode()).isEqualTo(PanovaJobContext.HANDLE_CODE_TIMEOUT);
            waitUntilIdle(prodEngine, 71);

            // 3. 在任务 71 释放槽位后触发同一槽位的 fastJob，待 70 放行后仅执行 fastJob
            assertThat(prodEngine.trigger(trigger(71, "fastJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 7003L, "next-after-timeout")).isSuccess()).isTrue();

            bean.blockRelease.countDown();
            assertThat(bean.serialLatch.await(5, TimeUnit.SECONDS)).isTrue();
            waitUntilIdle(prodEngine, 70);
            waitUntilIdle(prodEngine, 71);

            assertThat(bean.countingJobRuns).hasValue(0);
            assertThat(bean.paramsSeen).containsExactly("next-after-timeout");
            ArgumentCaptor<List<JobCallbackItemPayload>> allCaptor = ArgumentCaptor.captor();
            verify(registryClient, timeout(5000).times(3)).callback(allCaptor.capture());
            List<JobCallbackItemPayload> all = allCaptor.getAllValues().stream().flatMap(List::stream).toList();
            assertThat(all.stream().filter(item -> item.logId() == 7002L).count()).isEqualTo(1);
        } finally {
            fixture.shutdown();
        }
    }

    @Test
    void killAndCoverEarlyHoldSlotUntilUninterruptibleHandlerExitsWithoutDuplicateCallbacks() throws Exception {
        SampleJobs bean = beanContext.getBean(SampleJobs.class);
        bean.uninterruptibleEntered = new CountDownLatch(1);
        bean.uninterruptibleRelease = new CountDownLatch(1);

        assertThat(engine.trigger(trigger(80, "uninterruptibleJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
            JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 8001L, "kill-me")).isSuccess()).isTrue();
        assertThat(bean.uninterruptibleEntered.await(5, TimeUnit.SECONDS)).isTrue();

        assertThat(engine.kill(80).isSuccess()).isTrue();
        assertThat(engine.kill(80).isSuccess()).isTrue();
        assertThat(engine.isBusy(80)).isTrue();

        bean.uninterruptibleRelease.countDown();
        waitUntilIdle(engine, 80);

        // 2. 验证 COVER_EARLY 覆盖不响应中断的旧任务时，新任务会等待旧任务完全退出后才执行
        bean.uninterruptibleEntered = new CountDownLatch(1);
        bean.uninterruptibleRelease = new CountDownLatch(1);
        bean.serialLatch = new CountDownLatch(1);
        assertThat(engine.trigger(trigger(81, "uninterruptibleJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
            JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 8002L, "old-uninterruptible")).isSuccess()).isTrue();
        assertThat(bean.uninterruptibleEntered.await(5, TimeUnit.SECONDS)).isTrue();

        assertThat(engine.trigger(trigger(81, "fastJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
            JobProtocolHeaders.BLOCK_STRATEGY_COVER_EARLY, 0, 8003L, "cover-after-exit")).isSuccess()).isTrue();
        Thread.sleep(100L);
        assertThat(bean.paramsSeen).isEmpty();

        bean.uninterruptibleRelease.countDown();
        assertThat(bean.serialLatch.await(5, TimeUnit.SECONDS)).isTrue();
        waitUntilIdle(engine, 81);

        ArgumentCaptor<List<JobCallbackItemPayload>> captor = ArgumentCaptor.captor();
        verify(registryClient, timeout(5000).times(3)).callback(captor.capture());
        List<JobCallbackItemPayload> all = captor.getAllValues().stream().flatMap(List::stream).toList();
        assertThat(all.stream().filter(item -> item.logId() == 8001L).count()).isEqualTo(1);
        assertThat(all).anyMatch(item -> item.logId() == 8002L && item.handleCode() == PanovaJobContext.HANDLE_CODE_FAIL);
        assertThat(all).anyMatch(item -> item.logId() == 8003L && item.handleCode() == PanovaJobContext.HANDLE_CODE_SUCCESS);
    }

    @Test
    void persistsFailedCallbacksAcrossRestartDeduplicatesAndDoesNotDropWhenCapacityReached() throws Exception {
        // 1. 远端不可用时，失败回调落盘保存，重启新建存储与引擎实例后仍可补发并清理
        CountDownLatch firstAttempt = new CountDownLatch(1);
        when(registryClient.callback(anyList())).thenAnswer(_ -> {
            firstAttempt.countDown();
            return Optional.empty();
        }).thenReturn(Optional.of(Set.of()));
        SampleJobs bean = beanContext.getBean(SampleJobs.class);
        bean.serialLatch = new CountDownLatch(1);

        assertThat(engine.trigger(trigger(90, "fastJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
            JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 9501L, "persist-me")).isSuccess()).isTrue();
        assertThat(bean.serialLatch.await(5, TimeUnit.SECONDS)).isTrue();
        waitUntilIdle(engine, 90);
        waitUntilPendingCount(callbackStore, 1);

        // 2. 等原执行器向离线调度中心发送过一次，再模拟重启并补发同一条记录
        assertThat(firstAttempt.await(5, TimeUnit.SECONDS)).isTrue();
        PanovaJobFileCallbackStore restartedStore = new PanovaJobFileCallbackStore(logRoot.toString());
        assertThat(restartedStore.pendingCount()).isEqualTo(1);
        PanovaJobExecutorEngine restartedEngine = new PanovaJobExecutorEngine(jobRegistry, fileLogger, restartedStore,
            registryClient, workerExecutor, dispatchExecutor, callbackExecutor, jobScheduler);
        try {
            restartedEngine.flushPendingCallbacks();
            assertThat(restartedStore.pendingCount()).isZero();

            // 已确认的回调从存储中移除，再次补发不会多发一条
            restartedEngine.flushPendingCallbacks();
            verify(registryClient, times(2)).callback(anyList());
        } finally {
            restartedEngine.shutdown();
        }

        // 3. 同一执行记录只保存一份回调，存储已满时拒绝新记录并保留原有记录
        Path boundedDir = Path.of(logRoot.toString(), "bounded");
        PanovaJobFileCallbackStore boundedStore = new PanovaJobFileCallbackStore(boundedDir.toString(), 3);
        boundedStore.initDirectories();

        assertThat(boundedStore.save(new JobCallbackItemPayload(1L, 100L, 200, "first"))).isTrue();
        assertThat(boundedStore.save(new JobCallbackItemPayload(1L, 100L, 500, "first-dup"))).isTrue();
        assertThat(boundedStore.save(new JobCallbackItemPayload(2L, 200L, 200, "second"))).isTrue();
        assertThat(boundedStore.save(new JobCallbackItemPayload(3L, 300L, 200, "third"))).isTrue();
        assertThat(boundedStore.pendingCount()).isEqualTo(3);

        // 写入第 4 条应被拒绝，且第 1 条仍保留首次写入的执行结果
        assertThat(boundedStore.save(new JobCallbackItemPayload(4L, 400L, 500, "overflow"))).isFalse();
        assertThat(boundedStore.rejectedCount()).isEqualTo(1L);
        assertThat(boundedStore.pendingCount()).isEqualTo(3);
        List<JobCallbackItemPayload> retained = boundedStore.peekBatch(10);
        assertThat(retained).extracting(JobCallbackItemPayload::logId).containsExactly(1L, 2L, 3L);
        assertThat(retained.getFirst().handleCode()).isEqualTo(200);
        assertThat(retained.getFirst().handleMsg()).isEqualTo("first");

        // 确认一条后腾出空间，新记录可再次写入
        boundedStore.acknowledge(List.of(retained.getFirst()));
        assertThat(boundedStore.pendingCount()).isEqualTo(2);
        assertThat(boundedStore.save(new JobCallbackItemPayload(4L, 400L, 500, "accepted-after-ack"))).isTrue();
        assertThat(boundedStore.peekBatch(10)).extracting(JobCallbackItemPayload::logId).containsExactly(2L, 3L, 4L);
    }

    @Test
    void drainsAcceptedSerialTriggersWhenProductionDispatchQueueSaturates() throws Exception {
        SingleWorkerEngine fixture = startSingleWorkerEngine(autoConfig.panovaJobDispatchExecutor(singleWorkerProperties),
            callbackStore, registryClient);
        PanovaJobExecutorEngine prodEngine = fixture.engine();

        SampleJobs bean = beanContext.getBean(SampleJobs.class);
        bean.paramsSeen.clear();
        bean.blockEntered = new CountDownLatch(1);
        bean.blockRelease = new CountDownLatch(1);
        bean.serialLatch = new CountDownLatch(68);

        ConcurrentHashMap<Long, List<Integer>> callbackCodes = new ConcurrentHashMap<>();
        when(registryClient.callback(anyList())).thenAnswer(invocation -> {
            List<JobCallbackItemPayload> batch = invocation.getArgument(0);
            for (JobCallbackItemPayload item : batch) {
                callbackCodes.computeIfAbsent(item.logId(), ignored -> new CopyOnWriteArrayList<>())
                    .add(item.handleCode());
            }
            return Optional.of(Set.of());
        });

        try {
            assertThat(prodEngine.trigger(trigger(1, "controlledJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 101L, "a1")).isSuccess()).isTrue();
            assertThat(bean.blockEntered.await(3, TimeUnit.SECONDS)).isTrue();

            assertThat(prodEngine.trigger(trigger(1, "controlledJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 102L, "a2")).isSuccess()).isTrue();
            assertThat(prodEngine.trigger(trigger(1, "controlledJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 103L, "a3")).isSuccess()).isTrue();

            // 提交 B 占用派发工作线程，再用 64 条任务填满派发队列
            assertThat(prodEngine.trigger(trigger(2, "fastJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 200L, "b")).isSuccess()).isTrue();
            await().pollInSameThread().pollDelay(Duration.ZERO).pollInterval(Duration.ofMillis(10))
                .atMost(Duration.ofSeconds(3)).until(() -> fixture.dispatch().getActiveCount() > 0);
            for (int i = 0; i < 64; i++) {
                assertThat(prodEngine.trigger(trigger(3 + i, "fastJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                    JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 300L + i, "fill-" + i)).isSuccess()).isTrue();
            }
            assertThat(fixture.dispatch().getThreadPoolExecutor().getQueue().size()).isEqualTo(64);

            // 放行 A1，让派发队列在饱和触发延迟重派发后完整排空
            bean.blockRelease.countDown();
            assertThat(bean.serialLatch.await(15, TimeUnit.SECONDS)).isTrue();
            waitUntilIdle(prodEngine, 1);
            assertThat(prodEngine.idleBeat(1).isSuccess()).isTrue();

            assertThat(bean.paramsSeen).containsSubsequence("a1", "a2", "a3");
            waitUntilCallbackDelivered(callbackCodes, 101L);
            waitUntilCallbackDelivered(callbackCodes, 102L);
            waitUntilCallbackDelivered(callbackCodes, 103L);
            assertThat(callbackCodes.get(101L)).containsExactly(PanovaJobContext.HANDLE_CODE_SUCCESS);
            assertThat(callbackCodes.get(102L)).containsExactly(PanovaJobContext.HANDLE_CODE_SUCCESS);
            assertThat(callbackCodes.get(103L)).containsExactly(PanovaJobContext.HANDLE_CODE_SUCCESS);
        } finally {
            bean.blockRelease.countDown();
            fixture.shutdown();
        }
    }

    @Test
    void persistsCallbackBeforeRemoteDeliverySoProcessInterruptionRecoversOnRestart() throws Exception {
        CountDownLatch httpEntered = new CountDownLatch(1);
        CountDownLatch httpRelease = new CountDownLatch(1);
        when(registryClient.callback(anyList())).thenAnswer(_ -> {
            httpEntered.countDown();
            assertThat(httpRelease.await(5, TimeUnit.SECONDS)).isTrue();
            return Optional.empty();
        });

        SampleJobs bean = beanContext.getBean(SampleJobs.class);
        bean.serialLatch = new CountDownLatch(1);
        assertThat(engine.trigger(trigger(91, "fastJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
            JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 9601L, "wal-before-http")).isSuccess()).isTrue();
        assertThat(bean.serialLatch.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(httpEntered.await(5, TimeUnit.SECONDS)).isTrue();

        // HTTP 尚未返回前结果就已经落盘，若进程此时中断，重启新引擎与新存储实例即可恢复并确认清理
        assertThat(callbackStore.pendingCount()).isEqualTo(1);
        httpRelease.countDown();

        PanovaJobRegistryClient recoveredClient = mock(PanovaJobRegistryClient.class);
        when(recoveredClient.callback(anyList())).thenReturn(Optional.of(Set.of()));
        PanovaJobFileCallbackStore restartedStore = new PanovaJobFileCallbackStore(logRoot.toString());
        assertThat(restartedStore.pendingCount()).isEqualTo(1);
        PanovaJobExecutorEngine restartedEngine = new PanovaJobExecutorEngine(jobRegistry, fileLogger, restartedStore,
            recoveredClient, workerExecutor, dispatchExecutor, callbackExecutor, jobScheduler);
        try {
            restartedEngine.flushPendingCallbacks();
            assertThat(restartedStore.pendingCount()).isZero();
            ArgumentCaptor<List<JobCallbackItemPayload>> captor = ArgumentCaptor.captor();
            verify(recoveredClient, times(1)).callback(captor.capture());
            assertThat(captor.getValue()).extracting(JobCallbackItemPayload::logId).containsExactly(9601L);
        } finally {
            restartedEngine.shutdown();
        }
    }

    @Test
    void reservesCallbackCapacityBeforeAcceptingTriggersAndPreventsMemoryOverflow() throws Exception {
        Path boundedDir = Path.of(logRoot.toString(), "engine-bounded");
        PanovaJobFileCallbackStore boundedStore = new PanovaJobFileCallbackStore(boundedDir.toString(), 1);
        boundedStore.initDirectories();

        AtomicBoolean remoteOnline = new AtomicBoolean(false);
        CountDownLatch offlineAttemptDone = new CountDownLatch(1);
        ConcurrentHashMap<Long, List<Integer>> delivered = new ConcurrentHashMap<>();
        PanovaJobRegistryClient flakyClient = recoveringClient(remoteOnline, offlineAttemptDone, delivered);

        ThreadPoolTaskExecutor boundedCallbackExecutor = new ThreadPoolTaskExecutor();
        boundedCallbackExecutor.setCorePoolSize(2);
        boundedCallbackExecutor.setMaxPoolSize(4);
        boundedCallbackExecutor.setQueueCapacity(64);
        boundedCallbackExecutor.setThreadNamePrefix("test-bounded-cb-");
        boundedCallbackExecutor.setWaitForTasksToCompleteOnShutdown(true);
        boundedCallbackExecutor.setAwaitTerminationSeconds(5);
        boundedCallbackExecutor.initialize();

        PanovaJobExecutorEngine boundedEngine = new PanovaJobExecutorEngine(jobRegistry, fileLogger, boundedStore,
            flakyClient, workerExecutor, dispatchExecutor, boundedCallbackExecutor, jobScheduler);
        SampleJobs bean = beanContext.getBean(SampleJobs.class);
        bean.blockEntered = new CountDownLatch(1);
        bean.blockRelease = new CountDownLatch(1);
        bean.serialLatch = new CountDownLatch(1);
        bean.countingJobRuns.set(0);

        try {
            // 1. 容量为 1 时，第一条一经受理即占用名额
            assertThat(boundedEngine.trigger(trigger(92, "controlledJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 9701L, "a1")).isSuccess()).isTrue();
            assertThat(bean.blockEntered.await(3, TimeUnit.SECONDS)).isTrue();
            assertThat(boundedStore.reservedCount()).isEqualTo(1);
            assertThat(boundedEngine.isCallbackBackpressureActive()).isTrue();

            // 2. 第一条执行中时，同任务串行、跨任务和 COVER_EARLY 触发都在接收前被拒绝，业务方法不执行
            assertThat(boundedEngine.trigger(trigger(92, "controlledJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 9702L, "same-job-rejected")).isSuccess()).isFalse();
            assertThat(boundedEngine.trigger(trigger(93, "countingJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 9703L, "other-job-rejected")).isSuccess()).isFalse();
            assertThat(boundedEngine.trigger(trigger(92, "countingJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                JobProtocolHeaders.BLOCK_STRATEGY_COVER_EARLY, 0, 9704L, "cover-rejected")).isSuccess()).isFalse();
            assertThat(bean.countingJobRuns).hasValue(0);

            // 3. 第一条完成后从预留转为落盘，不重复扣容量、不进 unpersistedCallbacks，未确认前新任务仍被拒绝
            bean.blockRelease.countDown();
            assertThat(bean.serialLatch.await(5, TimeUnit.SECONDS)).isTrue();
            waitUntilIdle(boundedEngine, 92);
            waitUntilPendingCount(boundedStore, 1);

            assertThat(boundedStore.reservedCount()).isZero();
            assertThat(boundedStore.rejectedCount()).isZero();
            assertThat(boundedEngine.unpersistedCallbackCount()).isZero();
            assertThat(boundedEngine.isCallbackBackpressureActive()).isTrue();
            assertThat(boundedEngine.trigger(trigger(93, "countingJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 9705L, "still-blocked")).isSuccess()).isFalse();
            assertThat(bean.countingJobRuns).hasValue(0);

            // 4. 模拟重启恢复，先等待首次异步离线下发完成并彻底关闭旧引擎与旧回调池再挂载同一目录
            assertThat(offlineAttemptDone.await(3, TimeUnit.SECONDS)).isTrue();
            boundedEngine.shutdown();
            boundedCallbackExecutor.shutdown();
            PanovaJobFileCallbackStore restartedStore = new PanovaJobFileCallbackStore(boundedDir.toString(), 1);
            PanovaJobExecutorEngine restartedEngine = new PanovaJobExecutorEngine(jobRegistry, fileLogger, restartedStore,
                flakyClient, workerExecutor, dispatchExecutor, callbackExecutor, jobScheduler);
            try {
                assertThat(restartedStore.pendingCount()).isEqualTo(1);
                assertThat(restartedEngine.isCallbackBackpressureActive()).isTrue();
                assertThat(restartedEngine.trigger(trigger(93, "countingJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                    JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 9706L, "blocked-after-restart")).isSuccess()).isFalse();

                remoteOnline.set(true);
                awaitJobState().atMost(Duration.ofSeconds(3)).until(() -> {
                    if (restartedStore.pendingCount() > 0) {
                        restartedEngine.flushPendingCallbacks();
                    }
                    return restartedStore.pendingCount() == 0;
                });
                assertThat(restartedEngine.isCallbackBackpressureActive()).isFalse();
                assertThat(delivered.get(9701L)).containsExactly(PanovaJobContext.HANDLE_CODE_SUCCESS);

                assertThat(restartedEngine.trigger(trigger(93, "countingJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                    JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 9707L, "accepted-after-ack")).isSuccess()).isTrue();
                waitUntilCallbackDelivered(delivered, 9707L);
                assertThat(bean.countingJobRuns).hasValue(1);
            } finally {
                restartedEngine.shutdown();
            }
        } finally {
            bean.blockRelease.countDown();
            boundedEngine.shutdown();
            boundedCallbackExecutor.shutdown();
        }
    }

    @Test
    void concurrentTriggersNeverExceedCallbackCapacityAndSurviveRestart() throws Exception {
        Path boundedDir = Path.of(logRoot.toString(), "concurrent-capacity");
        PanovaJobFileCallbackStore boundedStore = new PanovaJobFileCallbackStore(boundedDir.toString(), 3);
        boundedStore.initDirectories();

        PanovaJobRegistryClient offlineClient = mock(PanovaJobRegistryClient.class);
        when(offlineClient.callback(anyList())).thenReturn(Optional.empty());

        PanovaJobExecutorEngine boundedEngine = new PanovaJobExecutorEngine(jobRegistry, fileLogger, boundedStore,
            offlineClient, workerExecutor, dispatchExecutor, callbackExecutor, jobScheduler);
        SampleJobs bean = beanContext.getBean(SampleJobs.class);
        bean.serialLatch = new CountDownLatch(3);

        int threads = 20;
        CountDownLatch startGate = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            try {
                List<Future<Boolean>> results = new ArrayList<>(threads);
                for (int idx = 0; idx < threads; idx++) {
                    int jobId = 500 + idx;
                    long logId = 10_000L + idx;
                    results.add(pool.submit(() -> {
                        assertThat(startGate.await(3, TimeUnit.SECONDS)).isTrue();
                        return boundedEngine.trigger(trigger(jobId, "fastJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                            JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, logId, "p-" + jobId)).isSuccess();
                    }));
                }
                startGate.countDown();

                int acceptedCount = 0;
                for (Future<Boolean> result : results) {
                    if (Boolean.TRUE.equals(result.get(5, TimeUnit.SECONDS))) {
                        acceptedCount++;
                    }
                }
                assertThat(acceptedCount).isEqualTo(3);
                assertThat(bean.serialLatch.await(5, TimeUnit.SECONDS)).isTrue();
                waitUntilPendingCount(boundedStore, 3);
                assertThat(boundedStore.reservedCount()).isZero();
                assertThat(boundedStore.rejectedCount()).isZero();
                assertThat(boundedEngine.unpersistedCallbackCount()).isZero();
            } finally {
                pool.shutdownNow();
                boundedEngine.shutdown();
            }
        }

        PanovaJobFileCallbackStore restartedStore = new PanovaJobFileCallbackStore(boundedDir.toString(), 3);
        assertThat(restartedStore.pendingCount()).isEqualTo(3);
    }

    @Test
    void failedValidationDispatchRejectionAndTerminalEventsPreserveExactReservationCounts() throws Exception {
        Path boundedDir = Path.of(logRoot.toString(), "lifecycle-reservations");
        PanovaJobFileCallbackStore boundedStore = new PanovaJobFileCallbackStore(boundedDir.toString(), 2);
        boundedStore.initDirectories();

        PanovaJobRegistryClient offlineClient = mock(PanovaJobRegistryClient.class);
        when(offlineClient.callback(anyList())).thenReturn(Optional.empty());

        SingleWorkerEngine fixture = startSingleWorkerEngine(singleSlotDispatch("tiny-res-dispatch-"),
            boundedStore, offlineClient);
        PanovaJobExecutorEngine boundedEngine = fixture.engine();
        SampleJobs bean = beanContext.getBean(SampleJobs.class);
        bean.blockEntered = new CountDownLatch(1);
        bean.blockRelease = new CountDownLatch(1);
        bean.countingJobRuns.set(0);

        try {
            // 1. 占用槽位与名额 1；同 logId 重复触发与 DISCARD_LATER 拒绝均不能泄漏或重复执行
            assertThat(boundedEngine.trigger(trigger(601, "blockingJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 11_001L, "hold")).isSuccess()).isTrue();
            assertThat(bean.blockEntered.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(boundedStore.reservedCount()).isEqualTo(1);

            assertThat(boundedEngine.trigger(trigger(602, "countingJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 11_001L, "dup-logid")).isSuccess()).isFalse();
            assertThat(boundedEngine.trigger(trigger(601, "countingJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                JobProtocolHeaders.BLOCK_STRATEGY_DISCARD_LATER, 0, 11_002L, "discard-me")).isSuccess()).isFalse();
            assertThat(boundedStore.reservedCount()).isEqualTo(1);

            // 2. 使用不同任务触发 COVER_EARLY 测试旧任务与新任务各自保留名额，或先测派发队列饱和同步拒绝不泄漏名额
            assertThat(boundedEngine.trigger(trigger(603, "countingJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 11_003L, "dispatch-queued")).isSuccess()).isTrue();
            assertThat(boundedStore.reservedCount()).isEqualTo(2);

            bean.blockRelease.countDown();
            waitUntilIdle(boundedEngine, 601);
            waitUntilIdle(boundedEngine, 603);
            waitUntilPendingCount(boundedStore, 2);
            assertThat(boundedStore.reservedCount()).isZero();
            assertThat(bean.countingJobRuns).hasValue(1);

            // 确认前两条回调后，再检查 COVER_EARLY 替换前后两次执行的结果是否都已保存
            boundedStore.acknowledge(boundedStore.peekBatch(10));
            assertThat(boundedStore.pendingCount()).isZero();

            bean.blockEntered = new CountDownLatch(1);
            bean.blockRelease = new CountDownLatch(1);
            bean.countingJobRuns.set(0);
            assertThat(boundedEngine.trigger(trigger(604, "blockingJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 11_004L, "hold-cover")).isSuccess()).isTrue();
            assertThat(bean.blockEntered.await(5, TimeUnit.SECONDS)).isTrue();

            assertThat(boundedEngine.trigger(trigger(604, "countingJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                JobProtocolHeaders.BLOCK_STRATEGY_COVER_EARLY, 0, 11_005L, "cover-winner")).isSuccess()).isTrue();
            waitUntilIdle(boundedEngine, 604);
            waitUntilPendingCount(boundedStore, 2);
            assertThat(boundedStore.reservedCount()).isZero();
            List<JobCallbackItemPayload> persisted = boundedStore.peekBatch(10);
            assertThat(persisted).extracting(JobCallbackItemPayload::logId)
                .containsExactlyInAnyOrder(11_004L, 11_005L);
            assertThat(persisted).anyMatch(item -> item.logId() == 11_004L
                && item.handleCode() == PanovaJobContext.HANDLE_CODE_FAIL);
            assertThat(persisted).anyMatch(item -> item.logId() == 11_005L
                && item.handleCode() == PanovaJobContext.HANDLE_CODE_SUCCESS);
        } finally {
            bean.blockRelease.countDown();
            fixture.shutdown();
        }
    }

    @Test
    void syncDispatchRejectionReleasesCallbackReservation() throws Exception {
        // 1. 让派发队列先满，留足回调空间，使拒绝只能来自派发队列
        when(registryClient.callback(anyList())).thenReturn(Optional.empty());
        PanovaJobFileCallbackStore tinyStore = new PanovaJobFileCallbackStore(
            Path.of(logRoot.toString(), "sync-reject-store").toString(), 6);
        tinyStore.initDirectories();

        SingleWorkerEngine fixture = startSingleWorkerEngine(singleSlotDispatch("sync-reject-dispatch-"),
            tinyStore, registryClient);
        PanovaJobExecutorEngine boundedEngine = fixture.engine();
        SampleJobs bean = beanContext.getBean(SampleJobs.class);
        bean.blockEntered = new CountDownLatch(1);
        bean.blockRelease = new CountDownLatch(1);

        try {
            // 2. 让第一个任务占住工作线程，继续提交直到派发队列拒绝请求
            assertThat(boundedEngine.trigger(trigger(701, "blockingJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 12_001L, "hold")).isSuccess()).isTrue();
            assertThat(bean.blockEntered.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(boundedEngine.trigger(trigger(702, "fastJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 12_002L, "queued")).isSuccess()).isTrue();

            int rejected = 0;
            for (int idx = 0; idx < 3; idx++) {
                var resp = boundedEngine.trigger(trigger(703 + idx, "fastJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                    JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 12_003L + idx, "overflow"));
                if (!resp.isSuccess()) {
                    rejected++;
                }
            }
            assertThat(rejected).isGreaterThan(0);

            // 3. 拒绝的请求立即归还名额，已受理的请求写入回调文件后再释放预留
            int accepted = 5 - rejected;
            assertThat(tinyStore.reservedCount()).isEqualTo(accepted);
            bean.blockRelease.countDown();
            waitUntilPendingCount(tinyStore, accepted);
            assertThat(tinyStore.reservedCount()).isZero();
            assertThat(boundedEngine.isCallbackBackpressureActive()).isFalse();
        } finally {
            bean.blockRelease.countDown();
            fixture.shutdown();
        }
    }

    @Test
    void retainsAndRecoversCallbackWhenStoreWriteFails() throws Exception {
        Set<Long> storeReserved = ConcurrentHashMap.newKeySet();
        PanovaJobCallbackStore failingStore = mock(PanovaJobCallbackStore.class);
        when(failingStore.reserve(anyLong())).thenAnswer(invocation -> {
            long logId = invocation.getArgument(0);
            if (storeReserved.contains(logId)) {
                return PanovaJobCallbackStore.ReservationResult.DUPLICATE;
            }
            storeReserved.add(logId);
            return PanovaJobCallbackStore.ReservationResult.RESERVED;
        });
        when(failingStore.isCapacityReached()).thenAnswer(_ -> !storeReserved.isEmpty());
        when(failingStore.reservedCount()).thenAnswer(_ -> storeReserved.size());
        when(failingStore.save(any())).thenReturn(false);
        when(failingStore.rejectedCount()).thenReturn(1L);
        when(failingStore.peekBatch(anyInt())).thenReturn(List.of());
        doAnswer(invocation -> {
            Collection<JobCallbackItemPayload> items = invocation.getArgument(0);
            for (JobCallbackItemPayload item : items) {
                if (item != null) {
                    storeReserved.remove(item.logId());
                }
            }
            return null;
        }).when(failingStore).acknowledge(any());

        AtomicBoolean remoteOnline = new AtomicBoolean(false);
        CountDownLatch offlineAttemptDone = new CountDownLatch(1);
        ConcurrentHashMap<Long, List<Integer>> delivered = new ConcurrentHashMap<>();
        PanovaJobRegistryClient flakyClient = recoveringClient(remoteOnline, offlineAttemptDone, delivered);

        PanovaJobExecutorEngine resilientEngine = new PanovaJobExecutorEngine(jobRegistry, fileLogger, failingStore,
            flakyClient, workerExecutor, dispatchExecutor, callbackExecutor, jobScheduler);
        SampleJobs bean = beanContext.getBean(SampleJobs.class);
        bean.serialLatch = new CountDownLatch(1);

        try {
            assertThat(resilientEngine.trigger(trigger(94, "fastJob", JobProtocolHeaders.GLUE_TYPE_BEAN,
                JobProtocolHeaders.BLOCK_STRATEGY_SERIAL, 0, 9801L, "disk-fail")).isSuccess()).isTrue();
            assertThat(bean.serialLatch.await(5, TimeUnit.SECONDS)).isTrue();
            waitUntilIdle(resilientEngine, 94);

            awaitJobState().atMost(Duration.ofSeconds(3))
                .untilAsserted(() -> assertThat(resilientEngine.unpersistedCallbackCount()).isOne());
            assertThat(storeReserved).containsExactly(9801L);
            assertThat(resilientEngine.isCallbackBackpressureActive()).isTrue();

            // 首次异步投递仍持有回调时，同步补发会跳过该条记录
            assertThat(offlineAttemptDone.await(3, TimeUnit.SECONDS)).isTrue();
            awaitJobState().atMost(Duration.ofSeconds(3)).until(() -> callbackExecutor.getActiveCount() == 0);
            remoteOnline.set(true);
            resilientEngine.flushPendingCallbacks();
            assertThat(resilientEngine.unpersistedCallbackCount()).isZero();
            assertThat(storeReserved).isEmpty();
            assertThat(resilientEngine.isCallbackBackpressureActive()).isFalse();
            assertThat(delivered.get(9801L)).containsExactly(PanovaJobContext.HANDLE_CODE_SUCCESS);
        } finally {
            resilientEngine.shutdown();
        }
    }

    private SingleWorkerEngine startSingleWorkerEngine(ThreadPoolTaskExecutor dispatch, PanovaJobCallbackStore store,
                                                       PanovaJobRegistryClient client) {
        SimpleAsyncTaskExecutor worker = autoConfig.panovaJobWorkerExecutor(singleWorkerProperties);
        ThreadPoolTaskExecutor callbacks = autoConfig.panovaJobCallbackExecutor();
        ThreadPoolTaskScheduler scheduler = autoConfig.panovaJobScheduler();
        dispatch.initialize();
        callbacks.initialize();
        scheduler.initialize();
        PanovaJobExecutorEngine jobEngine = autoConfig.panovaJobExecutorEngine(jobRegistry, fileLogger, store, client,
            worker, dispatch, callbacks, scheduler);
        return new SingleWorkerEngine(jobEngine, worker, dispatch, callbacks, scheduler);
    }

    private static ThreadPoolTaskExecutor singleSlotDispatch(String threadNamePrefix) {
        ThreadPoolTaskExecutor dispatch = new ThreadPoolTaskExecutor();
        dispatch.setCorePoolSize(1);
        dispatch.setMaxPoolSize(1);
        dispatch.setQueueCapacity(1);
        dispatch.setThreadNamePrefix(threadNamePrefix);
        return dispatch;
    }

    private static PanovaJobRegistryClient recoveringClient(AtomicBoolean remoteOnline, CountDownLatch offlineAttemptDone,
                                                           ConcurrentHashMap<Long, List<Integer>> delivered) {
        PanovaJobRegistryClient flakyClient = mock(PanovaJobRegistryClient.class);
        when(flakyClient.callback(anyList())).thenAnswer(invocation -> {
            if (!remoteOnline.get()) {
                offlineAttemptDone.countDown();
                return Optional.empty();
            }
            List<JobCallbackItemPayload> batch = invocation.getArgument(0);
            for (JobCallbackItemPayload item : batch) {
                delivered.computeIfAbsent(item.logId(), ignored -> new CopyOnWriteArrayList<>())
                    .add(item.handleCode());
            }
            return Optional.of(Set.of());
        });
        return flakyClient;
    }

    private static ConditionFactory awaitJobState() {
        return await().pollInSameThread().pollDelay(Duration.ZERO).pollInterval(Duration.ofMillis(20))
            .atMost(Duration.ofSeconds(5));
    }

    private static void waitUntilCallbackDelivered(ConcurrentHashMap<Long, List<Integer>> callbackCodes, long logId) {
        awaitJobState().untilAsserted(() -> assertThat(callbackCodes.get(logId)).hasSize(1));
    }

    private static void waitUntilIdle(PanovaJobExecutorEngine targetEngine, int jobId) {
        awaitJobState().until(() -> !targetEngine.isBusy(jobId));
    }

    private static void waitUntilPendingCount(PanovaJobCallbackStore store, int expected) {
        awaitJobState().untilAsserted(() -> assertThat(store.pendingCount()).isEqualTo(expected));
    }

    private static JobTriggerPayload trigger(int jobId, String handler, String glueType,
                                             String blockStrategy, int timeout, long logId, String param) {
        return new JobTriggerPayload(jobId, handler, param, blockStrategy, timeout,
            logId, System.currentTimeMillis(), glueType, null, 0L, 0, 1);
    }

    /**
     * 单并发测试使用的执行引擎及其线程池
     *
     * @param engine    执行引擎
     * @param worker    工作线程池
     * @param dispatch  派发线程池
     * @param callbacks 回调线程池
     * @param scheduler 超时调度器
     * @since 1.0.0 - 2026-07-05
     */
    private record SingleWorkerEngine(PanovaJobExecutorEngine engine, SimpleAsyncTaskExecutor worker,
                                      ThreadPoolTaskExecutor dispatch, ThreadPoolTaskExecutor callbacks,
                                      ThreadPoolTaskScheduler scheduler) {

        private void shutdown() {
            engine.shutdown();
            callbacks.shutdown();
            dispatch.shutdown();
            scheduler.shutdown();
            worker.close();
        }
    }

    /**
     * 任务注册表通过反射调用这些测试处理器和初始化钩子
     *
     * @since 1.0.0 - 2026-07-05
     */
    @SuppressWarnings("unused")
    static class SampleJobs {

        /**
         * 初始化钩子调用计数
         */
        final AtomicInteger initCount = new AtomicInteger();

        /**
         * 计数任务实际进入执行次数
         */
        final AtomicInteger countingJobRuns = new AtomicInteger();

        /**
         * 接收到的触发参数顺序记录
         */
        final List<String> paramsSeen = new CopyOnWriteArrayList<>();

        /**
         * 串行队列完成门闩
         */
        volatile CountDownLatch serialLatch = new CountDownLatch(0);

        /**
         * 阻塞任务进入通知门闩
         */
        volatile CountDownLatch blockEntered = new CountDownLatch(0);

        /**
         * 阻塞任务放行门闩
         */
        volatile CountDownLatch blockRelease = new CountDownLatch(0);

        /**
         * 忽略中断任务进入通知门闩
         */
        volatile CountDownLatch uninterruptibleEntered = new CountDownLatch(0);

        /**
         * 忽略中断任务放行门闩
         */
        volatile CountDownLatch uninterruptibleRelease = new CountDownLatch(0);

        @PanovaJob("businessFailureJob")
        void businessFailureJob() {
            throw BizException.i18n("common.field.required", "审批人");
        }

        @PanovaJob("rawFailureJob")
        void rawFailureJob() {
            throw new IllegalStateException("raw-driver-detail");
        }

        @PanovaJob(value = "fastJob", init = "onInit")
        void fastJob() {
            String param = PanovaJobContext.getJobParam();
            paramsSeen.add(param);
            PanovaJobContext.log("fastJob param={}", param);
            PanovaJobContext.handleSuccess("ok:" + param);
            serialLatch.countDown();
        }

        void onInit() {
            initCount.incrementAndGet();
        }

        @PanovaJob("blockingJob")
        void blockingJob() {
            blockEntered.countDown();
            try {
                assertThat(blockRelease.await(5, TimeUnit.SECONDS)).isTrue();
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }

        @PanovaJob("uninterruptibleJob")
        void uninterruptibleJob() {
            uninterruptibleEntered.countDown();
            long deadline = System.currentTimeMillis() + 5000L;
            while (System.currentTimeMillis() < deadline) {
                try {
                    if (uninterruptibleRelease.await(200, TimeUnit.MILLISECONDS)) {
                        return;
                    }
                } catch (InterruptedException ignored) {
                    // 模拟收到中断后仍继续运行的处理器
                }
            }
        }

        @PanovaJob("countingJob")
        void countingJob() {
            countingJobRuns.incrementAndGet();
            PanovaJobContext.handleSuccess("counted");
        }

        @PanovaJob("controlledJob")
        void controlledJob() {
            String param = PanovaJobContext.getJobParam();
            if ("a1".equals(param)) {
                blockEntered.countDown();
                try {
                    assertThat(blockRelease.await(5, TimeUnit.SECONDS)).isTrue();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            }
            paramsSeen.add(param);
            PanovaJobContext.handleSuccess("ok:" + param);
            serialLatch.countDown();
        }
    }
}
