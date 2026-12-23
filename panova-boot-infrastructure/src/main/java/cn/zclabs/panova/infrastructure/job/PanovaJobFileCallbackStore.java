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

import cn.zclabs.panova.infrastructure.job.protocol.JobCallbackItemPayload;
import cn.zclabs.panova.infrastructure.job.protocol.JobProtocolCodec;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;

/**
 * 基于本地执行器日志目录的失败回调持久化存储，落盘于 {@code <logPath>/callback-retry/<logId>.json}
 * <p>
 * 该子目录名不匹配 {@link PanovaJobFileLogger} 的 {@code YYYY-MM-DD} 过期日志清理规则，
 * 可在执行器重启后安全恢复；达到容量上限时记录错误日志并拒绝新写入，不静默删除已有记录
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
@Slf4j
public class PanovaJobFileCallbackStore implements PanovaJobCallbackStore {

    /**
     * 默认最大待补偿回调条数上限
     */
    public static final int DEFAULT_MAX_PENDING_CALLBACKS = 10_000;

    /**
     * 失败回调存储子目录名（独立于按日期清理的日志目录）
     */
    private static final String CALLBACK_DIR_NAME = "callback-retry";

    /**
     * 回调条目文件扩展名
     */
    private static final String CALLBACK_FILE_SUFFIX = ".json";

    /**
     * 临时写入文件扩展名
     */
    private static final String TEMP_FILE_SUFFIX = ".tmp";

    /**
     * 损坏文件隔离扩展名
     */
    private static final String CORRUPT_FILE_SUFFIX = ".corrupt";

    /**
     * 补偿队列按触发时间升序、同时间戳按执行记录 ID 升序排列
     */
    private static final Comparator<PendingKey> FIFO_ORDER = Comparator
        .comparingLong(PendingKey::time).thenComparingLong(PendingKey::id);

    /**
     * 只在内存保留排序键，大段执行日志仍从磁盘按批读取
     *
     * @param time 触发时间
     * @param id   执行记录 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    private record PendingKey(long time, long id) {
    }

    /**
     * 当前实例独占补偿目录，启动时恢复索引，文件写入或删除成功后才更新索引
     */
    private final NavigableSet<PendingKey> pending = new TreeSet<>(FIFO_ORDER);

    /**
     * 规范化后的回调补偿目录
     */
    private final Path callbackDir;

    /**
     * 待补偿条目容量上限
     */
    private final int maxPendingCallbacks;

    /**
     * 串行协调存储读写删与预留占位的监视器锁
     */
    private final Object storeLock = new Object();

    /**
     * 已受理但尚未落盘或尚未确认的回调执行记录 ID 预留集合
     */
    private final Set<Long> reservedLogIds = new HashSet<>();

    /**
     * 累计被拒绝的写入计数
     */
    private final AtomicLong rejectedCounter = new AtomicLong();

    /**
     * 使用默认容量上限构造持久化回调存储
     *
     * @param logPath 执行器日志根目录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public PanovaJobFileCallbackStore(String logPath) {
        this(logPath, DEFAULT_MAX_PENDING_CALLBACKS);
    }

    /**
     * 使用指定容量上限构造持久化回调存储
     *
     * @param logPath             执行器日志根目录
     * @param maxPendingCallbacks 允许保留的最大待补偿条目数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public PanovaJobFileCallbackStore(String logPath, int maxPendingCallbacks) {
        if (StringUtils.isBlank(logPath)) {
            throw new IllegalArgumentException("任务回调补偿目录不能为空");
        }
        if (maxPendingCallbacks <= 0) {
            throw new IllegalArgumentException("任务回调补偿容量上限必须大于 0");
        }
        Path logRoot = Path.of(logPath.trim()).toAbsolutePath().normalize();
        this.callbackDir = Path.of(logRoot.toString(), CALLBACK_DIR_NAME).normalize();
        if (!this.callbackDir.startsWith(logRoot) || !this.callbackDir.getParent().equals(logRoot)) {
            throw new IllegalArgumentException("非法的回调补偿目录边界");
        }
        this.maxPendingCallbacks = maxPendingCallbacks;
        restoreIndex();
    }

    /**
     * 初始化回调补偿目录
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public void initDirectories() {
        try {
            Files.createDirectories(callbackDir);
        } catch (IOException ex) {
            throw new IllegalStateException("无法创建任务回调补偿目录: %s".formatted(callbackDir), ex);
        }
    }

    @Override
    public boolean save(JobCallbackItemPayload item) {
        // 1. 校验回调条目并序列化为协议 JSON
        if (item == null || item.logId() <= 0L) {
            return false;
        }
        String json = JobProtocolCodec.toJson(item);
        if (StringUtils.isBlank(json)) {
            rejectedCounter.incrementAndGet();
            log.error("任务回调序列化失败，无法写入补偿存储: logId={}, handleCode={}",
                item.logId(), item.handleCode());
            return false;
        }

        // 2. 检查该回调是否已保存，未提前预留名额时再检查剩余容量
        synchronized (storeLock) {
            try {
                Files.createDirectories(callbackDir);
                Path targetFile = locateCallbackFile(item.logId());
                boolean alreadyExists = Files.isRegularFile(targetFile, LinkOption.NOFOLLOW_LINKS);
                if (alreadyExists) {
                    reservedLogIds.remove(item.logId());
                    return true;
                }
                boolean hadReservation = reservedLogIds.contains(item.logId());
                if (!hadReservation && pending.size() + reservedLogIds.size() >= maxPendingCallbacks) {
                    rejectedCounter.incrementAndGet();
                    log.error("任务回调补偿存储已达上限，拒绝写入新回调并保留历史记录: "
                            + "logId={}, logDateTime={}, handleCode={}, maxCapacity={}, dir={}",
                        item.logId(), item.logDateTime(), item.handleCode(), maxPendingCallbacks, callbackDir);
                    return false;
                }

                // 3. 先写临时文件，替换目标文件成功后，用待发送记录接替预留名额
                Path tempFile = Path.of(callbackDir.toString(), item.logId() + TEMP_FILE_SUFFIX).normalize();
                Files.writeString(tempFile, json, StandardCharsets.UTF_8);
                moveReplacing(tempFile, targetFile);
                pending.add(new PendingKey(item.logDateTime(), item.logId()));
                reservedLogIds.remove(item.logId());
                return true;
            } catch (IOException ex) {
                rejectedCounter.incrementAndGet();
                log.error("写入任务回调补偿文件失败: logId={}, dir={}", item.logId(), callbackDir, ex);
                return false;
            }
        }
    }

    @Override
    public List<JobCallbackItemPayload> peekBatch(int maxCount) {
        if (maxCount <= 0) {
            return List.of();
        }
        synchronized (storeLock) {
            List<JobCallbackItemPayload> batch = new ArrayList<>();
            var iterator = pending.iterator();
            while (iterator.hasNext() && batch.size() < maxCount) {
                PendingKey key = iterator.next();
                Path file = locateCallbackFile(key.id());
                try {
                    JobCallbackItemPayload item = readEntryOrIsolate(file);
                    if (item == null) {
                        iterator.remove();
                    } else {
                        batch.add(item);
                    }
                } catch (IOException ex) {
                    // 暂时不可读的文件保留在索引中，后续批次仍可重试
                    log.warn("读取待补偿回调失败: file={}", file, ex);
                }
            }
            return List.copyOf(batch);
        }
    }

    @Override
    public void acknowledge(Collection<JobCallbackItemPayload> items) {
        if (ObjectUtils.isEmpty(items)) {
            return;
        }
        synchronized (storeLock) {
            for (JobCallbackItemPayload item : items) {
                if (item == null || item.logId() <= 0L) {
                    continue;
                }
                reservedLogIds.remove(item.logId());
                Path target = locateCallbackFile(item.logId());
                try {
                    Files.deleteIfExists(target);
                    if (!pending.remove(new PendingKey(item.logDateTime(), item.logId()))) {
                        // 同一执行记录的重发可能带来不同的时间戳，确认仍以 logId 为准
                        pending.removeIf(key -> key.id() == item.logId());
                    }
                } catch (IOException ex) {
                    log.warn("删除已确认任务回调文件失败: logId={}, file={}", item.logId(), target, ex);
                }
            }
        }
    }

    @Override
    public boolean quarantine(JobCallbackItemPayload item) {
        synchronized (storeLock) {
            if (!save(item)) {
                return false;
            }
            Path source = locateCallbackFile(item.logId());
            Path copy = Path.of(callbackDir.toString(), source.getFileName() + ".unmatched");
            try {
                // 原件保留到整批确认，复制失败或进程中断仍有可重试的来源
                Files.copy(source, copy, StandardCopyOption.REPLACE_EXISTING);
                log.warn("调度中心明确拒绝该执行结果，回调已隔离: logId={}, file={}", item.logId(), copy);
                return true;
            } catch (IOException ex) {
                log.error("回调隔离失败，保留原件等待重试: logId={}", item.logId(), ex);
                return false;
            }
        }
    }

    @Override
    public int pendingCount() {
        synchronized (storeLock) {
            return pending.size();
        }
    }

    @Override
    public long rejectedCount() {
        return rejectedCounter.get();
    }

    @Override
    public boolean isCapacityReached() {
        synchronized (storeLock) {
            return pending.size() + reservedLogIds.size() >= maxPendingCallbacks;
        }
    }

    @Override
    public ReservationResult reserve(long logId) {
        if (logId <= 0L) {
            return ReservationResult.CAPACITY_FULL;
        }
        synchronized (storeLock) {
            Path targetFile = locateCallbackFile(logId);
            if (reservedLogIds.contains(logId) || Files.isRegularFile(targetFile, LinkOption.NOFOLLOW_LINKS)) {
                return ReservationResult.DUPLICATE;
            }
            if (pending.size() + reservedLogIds.size() >= maxPendingCallbacks) {
                return ReservationResult.CAPACITY_FULL;
            }
            reservedLogIds.add(logId);
            return ReservationResult.RESERVED;
        }
    }

    @Override
    public void releaseReservation(long logId) {
        if (logId <= 0L) {
            return;
        }
        synchronized (storeLock) {
            reservedLogIds.remove(logId);
        }
    }

    @Override
    public int reservedCount() {
        synchronized (storeLock) {
            return reservedLogIds.size();
        }
    }

    /**
     * 启动时恢复历史文件的顺序和占用量；目录暂时不可读时不能把容量当作零
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    private void restoreIndex() {
        initDirectories();
        try (Stream<Path> files = Files.list(callbackDir)) {
            for (Path file : files.filter(path -> path.getFileName().toString().endsWith(CALLBACK_FILE_SUFFIX))
                .filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)).toList()) {
                JobCallbackItemPayload item = readEntryOrIsolate(file);
                if (item != null) {
                    pending.add(new PendingKey(item.logDateTime(), item.logId()));
                }
            }
        } catch (IOException ex) {
            throw new IllegalStateException("无法恢复任务回调索引: " + callbackDir, ex);
        }
    }

    /**
     * 读取待确认结果；损坏的文件先隔离，再从待发队列移除
     *
     * @param file 回调文件
     * @return {@link JobCallbackItemPayload} 有效的回调，已经隔离时返回 null
     * @throws IOException 读取或隔离失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    private JobCallbackItemPayload readEntryOrIsolate(Path file) throws IOException {
        String json;
        try {
            json = Files.readString(file, StandardCharsets.UTF_8);
        } catch (CharacterCodingException ex) {
            // 编码损坏与 JSON 损坏都只影响这一条，权限或设备故障仍交给上层处理
            isolateCorruptFile(file);
            return null;
        }
        JobCallbackItemPayload item = JobProtocolCodec.fromJson(json, JobCallbackItemPayload.class);
        if (item != null && item.logId() > 0 && file.equals(locateCallbackFile(item.logId()))) {
            return item;
        }
        isolateCorruptFile(file);
        return null;
    }

    /**
     * 隔离损坏的回调文件，避免阻断后续有效回调重发
     *
     * @param file 损坏的文件路径
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    private void isolateCorruptFile(Path file) throws IOException {
        Path corruptTarget = Path.of(callbackDir.toString(), file.getFileName() + CORRUPT_FILE_SUFFIX);
        moveReplacing(file, corruptTarget);
        log.error("发现损坏的任务回调补偿文件并已隔离: source={}, isolated={}", file, corruptTarget);
    }

    /**
     * 定位并校验回调文件路径严格位于补偿目录内部
     *
     * @param logId 执行记录 ID
     * @return {@link Path} 规范化文件路径
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    private Path locateCallbackFile(long logId) {
        if (logId <= 0L) {
            throw new IllegalArgumentException("logId 必须大于 0");
        }
        Path file = Path.of(callbackDir.toString(), logId + CALLBACK_FILE_SUFFIX).normalize();
        if (!file.startsWith(callbackDir) || !file.getParent().equals(callbackDir)) {
            throw new IllegalArgumentException("非法的回调补偿文件路径边界");
        }
        return file;
    }

    /**
     * 原子覆盖移动临时文件到目标路径，文件系统不支持原子移动时退化为覆盖移动
     *
     * @param source 源路径
     * @param target 目标路径
     * @throws IOException 文件移动异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    private static void moveReplacing(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException ignored) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
