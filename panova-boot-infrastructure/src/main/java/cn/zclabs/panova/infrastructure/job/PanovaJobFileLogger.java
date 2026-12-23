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
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.job.protocol.JobLogChunkPayload;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.stream.Stream;

/**
 * 基于本地目录的任务执行日志文件存储，按 {@code YYYY-MM-DD/<logId>.log} 组织文件
 * <p>
 * 强制校验 {@code logId > 0}、{@code logDateTime > 0} 与规范化路径边界，防范路径穿越，
 * 并支持按保留天数清理过期日志目录
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
@Slf4j
public class PanovaJobFileLogger implements PanovaJobLogStore {

    /**
     * 日志文件扩展名
     */
    private static final String LOG_SUFFIX = ".log";

    /**
     * 单次读取返回的最大行数，避免超大日志文件占满单次响应内存
     */
    private static final int MAX_LINES_PER_CHUNK = 5000;

    /**
     * 日志并发写入分段锁数量，按 {@code logId} 散列避免内存膨胀
     */
    private static final int WRITE_LOCK_STRIPES = 64;

    /**
     * 规范化后的日志根目录
     */
    private final Path logRoot;

    /**
     * 日志保留天数（0 表示不自动清理）
     */
    private final int retentionDays;

    /**
     * 日志写入分段锁
     */
    private final Object[] writeLocks;

    /**
     * 构造本地任务日志文件存储
     *
     * @param logPath       日志根目录路径
     * @param retentionDays 日志保留天数（0 表示不清理）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public PanovaJobFileLogger(String logPath, int retentionDays) {
        if (StringUtils.isBlank(logPath)) {
            throw new IllegalArgumentException("任务日志目录不能为空");
        }
        if (retentionDays < 0) {
            throw new IllegalArgumentException("任务日志保留天数不能为负数");
        }
        this.logRoot = Path.of(logPath.trim()).toAbsolutePath().normalize();
        this.retentionDays = retentionDays;
        this.writeLocks = new Object[WRITE_LOCK_STRIPES];
        for (int index = 0; index < WRITE_LOCK_STRIPES; index++) {
            this.writeLocks[index] = new Object();
        }
    }

    /**
     * 初始化日志根目录
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public void initDirectories() {
        try {
            Files.createDirectories(logRoot);
        } catch (IOException ex) {
            throw new IllegalStateException("无法创建任务日志根目录: %s".formatted(logRoot), ex);
        }
    }

    /**
     * 计算并校验目标执行日志文件的绝对路径，确保严格位于日志根目录内部
     *
     * @param logId       执行记录 ID，必须大于 0
     * @param logDateTime 触发时间戳（毫秒），必须大于 0
     * @return {@link Path} 规范化后的安全日志路径
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public Path locateLogFile(long logId, long logDateTime) {
        // 1. 校验日志标识与触发时间戳
        if (logId <= 0L) {
            throw new IllegalArgumentException("logId 必须大于 0");
        }
        if (logDateTime <= 0L) {
            throw new IllegalArgumentException("logDateTime 必须大于 0");
        }

        // 2. 按默认时区计算日期目录并校验日志文件边界，防止路径穿越
        LocalDate day = Instant.ofEpochMilli(logDateTime).atZone(TimeZones.DEFAULT_ZONE).toLocalDate();
        String dateDirName = DateTimeFormatter.ISO_LOCAL_DATE.format(day);
        Path dayDir = Path.of(logRoot.toString(), dateDirName).normalize();
        if (!dayDir.startsWith(logRoot) || !dayDir.getParent().equals(logRoot)) {
            throw new IllegalArgumentException("非法的日志日期目录边界");
        }
        Path file = Path.of(dayDir.toString(), logId + LOG_SUFFIX).normalize();
        if (!file.startsWith(dayDir) || !file.getParent().equals(dayDir)) {
            throw new IllegalArgumentException("非法的日志文件路径边界");
        }
        return file;
    }

    @Override
    public void appendLine(long logId, long logDateTime, String line) {
        if (line == null) {
            return;
        }
        Path logFile = locateLogFile(logId, logDateTime);
        Object lock = writeLocks[Math.floorMod(logId, WRITE_LOCK_STRIPES)];
        synchronized (lock) {
            try {
                Path parent = logFile.getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                Files.writeString(logFile, line + Chars.NEWLINE, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException ex) {
                log.warn("写入任务日志失败: logId={}, file={}", logId, logFile, ex);
            }
        }
    }

    @Override
    public JobLogChunkPayload readLines(long logId, long logDateTime, int fromLineNum, boolean running) {
        // 1. 定位日志文件，文件尚未生成时按任务运行状态返回结束标志
        int effectiveFrom = Math.max(1, fromLineNum);
        Path logFile = locateLogFile(logId, logDateTime);
        if (!Files.isRegularFile(logFile, LinkOption.NOFOLLOW_LINKS)) {
            return new JobLogChunkPayload(effectiveFrom, 0, I18nUtils.getMessage("job.executor.log-file-missing"), !running);
        }

        // 2. 从起始行流式读取日志内容，单次最多读取五千行并判断是否到达文件末尾
        StringBuilder content = new StringBuilder();
        int currentLine = 0;
        int collectedCount = 0;
        boolean reachedEof = true;
        try (BufferedReader reader = Files.newBufferedReader(logFile, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                currentLine++;
                if (currentLine >= effectiveFrom) {
                    content.append(line).append(Chars.NEWLINE);
                    collectedCount++;
                    if (collectedCount >= MAX_LINES_PER_CHUNK) {
                        // 超出单次分片上限时，保留后续分页读取，由下一次请求从下一行继续
                        reachedEof = reader.readLine() == null;
                        break;
                    }
                }
            }
        } catch (IOException ex) {
            log.warn("读取任务日志失败: logId={}, fromLineNum={}", logId, effectiveFrom, ex);
            return new JobLogChunkPayload(effectiveFrom, 0, I18nUtils.getMessage("job.executor.log-read-failed"), true);
        }
        boolean end = reachedEof && !running;
        return new JobLogChunkPayload(effectiveFrom, currentLine, content.toString(), end);
    }

    @Override
    public void cleanupExpiredLogs() {
        if (retentionDays <= 0 || !Files.isDirectory(logRoot, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        LocalDate threshold = LocalDate.now(TimeZones.DEFAULT_ZONE).minusDays(retentionDays);
        try (Stream<Path> children = Files.list(logRoot)) {
            children
                .filter(path -> Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS))
                .forEach(dir -> deleteIfExpired(dir, threshold));
        } catch (IOException ex) {
            log.warn("清理过期任务日志目录失败: root={}", logRoot, ex);
        }
    }

    /**
     * 按日期目录名判断是否已过期并递归删除目录内容
     *
     * @param dir       候选日志日期目录
     * @param threshold 过期日期阈值，早于该日期的目录将被清理
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private void deleteIfExpired(Path dir, LocalDate threshold) {
        LocalDate dirDate;
        try {
            dirDate = LocalDate.parse(dir.getFileName().toString(), DateTimeFormatter.ISO_LOCAL_DATE);
        } catch (DateTimeParseException ignored) {
            return;
        }
        if (!dirDate.isBefore(threshold)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder())
                .forEach(target -> {
                    try {
                        Files.deleteIfExists(target);
                    } catch (IOException ex) {
                        log.warn("删除过期任务日志文件失败: path={}", target, ex);
                    }
                });
        } catch (IOException ex) {
            log.warn("遍历过期任务日志目录失败: dir={}", dir, ex);
        }
    }
}
