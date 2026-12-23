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
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.job.PanovaJobRegistry.RegisteredJobHandler;
import cn.zclabs.panova.infrastructure.job.protocol.*;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.scheduling.TaskScheduler;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 无 GPL 任务执行引擎，管理单任务串行队列、阻塞策略、执行超时、主动终止、运行态日志跟踪与持久化回调补偿
 * <p>
 * 仅支持 BEAN 模式；业务工作池、串行提交调度器与异步回调池彼此隔离，避免满并发时回调或下一项派发阻塞工作线程
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
@Slf4j
public class PanovaJobExecutorEngine {

    /**
     * 单批重试回调的最大条数
     */
    private static final int CALLBACK_RETRY_BATCH_SIZE = 50;

    /**
     * 单次定时补发最多发送的批次数，防止单次心跳被长队列长期占满
     */
    private static final int CALLBACK_FLUSH_MAX_BATCHES = 20;

    /**
     * 派发队列已满时，两次重试之间的间隔（毫秒）
     */
    private static final long DEFERRED_DISPATCH_RETRY_MILLIS = 50L;

    /**
     * 处理器注册表
     */
    private final PanovaJobRegistry jobRegistry;

    /**
     * 任务日志存储器
     */
    private final PanovaJobLogStore jobLogStore;

    /**
     * 失败回调持久化存储器
     */
    private final PanovaJobCallbackStore callbackStore;

    /**
     * 调度中心协议客户端
     */
    private final PanovaJobRegistryClient registryClient;

    /**
     * 业务任务执行池（生产配置为带 maxConcurrency 限制的虚拟线程执行器）
     */
    private final AsyncTaskExecutor workerExecutor;

    /**
     * 任务提交派发执行器（独立于工作池，避免占用并发名额的工作线程阻塞在提交下一任务）
     */
    private final AsyncTaskExecutor dispatchExecutor;

    /**
     * 回调投递执行器（独立于工作池，避免满并发时工作线程向同一执行器提交回调导致死锁）
     */
    private final AsyncTaskExecutor callbackExecutor;

    /**
     * 执行超时监控调度器
     */
    private final TaskScheduler taskScheduler;

    /**
     * 按任务 ID 维护的执行槽位
     */
    private final ConcurrentMap<Integer, JobSlot> jobSlots = new ConcurrentHashMap<>();

    /**
     * 当前正在执行或排队的执行记录 ID 集合，用于日志末尾标志判断
     */
    private final Set<Long> activeLogIds = ConcurrentHashMap.newKeySet();

    /**
     * 防止心跳定时重发并发重复推送同一批持久化回调
     */
    private final AtomicBoolean flushingCallbacks = new AtomicBoolean(false);

    /**
     * 因派发队列已满而等待再次提交的任务 ID 队列
     */
    private final Queue<Integer> deferredDispatchJobs = new ConcurrentLinkedQueue<>();

    /**
     * 待延迟重派发任务 ID 去重集合，避免同一任务重复入队
     */
    private final Set<Integer> deferredDispatchJobSet = ConcurrentHashMap.newKeySet();

    /**
     * 合并延迟重派发定时器，最多保留一个待触发调度任务
     */
    private final AtomicBoolean deferredDispatchScheduled = new AtomicBoolean(false);

    /**
     * 正在向调度中心投递中的执行记录 ID 集合，防止异步首投递与定时补发并发重发同一条回调
     */
    private final Set<Long> inFlightCallbackLogIds = ConcurrentHashMap.newKeySet();

    /**
     * 持久化写入失败或存储满限而暂留内存的未落盘回调映射，按 logId 保留首个终态
     */
    private final ConcurrentMap<Long, JobCallbackItemPayload> unpersistedCallbacks = new ConcurrentHashMap<>();

    /**
     * 是否已进入停机流程
     */
    private volatile boolean shuttingDown;

    /**
     * 创建无 GPL 任务执行引擎
     *
     * @param jobRegistry      处理器注册表
     * @param jobLogStore      执行日志存储器
     * @param callbackStore    失败回调持久化存储器
     * @param registryClient   调度中心协议客户端
     * @param workerExecutor   业务任务执行器
     * @param dispatchExecutor 任务派发提交执行器
     * @param callbackExecutor 回调投递执行器
     * @param taskScheduler    执行超时监控调度器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public PanovaJobExecutorEngine(PanovaJobRegistry jobRegistry,
                                   PanovaJobLogStore jobLogStore,
                                   PanovaJobCallbackStore callbackStore,
                                   PanovaJobRegistryClient registryClient,
                                   AsyncTaskExecutor workerExecutor,
                                   AsyncTaskExecutor dispatchExecutor,
                                   AsyncTaskExecutor callbackExecutor,
                                   TaskScheduler taskScheduler) {
        this.jobRegistry = jobRegistry;
        this.jobLogStore = jobLogStore;
        this.callbackStore = callbackStore;
        this.registryClient = registryClient;
        this.workerExecutor = workerExecutor;
        this.dispatchExecutor = dispatchExecutor;
        this.callbackExecutor = callbackExecutor;
        this.taskScheduler = taskScheduler;
    }

    /**
     * 检测指定任务当前是否空闲
     *
     * @param jobId 任务 ID
     * @return {@link JobProtocolResponse} 空闲返回成功，正在执行或排队中返回失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public JobProtocolResponse<String> idleBeat(int jobId) {
        JobSlot slot = jobSlots.get(jobId);
        if (slot == null) {
            return JobProtocolResponse.success();
        }
        synchronized (slot) {
            if (slot.isBusy()) {
                return JobProtocolResponse.fail(I18nUtils.getMessage("job.executor.busy"));
            }
        }
        return JobProtocolResponse.success();
    }

    /**
     * 接收调度中心下发的触发请求，校验 BEAN 模式并按阻塞策略入队或派发执行
     *
     * @param request 触发请求载荷
     * @return {@link JobProtocolResponse} 受理结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-12
     */
    public JobProtocolResponse<String> trigger(JobTriggerPayload request) {
        // 1. 校验执行器状态、请求参数、BEAN 模式、处理器及未落盘回调背压
        if (shuttingDown) {
            return JobProtocolResponse.fail(I18nUtils.getMessage("job.executor.shutting-down"));
        }
        if (request == null || request.jobId() <= 0 || request.logId() <= 0) {
            return JobProtocolResponse.fail(I18nUtils.getMessage("job.executor.trigger-request-invalid"));
        }
        if (!JobProtocolHeaders.GLUE_TYPE_BEAN.equals(request.glueType())) {
            return JobProtocolResponse.fail(I18nUtils.getMessage("job.executor.glue-unsupported", request.glueType()));
        }
        RegisteredJobHandler handler = jobRegistry.find(request.executorHandler());
        if (handler == null) {
            return JobProtocolResponse.fail(I18nUtils.getMessage("job.executor.handler-not-found", request.executorHandler()));
        }
        if (!unpersistedCallbacks.isEmpty()) {
            triggerAsyncCallbackFlush();
            return JobProtocolResponse.fail(I18nUtils.getMessage("job.executor.callback-write-blocked"));
        }

        // 2. 入队前按执行记录 ID 预留回调名额，重复触发或名额已满时拒绝请求
        PanovaJobCallbackStore.ReservationResult reservation = callbackStore.reserve(request.logId());
        if (reservation == PanovaJobCallbackStore.ReservationResult.DUPLICATE) {
            return JobProtocolResponse.fail(I18nUtils.getMessage("job.executor.trigger-duplicate", Long.toString(request.logId())));
        }
        if (reservation == PanovaJobCallbackStore.ReservationResult.CAPACITY_FULL) {
            triggerAsyncCallbackFlush();
            return JobProtocolResponse.fail(I18nUtils.getMessage("job.executor.callback-capacity-full"));
        }

        // 3. 锁住同一任务的队列，按阻塞策略决定排队、替换旧任务或拒绝本次触发
        boolean accepted = false;
        try {
            List<JobCallbackItemPayload> evictedCallbacks = List.of();
            List<Future<?>> futuresToCancel = new ArrayList<>();
            ExecutionRun toDispatch = null;
            JobSlot slot = jobSlots.computeIfAbsent(request.jobId(), ignored -> new JobSlot());
            synchronized (slot) {
                if (shuttingDown) {
                    return JobProtocolResponse.fail(I18nUtils.getMessage("job.executor.shutting-down"));
                }
                if (slot.isBusy()) {
                    String strategy = StringUtils.defaultIfBlank(
                        request.executorBlockStrategy(), JobProtocolHeaders.BLOCK_STRATEGY_SERIAL);
                    if (JobProtocolHeaders.BLOCK_STRATEGY_DISCARD_LATER.equals(strategy)) {
                        return JobProtocolResponse.fail(I18nUtils.getMessage("job.executor.discard-later"));
                    }
                    if (JobProtocolHeaders.BLOCK_STRATEGY_COVER_EARLY.equals(strategy)) {
                        evictedCallbacks = abortSlotLocked(slot, I18nUtils.getLogMessage("job.executor.covered"), futuresToCancel);
                    }
                }

                activeLogIds.add(request.logId());
                slot.pendingQueue.addLast(new QueuedTrigger(request, handler));
                if (slot.currentRun == null) {
                    toDispatch = prepareNextLocked(slot);
                }
            }

            // 4. 退出锁后取消被替换的任务并发送失败回调，再提交新任务，未受理时归还名额
            cancelFutures(futuresToCancel);
            sendCallbacksAsync(evictedCallbacks);
            if (toDispatch != null && !enqueueDispatch(slot, toDispatch, true)) {
                return JobProtocolResponse.fail(I18nUtils.getMessage("job.executor.dispatch-queue-full"));
            }
            accepted = true;
            return JobProtocolResponse.success();
        } finally {
            if (!accepted) {
                callbackStore.releaseReservation(request.logId());
            }
        }
    }

    /**
     * 终止指定任务当前正在运行和排队中的触发请求
     *
     * @param jobId 任务 ID
     * @return {@link JobProtocolResponse} 终止结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public JobProtocolResponse<String> kill(int jobId) {
        JobSlot slot = jobSlots.get(jobId);
        if (slot == null) {
            return JobProtocolResponse.success(I18nUtils.getMessage("job.executor.already-stopped"));
        }
        List<JobCallbackItemPayload> evictedCallbacks;
        List<Future<?>> futuresToCancel = new ArrayList<>();
        synchronized (slot) {
            if (!slot.isBusy()) {
                return JobProtocolResponse.success(I18nUtils.getMessage("job.executor.already-stopped"));
            }
            evictedCallbacks = abortSlotLocked(slot, I18nUtils.getLogMessage("job.executor.killed"), futuresToCancel);
        }
        cancelFutures(futuresToCancel);
        sendCallbacksAsync(evictedCallbacks);
        return JobProtocolResponse.success();
    }

    /**
     * 按起始行号读取指定执行记录的运行日志分片
     *
     * @param request 日志查询请求
     * @return {@link JobProtocolResponse} 日志分片响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public JobProtocolResponse<JobLogChunkPayload> readLog(JobLogQueryPayload request) {
        if (request == null || request.logId() <= 0 || request.logDateTime() <= 0) {
            return JobProtocolResponse.fail(I18nUtils.getMessage("job.executor.log-request-invalid"));
        }
        try {
            boolean running = activeLogIds.contains(request.logId());
            JobLogChunkPayload chunk = jobLogStore.readLines(
                request.logId(), request.logDateTime(), request.fromLineNum(), running);
            return JobProtocolResponse.success(chunk);
        } catch (IllegalArgumentException ex) {
            log.warn("读取任务日志参数无效: logId={}", request.logId(), ex);
            return JobProtocolResponse.fail(I18nUtils.getMessage("job.executor.log-read-failed"));
        }
    }

    /**
     * 判断当前回调路径是否处于饱和或异常背压状态（已占满预留/落盘容量，或存在磁盘写入失败待重投的回调）
     *
     * @return {@code boolean} 处于背压状态时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public boolean isCallbackBackpressureActive() {
        return callbackStore.isCapacityReached() || !unpersistedCallbacks.isEmpty();
    }

    /**
     * 返回当前因存储满限或磁盘故障未能落盘、暂留引擎等待补偿投递的回调条目数
     *
     * @return {@code int} 未落盘回调条数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public int unpersistedCallbackCount() {
        return unpersistedCallbacks.size();
    }

    /**
     * 补发持久化存储中待确认的失败回调与未落盘补偿回调，仅在调度中心确认接收后清理
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public void flushPendingCallbacks() {
        // 1. 同一时间只允许一次补发，先尝试将内存中的回调写入磁盘
        if (!flushingCallbacks.compareAndSet(false, true)) {
            return;
        }
        try {
            promoteUnpersistedCallbacks();

            // 2. 按批次顺序读取并投递持久化回调，远端确认后删除本地文件
            for (int batchIndex = 0; batchIndex < CALLBACK_FLUSH_MAX_BATCHES; batchIndex++) {
                List<JobCallbackItemPayload> batch = callbackStore.peekBatch(CALLBACK_RETRY_BATCH_SIZE);
                if (batch.isEmpty()) {
                    break;
                }
                List<JobCallbackItemPayload> claimable = claimInFlightCallbacks(batch);
                if (claimable.isEmpty()) {
                    break;
                }
                try {
                    if (!sendBatchSafely(claimable)) {
                        break;
                    }
                    callbackStore.acknowledge(claimable);
                    promoteUnpersistedCallbacks();
                } finally {
                    releaseInFlightCallbacks(claimable);
                }
                if (batch.size() < CALLBACK_RETRY_BATCH_SIZE) {
                    break;
                }
            }

            // 3. 持久化目录暂不可写但远端恢复时，直接补发内存暂留的未落盘回调
            flushUnpersistedCallbacks();
        } finally {
            flushingCallbacks.set(false);
        }
    }

    /**
     * 判断指定任务是否处于运行或排队状态
     *
     * @param jobId 任务 ID
     * @return {@code boolean} 忙碌时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public boolean isBusy(int jobId) {
        JobSlot slot = jobSlots.get(jobId);
        if (slot == null) {
            return false;
        }
        synchronized (slot) {
            return slot.isBusy();
        }
    }

    /**
     * 停机清理：拒绝新任务、中断排队和运行中的任务、调用处理器销毁方法并尽可能补发回调
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public void shutdown() {
        // 1. 进入停机状态并清空待重派发队列
        shuttingDown = true;
        deferredDispatchJobs.clear();
        deferredDispatchJobSet.clear();
        List<JobCallbackItemPayload> allEvicted = new ArrayList<>();
        List<Future<?>> futuresToCancel = new ArrayList<>();

        // 2. 中止各槽位运行中与排队中的任务，并调用已初始化处理器的销毁钩子
        for (JobSlot slot : jobSlots.values()) {
            RegisteredJobHandler toDestroy = null;
            synchronized (slot) {
                if (slot.isBusy()) {
                    allEvicted.addAll(abortSlotLocked(slot, I18nUtils.getLogMessage("job.executor.shutdown-interrupted"), futuresToCancel));
                }
                if (slot.initializedHandler != null) {
                    toDestroy = slot.initializedHandler;
                    slot.initializedHandler = null;
                }
            }
            if (toDestroy != null) {
                try {
                    toDestroy.invokeDestroy();
                } catch (Throwable ex) {
                    log.warn("执行器处理器销毁钩子异常: handler={}", toDestroy.name(), ex);
                }
            }
        }

        // 3. 取消任务句柄并补发全部待确认回调
        cancelFutures(futuresToCancel);
        if (!allEvicted.isEmpty()) {
            sendCallbacksAsync(allEvicted);
        }
        flushPendingCallbacks();
    }

    /**
     * 在槽位锁内出队下一条触发请求并建立运行实例，但不直接向工作池阻塞提交
     *
     * @param slot 目标任务槽位
     * @return {@link ExecutionRun} 待派发运行实例，队列为空或正在停机时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private ExecutionRun prepareNextLocked(JobSlot slot) {
        if (shuttingDown || slot.currentRun != null) {
            return null;
        }
        QueuedTrigger next = slot.pendingQueue.pollFirst();
        if (next == null) {
            return null;
        }
        ExecutionRun run = new ExecutionRun(next.trigger(), next.handler());
        slot.currentRun = run;
        int timeoutSeconds = next.trigger().executorTimeout();
        if (timeoutSeconds > 0 && taskScheduler != null) {
            run.timeoutFuture = taskScheduler.schedule(
                () -> handleTimeout(slot, run),
                Instant.now().plusSeconds(timeoutSeconds));
        }
        return run;
    }

    /**
     * 退出任务锁后提交派发，避免等待期间占用锁或工作线程
     * 派发队列已满时，已受理的任务进入重试队列
     *
     * @param slot                目标任务槽位
     * @param run                 待派发运行实例
     * @param rejectSynchronously true 表示来自同步触发入口，被拒绝时由调用方返回失败响应，同时继续推进队列后续任务
     * @return {@code boolean} 受理入队返回 true，派发队列满或停机拒绝返回 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    private boolean enqueueDispatch(JobSlot slot, ExecutionRun run, boolean rejectSynchronously) {
        // 1. 向专用派发执行器提交运行实例
        try {
            dispatchExecutor.submit(() -> submitToWorker(slot, run));
            return true;
        } catch (RuntimeException ex) {
            // 2. 同步触发入口被拒绝时释放当前槽位并推进后续排队任务，异步推进被拒绝时转入延迟重派发
            if (rejectSynchronously) {
                ExecutionRun nextRun = null;
                synchronized (slot) {
                    if (run.timeoutFuture != null) {
                        run.timeoutFuture.cancel(false);
                    }
                    if (slot.currentRun == run) {
                        slot.currentRun = null;
                    }
                    run.state = RunState.EXITED;
                    activeLogIds.remove(run.trigger.logId());
                    run.callbackReported.set(true);
                    if (!shuttingDown) {
                        nextRun = prepareNextLocked(slot);
                    }
                }
                if (nextRun != null) {
                    deferOrFailDispatch(slot, nextRun, ex);
                }
                return false;
            }
            deferOrFailDispatch(slot, run, ex);
            return false;
        }
    }

    /**
     * 派发队列已满时稍后重试，执行器正在停机时结束该任务的当前执行和排队请求
     *
     * @param slot  目标任务槽位
     * @param run   受影响运行实例
     * @param cause 派发拒绝异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    private void deferOrFailDispatch(JobSlot slot, ExecutionRun run, RuntimeException cause) {
        // 1. 停机时中止槽位全部任务，否则将等待派发的运行实例标为待重派发
        List<JobCallbackItemPayload> abortedCallbacks = List.of();
        List<Future<?>> futuresToCancel = new ArrayList<>();
        Integer deferredJobId = null;
        synchronized (slot) {
            if (shuttingDown) {
                abortedCallbacks = abortSlotLocked(
                    slot, I18nUtils.getLogMessage("job.executor.dispatch-failed",
                        StringUtils.defaultIfBlank(cause.getMessage(), I18nUtils.getLogMessage("job.executor.shutting-down"))), futuresToCancel);
            } else if (slot.currentRun == run
                && run.state == RunState.QUEUED_FOR_DISPATCH
                && !run.aborted
                && !run.timedOut) {
                run.state = RunState.WAITING_DISPATCH;
                deferredJobId = run.trigger.jobId();
            }
        }

        // 2. 在槽位锁外取消任务、发送失败回调或登记延迟重派发定时器
        cancelFutures(futuresToCancel);
        if (!abortedCallbacks.isEmpty()) {
            sendCallbacksAsync(abortedCallbacks);
        }
        if (deferredJobId != null) {
            registerDeferredDispatch(deferredJobId);
            scheduleDeferredDispatchRetry();
        }
    }

    /**
     * 登记等待重派发的任务 ID（按任务粒度去重，避免重复入队）
     *
     * @param jobId 任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private void registerDeferredDispatch(int jobId) {
        if (deferredDispatchJobSet.add(jobId)) {
            deferredDispatchJobs.offer(jobId);
        }
    }

    /**
     * 派发队列已满时只安排一次延迟检查，避免多个任务同时反复重试
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    private void scheduleDeferredDispatchRetry() {
        if (shuttingDown || taskScheduler == null || deferredDispatchJobs.isEmpty()) {
            return;
        }
        if (!deferredDispatchScheduled.compareAndSet(false, true)) {
            return;
        }
        try {
            taskScheduler.schedule(() -> {
                deferredDispatchScheduled.set(false);
                drainDeferredDispatches();
            }, Instant.now().plusMillis(DEFERRED_DISPATCH_RETRY_MILLIS));
        } catch (RuntimeException ex) {
            deferredDispatchScheduled.set(false);
            log.warn("延迟重派发调度失败: remainingJobs={}", deferredDispatchJobs.size(), ex);
        }
    }

    /**
     * 将等待重派发的任务逐个重新提交到派发队列，若队列仍满则立即恢复等待态并预约下一次检查
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private void drainDeferredDispatches() {
        while (!shuttingDown) {
            // 1. 取出待重派发任务并校验槽位当前实例仍处于等待派发状态
            Integer jobId = deferredDispatchJobs.poll();
            if (jobId == null) {
                return;
            }
            deferredDispatchJobSet.remove(jobId);
            JobSlot slot = jobSlots.get(jobId);
            if (slot == null) {
                continue;
            }
            ExecutionRun waitingRun;
            synchronized (slot) {
                ExecutionRun current = slot.currentRun;
                if (shuttingDown
                    || current == null
                    || current.state != RunState.WAITING_DISPATCH
                    || current.aborted
                    || current.timedOut) {
                    continue;
                }
                current.state = RunState.QUEUED_FOR_DISPATCH;
                waitingRun = current;
            }

            // 2. 重新提交到派发执行器，若队列仍满则恢复等待状态并预约下次重试
            try {
                dispatchExecutor.submit(() -> submitToWorker(slot, waitingRun));
            } catch (RuntimeException ex) {
                List<JobCallbackItemPayload> shutdownCallbacks = List.of();
                List<Future<?>> futuresToCancel = new ArrayList<>();
                boolean reQueued = false;
                synchronized (slot) {
                    if (shuttingDown) {
                        shutdownCallbacks = abortSlotLocked(
                            slot, I18nUtils.getLogMessage("job.executor.dispatch-failed",
                                StringUtils.defaultIfBlank(ex.getMessage(), I18nUtils.getLogMessage("job.executor.shutting-down"))), futuresToCancel);
                    } else if (slot.currentRun == waitingRun
                        && waitingRun.state == RunState.QUEUED_FOR_DISPATCH
                        && !waitingRun.aborted
                        && !waitingRun.timedOut) {
                        waitingRun.state = RunState.WAITING_DISPATCH;
                        reQueued = true;
                    }
                }
                cancelFutures(futuresToCancel);
                if (!shutdownCallbacks.isEmpty()) {
                    sendCallbacksAsync(shutdownCallbacks);
                }
                if (reQueued) {
                    registerDeferredDispatch(jobId);
                    scheduleDeferredDispatchRetry();
                    return;
                }
            }
        }
    }

    /**
     * 运行在独立派发线程中，等待工作池并发名额并提交业务方法执行，完成后尝试唤醒延迟等待的任务
     *
     * @param slot 目标任务槽位
     * @param run  运行实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private void submitToWorker(JobSlot slot, ExecutionRun run) {
        try {
            // 1. 向工作池提交任务并关联取消句柄，期间若已被取消或超时则立即中断
            synchronized (slot) {
                if (shuttingDown || run.state != RunState.QUEUED_FOR_DISPATCH) {
                    return;
                }
            }
            try {
                Future<?> future = workerExecutor.submit(() -> executeRun(slot, run));
                boolean cancelSubmitted = false;
                synchronized (slot) {
                    run.taskFuture = future;
                    if (run.state == RunState.CANCELLED_BEFORE_START || run.aborted || run.timedOut || shuttingDown) {
                        cancelSubmitted = true;
                    } else if (run.state == RunState.QUEUED_FOR_DISPATCH) {
                        run.state = RunState.SUBMITTED;
                    }
                }
                if (cancelSubmitted) {
                    future.cancel(true);
                }
            } catch (RuntimeException ex) {
                // 2. 工作池拒绝提交时生成失败回调并继续推进槽位下一条排队任务
                JobCallbackItemPayload failureCallback;
                ExecutionRun nextRun = null;
                synchronized (slot) {
                    if (run.timeoutFuture != null) {
                        run.timeoutFuture.cancel(false);
                    }
                    run.state = RunState.EXITED;
                    failureCallback = claimCallbackLocked(run, PanovaJobContext.HANDLE_CODE_FAIL,
                        I18nUtils.getLogMessage("job.executor.dispatch-failed", ex.getMessage()));
                    if (slot.currentRun == run) {
                        slot.currentRun = null;
                        nextRun = prepareNextLocked(slot);
                    }
                }
                if (failureCallback != null) {
                    sendCallbacksAsync(List.of(failureCallback));
                }
                if (nextRun != null) {
                    enqueueDispatch(slot, nextRun, false);
                }
            }
        } finally {
            drainDeferredDispatches();
        }
    }

    /**
     * 在槽位锁内清空排队触发并标记当前运行实例中止；若业务线程仍在运行则保留槽位占用直到其实际退出
     *
     * @param slot            目标任务槽位
     * @param reason          中断原因
     * @param futuresToCancel 收集需要在锁外取消的任务句柄
     * @return {@link List} 需要立即回报调度中心的失败回调条目
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private List<JobCallbackItemPayload> abortSlotLocked(JobSlot slot, String reason,
                                                         List<Future<?>> futuresToCancel) {
        // 1. 标记当前运行实例中止并认领回调，尚未进入业务执行时直接清空槽位
        List<JobCallbackItemPayload> callbacks = new ArrayList<>();
        ExecutionRun running = slot.currentRun;
        if (running != null) {
            running.aborted = true;
            running.abortReason = reason;
            if (running.timeoutFuture != null) {
                running.timeoutFuture.cancel(false);
            }
            if (running.taskFuture != null) {
                futuresToCancel.add(running.taskFuture);
            }
            JobCallbackItemPayload runningCallback = claimCallbackLocked(
                running, PanovaJobContext.HANDLE_CODE_FAIL, reason);
            if (runningCallback != null) {
                callbacks.add(runningCallback);
            }
            if (running.state == RunState.QUEUED_FOR_DISPATCH
                || running.state == RunState.WAITING_DISPATCH
                || running.state == RunState.SUBMITTED) {
                running.state = RunState.CANCELLED_BEFORE_START;
                slot.currentRun = null;
            }
        }

        // 2. 清空排队队列并为每条已受理请求生成失败回调
        while (!slot.pendingQueue.isEmpty()) {
            JobTriggerPayload evicted = slot.pendingQueue.removeFirst().trigger();
            activeLogIds.remove(evicted.logId());
            callbacks.add(new JobCallbackItemPayload(
                evicted.logId(), evicted.logDateTime(), PanovaJobContext.HANDLE_CODE_FAIL, reason));
        }
        return callbacks;
    }

    /**
     * 超时只上报一次，已经开始执行的任务需等线程退出后才允许下一次执行
     *
     * @param slot 任务槽位
     * @param run  执行实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private void handleTimeout(JobSlot slot, ExecutionRun run) {
        // 1. 在槽位锁内标记超时并认领超时回调，尚未启动业务执行时释放槽位并准备下一任务
        Future<?> futureToCancel;
        JobCallbackItemPayload timeoutCallback;
        ExecutionRun nextRun = null;
        synchronized (slot) {
            if (run.state == RunState.EXITED || run.state == RunState.CANCELLED_BEFORE_START) {
                return;
            }
            run.timedOut = true;
            futureToCancel = run.taskFuture;
            String timeoutMsg = I18nUtils.getLogMessage("job.executor.timeout", run.trigger.executorTimeout());
            timeoutCallback = claimCallbackLocked(run, PanovaJobContext.HANDLE_CODE_TIMEOUT, timeoutMsg);
            if (run.state == RunState.QUEUED_FOR_DISPATCH
                || run.state == RunState.WAITING_DISPATCH
                || run.state == RunState.SUBMITTED) {
                run.state = RunState.CANCELLED_BEFORE_START;
                if (slot.currentRun == run) {
                    slot.currentRun = null;
                    nextRun = prepareNextLocked(slot);
                }
            }
        }

        // 2. 在槽位锁外中断执行线程、异步投递超时回调并派发下一任务
        if (futureToCancel != null) {
            futureToCancel.cancel(true);
        }
        if (timeoutCallback != null) {
            sendCallbacksAsync(List.of(timeoutCallback));
        }
        if (nextRun != null) {
            enqueueDispatch(slot, nextRun, false);
        }
    }

    /**
     * 实际执行单个触发请求：检查未启动前是否已取消、绑定上下文、调用处理器并最终释放槽位
     *
     * @param slot 任务槽位
     * @param run  本次执行实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private void executeRun(JobSlot slot, ExecutionRun run) {
        // 1. 启动前核对是否已被取消、超时或停机，若已中止则上报回调并推进下一任务
        JobCallbackItemPayload earlyCallback = null;
        ExecutionRun earlyNext = null;
        boolean shouldExecute = false;
        synchronized (slot) {
            if (run.state == RunState.CANCELLED_BEFORE_START || run.aborted || run.timedOut || shuttingDown) {
                if (run.timeoutFuture != null) {
                    run.timeoutFuture.cancel(false);
                }
                run.state = RunState.EXITED;
                earlyCallback = claimCallbackLocked(run,
                    run.timedOut ? PanovaJobContext.HANDLE_CODE_TIMEOUT : PanovaJobContext.HANDLE_CODE_FAIL,
                    formatAbortOrTimeoutMessage(run));
                if (slot.currentRun == run) {
                    slot.currentRun = null;
                    earlyNext = prepareNextLocked(slot);
                }
            } else {
                run.state = RunState.RUNNING;
                shouldExecute = true;
            }
        }
        if (!shouldExecute) {
            if (earlyCallback != null) {
                sendCallbacksAsync(List.of(earlyCallback));
            }
            if (earlyNext != null) {
                enqueueDispatch(slot, earlyNext, false);
            }
            return;
        }

        // 2. 构建并绑定当前线程的 PanovaJobContext，将日志输出定向到本地日志文件
        JobTriggerPayload trigger = run.trigger;
        PanovaJobContext context = new PanovaJobContext(
            trigger.jobId(),
            trigger.executorParams(),
            trigger.logId(),
            trigger.logDateTime(),
            null,
            trigger.broadcastIndex(),
            trigger.broadcastTotal(),
            line -> {
                if (trigger.logId() > 0 && trigger.logDateTime() > 0) {
                    jobLogStore.appendLine(trigger.logId(), trigger.logDateTime(), line);
                }
            });
        PanovaJobContext.set(context);
        try {
            // 3. 首次运行该处理器时调用可选 init 钩子，随后执行任务方法
            if (slot.initializedHandler != run.handler) {
                run.handler.invokeInit();
                slot.initializedHandler = run.handler;
            }
            PanovaJobContext.log(I18nUtils.getLogMessage("job.executor.execution-started", run.handler.name()));
            run.handler.invokeExecute();
            PanovaJobContext.log(I18nUtils.getLogMessage("job.executor.execution-finished", Integer.toString(context.getHandleCode())));
        } catch (Throwable ex) {
            PanovaJobContext.log(ex);
            if (!run.timedOut && !run.aborted && context.getHandleCode() == PanovaJobContext.HANDLE_CODE_SUCCESS) {
                PanovaJobContext.handleFail(ex instanceof BizException bizException
                    ? I18nUtils.getMessage(bizException, I18nUtils.LOG_LOCALE)
                    : I18nUtils.getLogMessage("job.executor.execution-failed", ex.getMessage()));
            }
        } finally {
            // 4. 清理超时定时器与线程上下文，并在业务线程退出后完成收尾回调与下一任务派发
            if (run.timeoutFuture != null) {
                run.timeoutFuture.cancel(false);
            }
            boolean interrupted = Thread.interrupted();
            PanovaJobContext.clear();
            finishRun(slot, run, context, interrupted);
        }
    }

    /**
     * 在业务方法实际退出后发送尚未上报的结果回调，并释放槽位派发下一次排队触发
     *
     * @param slot        任务槽位
     * @param run         结束的执行实例
     * @param context     执行上下文结果
     * @param interrupted 业务线程退出时是否带有中断标记
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private void finishRun(JobSlot slot, ExecutionRun run, PanovaJobContext context, boolean interrupted) {
        // 1. 在槽位锁内汇总最终结果码、认领回调并准备下一条排队任务
        JobCallbackItemPayload callbackToSend;
        ExecutionRun nextRun = null;
        synchronized (slot) {
            int code;
            String msg;
            if (run.timedOut) {
                code = PanovaJobContext.HANDLE_CODE_TIMEOUT;
                msg = I18nUtils.getLogMessage("job.executor.timeout", run.trigger.executorTimeout());
            } else if (run.aborted) {
                code = PanovaJobContext.HANDLE_CODE_FAIL;
                msg = StringUtils.defaultIfBlank(run.abortReason, I18nUtils.getLogMessage("job.executor.aborted"));
            } else if (interrupted && context.getHandleCode() == PanovaJobContext.HANDLE_CODE_SUCCESS) {
                code = PanovaJobContext.HANDLE_CODE_FAIL;
                msg = I18nUtils.getLogMessage("job.executor.interrupted");
            } else {
                code = context.getHandleCode();
                msg = context.getHandleMsg();
            }
            run.state = RunState.EXITED;
            callbackToSend = claimCallbackLocked(run, code, msg);
            if (slot.currentRun == run) {
                slot.currentRun = null;
                nextRun = prepareNextLocked(slot);
            }
        }

        // 2. 在槽位锁外异步投递结果回调并提交下一任务
        if (callbackToSend != null) {
            sendCallbacksAsync(List.of(callbackToSend));
        }
        if (nextRun != null) {
            enqueueDispatch(slot, nextRun, false);
        }
    }

    /**
     * 认领单次执行的结果回调发送权，保证正常结束、超时、强杀或覆盖至多仅上报一次
     *
     * @param run  运行实例
     * @param code 结果码
     * @param msg  结果说明
     * @return {@link JobCallbackItemPayload} 首次生成的回调，已生成过时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private JobCallbackItemPayload claimCallbackLocked(ExecutionRun run, int code, String msg) {
        activeLogIds.remove(run.trigger.logId());
        if (run.callbackReported.compareAndSet(false, true)) {
            return new JobCallbackItemPayload(run.trigger.logId(), run.trigger.logDateTime(), code, msg);
        }
        return null;
    }

    /**
     * 构造提前取消场景的结果说明
     *
     * @param run 运行实例
     * @return {@link String} 结果说明文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private static String formatAbortOrTimeoutMessage(ExecutionRun run) {
        if (run.timedOut) {
            return I18nUtils.getLogMessage("job.executor.timeout", run.trigger.executorTimeout());
        }
        return StringUtils.defaultIfBlank(run.abortReason, I18nUtils.getLogMessage("job.executor.aborted"));
    }

    /**
     * 在槽位锁外取消任务 Future 列表
     *
     * @param futures 待取消句柄集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private static void cancelFutures(List<Future<?>> futures) {
        for (Future<?> future : futures) {
            if (future != null) {
                future.cancel(true);
            }
        }
    }

    /**
     * 先将终态结果可靠写入持久化存储（从受理预留原子转为落盘文件）再异步投递，调度中心确认后删除本地文件；
     * 若真实磁盘写入失败，则保留内存待重投集合与既有容量预留，并通过接收背压阻断后续任务进入
     *
     * @param items 待发送的回调明细
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private void sendCallbacksAsync(List<JobCallbackItemPayload> items) {
        if (ObjectUtils.isEmpty(items)) {
            return;
        }

        // 1. 逐条写入持久化回调存储，落盘失败时转入内存待重投集合并触发接收背压
        List<JobCallbackItemPayload> persistedItems = new ArrayList<>(items.size());
        List<JobCallbackItemPayload> unpersistedItems = new ArrayList<>();
        for (JobCallbackItemPayload item : items) {
            if (item == null || item.logId() <= 0L) {
                continue;
            }
            if (callbackStore.save(item)) {
                persistedItems.add(item);
            } else {
                unpersistedCallbacks.putIfAbsent(item.logId(), item);
                unpersistedItems.add(item);
                log.error("任务回调持久化失败，已保留待重投并触发接收背压: logId={}, handleCode={}, unpersistedCount={}, rejectedCount={}",
                    item.logId(), item.handleCode(), unpersistedCallbacks.size(), callbackStore.rejectedCount());
            }
        }
        if (persistedItems.isEmpty() && unpersistedItems.isEmpty()) {
            return;
        }

        // 2. 停机时同步投递，正常运行时交由专用回调池异步投递
        if (shuttingDown) {
            deliverCallbacks(persistedItems, unpersistedItems);
            return;
        }
        try {
            callbackExecutor.submit(() -> {
                if (!shuttingDown) {
                    deliverCallbacks(persistedItems, unpersistedItems);
                }
            });
        } catch (RuntimeException ex) {
            log.warn("回调异步投递队列已饱和，结果已进入补偿流程等待后续补发: persisted={}, unpersisted={}",
                persistedItems.size(), unpersistedItems.size(), ex);
        }
    }

    /**
     * 在非停机场景下通过专用回调池异步触发一次待补偿队列补发
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private void triggerAsyncCallbackFlush() {
        if (shuttingDown || callbackExecutor == null) {
            return;
        }
        try {
            callbackExecutor.submit(() -> {
                if (!shuttingDown) {
                    flushPendingCallbacks();
                }
            });
        } catch (RuntimeException ex) {
            log.debug("触发回调异步补发被拒绝，将在下次心跳重试", ex);
        }
    }

    /**
     * 向调度中心投递已落盘或未落盘的回调批次，并按最终发送结果清理本地记录或保留重试来源
     *
     * @param persistedItems   已成功落盘的回调列表
     * @param unpersistedItems 未能落盘、暂留内存等待投递的回调列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    private void deliverCallbacks(List<JobCallbackItemPayload> persistedItems,
                                  List<JobCallbackItemPayload> unpersistedItems) {
        if (!persistedItems.isEmpty()) {
            deliverPersistedBatch(persistedItems);
        }
        if (!unpersistedItems.isEmpty()) {
            deliverUnpersistedBatch(unpersistedItems);
        }
    }

    /**
     * 投递已落盘回调批次：发送前加占防并发重复，调度中心返回 true 后立即清理对应持久化记录并尝试转存溢出条目
     *
     * @param items 已落盘的回调列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private void deliverPersistedBatch(List<JobCallbackItemPayload> items) {
        List<JobCallbackItemPayload> claimable = claimInFlightCallbacks(items);
        if (claimable.isEmpty()) {
            return;
        }
        try {
            if (sendBatchSafely(claimable)) {
                callbackStore.acknowledge(claimable);
                promoteUnpersistedCallbacks();
            }
        } finally {
            releaseInFlightCallbacks(claimable);
        }
    }

    /**
     * 投递未能落盘的回调批次：发送成功则清理内存保留并释放对应占位/文件，失败时尝试在磁盘恢复后转存落盘
     *
     * @param items 未落盘回调列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private void deliverUnpersistedBatch(List<JobCallbackItemPayload> items) {
        // 1. 认领未在发送中的回调批次，防止与定时补发并发重复投递
        List<JobCallbackItemPayload> claimable = claimInFlightCallbacks(items);
        if (claimable.isEmpty()) {
            return;
        }

        // 2. 投递成功后移除内存保留并释放预留名额，投递失败时尝试转存落盘
        try {
            if (sendBatchSafely(claimable)) {
                for (JobCallbackItemPayload item : claimable) {
                    unpersistedCallbacks.remove(item.logId(), item);
                }
                callbackStore.acknowledge(claimable);
            } else {
                for (JobCallbackItemPayload item : claimable) {
                    if (unpersistedCallbacks.containsKey(item.logId()) && callbackStore.save(item)) {
                        unpersistedCallbacks.remove(item.logId(), item);
                    }
                }
            }
        } finally {
            releaseInFlightCallbacks(claimable);
        }
    }

    /**
     * 尝试将在内存暂留的未落盘回调写入持久化存储（每条记录在受理时已持有各自预留名额）
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private void promoteUnpersistedCallbacks() {
        if (unpersistedCallbacks.isEmpty()) {
            return;
        }
        List<JobCallbackItemPayload> claimable = claimInFlightCallbacks(List.copyOf(unpersistedCallbacks.values()));
        if (claimable.isEmpty()) {
            return;
        }
        try {
            for (JobCallbackItemPayload item : claimable) {
                if (unpersistedCallbacks.containsKey(item.logId()) && callbackStore.save(item)) {
                    unpersistedCallbacks.remove(item.logId(), item);
                }
            }
        } finally {
            releaseInFlightCallbacks(claimable);
        }
    }

    /**
     * 在持久化存储持续不可写但远端恢复时，补发尚未落盘的内存保留回调
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private void flushUnpersistedCallbacks() {
        if (unpersistedCallbacks.isEmpty()) {
            return;
        }
        List<JobCallbackItemPayload> batch = unpersistedCallbacks.values().stream()
            .limit(CALLBACK_RETRY_BATCH_SIZE)
            .toList();
        deliverUnpersistedBatch(batch);
    }

    /**
     * 认领当前未在发送中的回调执行记录，避免与心跳补发并发发送同一 logId
     *
     * @param items 候选回调列表
     * @return {@link List} 本次成功占用的回调子集
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private List<JobCallbackItemPayload> claimInFlightCallbacks(List<JobCallbackItemPayload> items) {
        List<JobCallbackItemPayload> claimed = new ArrayList<>(items.size());
        for (JobCallbackItemPayload item : items) {
            if (item != null && item.logId() > 0L && inFlightCallbackLogIds.add(item.logId())) {
                claimed.add(item);
            }
        }
        return claimed;
    }

    /**
     * 释放已完成本次投递尝试的回调执行记录占用标记
     *
     * @param items 已完成尝试的回调列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private void releaseInFlightCallbacks(List<JobCallbackItemPayload> items) {
        for (JobCallbackItemPayload item : items) {
            if (item != null && item.logId() > 0L) {
                inFlightCallbackLogIds.remove(item.logId());
            }
        }
    }

    /**
     * 安全调用调度中心回调接口，将运行时异常统一归并成失败状态以便持久化保留等待重发
     *
     * @param batch 待发送回调批次
     * @return {@code boolean} 调度中心确认接收返回 true，否则返回 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private boolean sendBatchSafely(List<JobCallbackItemPayload> batch) {
        try {
            Optional<Set<Long>> response = registryClient.callback(batch);
            if (response.isEmpty()) {
                return false;
            }
            Set<Long> unmatched = response.get();
            return batch.stream().filter(item -> unmatched.contains(item.logId())).allMatch(callbackStore::quarantine);
        } catch (RuntimeException ex) {
            log.warn("发送任务回调批次失败: batchSize={}", batch.size(), ex);
            return false;
        }
    }

    /**
     * 等待排队的触发条目
     *
     * @param trigger 触发载荷
     * @param handler 已匹配的任务处理器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private record QueuedTrigger(JobTriggerPayload trigger, RegisteredJobHandler handler) {
    }

    /**
     * 单次执行实例生命周期状态
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private enum RunState {
        /**
         * 已占位待派发线程向工作池提交
         */
        QUEUED_FOR_DISPATCH,

        /**
         * 派发队列已满，等待下次重试
         */
        WAITING_DISPATCH,

        /**
         * 已提交至工作池，等待工作线程进入业务方法
         */
        SUBMITTED,

        /**
         * 正在执行业务处理器方法
         */
        RUNNING,

        /**
         * 尚未进入业务处理器即被超时、强杀、覆盖或停机取消
         */
        CANCELLED_BEFORE_START,

        /**
         * 业务执行线程已完全退出
         */
        EXITED
    }

    /**
     * 单个任务 ID 对应的串行队列与当前执行态
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private static final class JobSlot {

        /**
         * 待执行队列
         */
        private final Deque<QueuedTrigger> pendingQueue = new ArrayDeque<>();

        /**
         * 当前正在占槽或执行中的实例
         */
        private ExecutionRun currentRun;

        /**
         * 当前槽位已完成初始化钩子的处理器
         */
        private volatile RegisteredJobHandler initializedHandler;

        /**
         * 判断当前槽位是否处于运行或排队状态
         *
         * @return {@code boolean} 忙碌时返回 true
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-05
         */
        private boolean isBusy() {
            return currentRun != null || !pendingQueue.isEmpty();
        }
    }

    /**
     * 单次任务触发对应的运行实例
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private static final class ExecutionRun {

        /**
         * 本次触发参数
         */
        private final JobTriggerPayload trigger;

        /**
         * 目标处理器条目
         */
        private final RegisteredJobHandler handler;

        /**
         * 保证单次执行仅发送一次结果回调的原子标记
         */
        private final AtomicBoolean callbackReported = new AtomicBoolean(false);

        /**
         * 实例运行状态，在所属槽位锁内流转
         */
        private RunState state = RunState.QUEUED_FOR_DISPATCH;

        /**
         * 异步执行句柄
         */
        private volatile Future<?> taskFuture;

        /**
         * 超时监控任务句柄
         */
        private volatile ScheduledFuture<?> timeoutFuture;

        /**
         * 是否因执行超时被中止
         */
        private volatile boolean timedOut;

        /**
         * 是否被主动终止、覆盖或停机中断
         */
        private volatile boolean aborted;

        /**
         * 中断原因说明
         */
        private volatile String abortReason;

        /**
         * 构造运行实例
         *
         * @param trigger 触发载荷
         * @param handler 任务处理器条目
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-05
         */
        private ExecutionRun(JobTriggerPayload trigger, RegisteredJobHandler handler) {
            this.trigger = trigger;
            this.handler = handler;
        }
    }
}
