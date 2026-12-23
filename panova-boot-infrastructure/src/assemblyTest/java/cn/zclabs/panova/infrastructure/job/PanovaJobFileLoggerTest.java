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

import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.infrastructure.i18n.I18nTestSupport;
import cn.zclabs.panova.infrastructure.job.protocol.JobLogChunkPayload;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.i18n.LocaleContextHolder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证 {@link PanovaJobFileLogger} 的日志写入、按行分片读取、防穿越校验与过期目录清理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
class PanovaJobFileLoggerTest {

    /**
     * 临时日志根目录
     */
    @TempDir
    private Path logRoot;

    @BeforeEach
    void initializeMessages() {
        I18nTestSupport.initialize();
    }

    @Test
    void localizesMissingLogNoticeWithoutChangingStoredContent() {
        PanovaJobFileLogger logger = new PanovaJobFileLogger(logRoot.toString(), 7);
        logger.initDirectories();
        long triggerTime = System.currentTimeMillis();
        try {
            LocaleContextHolder.setLocale(Locale.US);
            assertThat(logger.readLines(991L, triggerTime, 1, false).logContent())
                .isEqualTo("The log file has not been created or has been removed");
            LocaleContextHolder.setLocale(Locale.SIMPLIFIED_CHINESE);
            assertThat(logger.readLines(991L, triggerTime, 1, false).logContent())
                .isEqualTo("日志文件尚未生成或已被清理");
            logger.appendLine(991L, triggerTime, "原始诊断 raw detail");
            LocaleContextHolder.setLocale(Locale.US);
            assertThat(logger.readLines(991L, triggerTime, 1, false).logContent())
                .contains("原始诊断 raw detail");
        } finally {
            LocaleContextHolder.resetLocaleContext();
        }
    }

    @Test
    void appendsAndReadsLinesWithRunningAndCompletedEndFlags() {
        PanovaJobFileLogger logger = new PanovaJobFileLogger(logRoot.toString(), 7);
        logger.initDirectories();

        long triggerAt = ZonedDateTime.of(2026, 11, 24, 10, 0, 0, 0, TimeZones.DEFAULT_ZONE)
            .toInstant().toEpochMilli();
        logger.appendLine(1001L, triggerAt, "line one");
        logger.appendLine(1001L, triggerAt, "line two");
        logger.appendLine(1001L, triggerAt, "line three");

        JobLogChunkPayload whileRunning = logger.readLines(1001L, triggerAt, 1, true);
        assertThat(whileRunning.fromLineNum()).isEqualTo(1);
        assertThat(whileRunning.toLineNum()).isEqualTo(3);
        assertThat(whileRunning.logContent()).isEqualTo("line one\nline two\nline three\n");
        assertThat(whileRunning.isEnd()).isFalse();

        JobLogChunkPayload incremental = logger.readLines(1001L, triggerAt, 3, false);
        assertThat(incremental.fromLineNum()).isEqualTo(3);
        assertThat(incremental.toLineNum()).isEqualTo(3);
        assertThat(incremental.logContent()).isEqualTo("line three\n");
        assertThat(incremental.isEnd()).isTrue();

        JobLogChunkPayload pastEnd = logger.readLines(1001L, triggerAt, 4, false);
        assertThat(pastEnd.fromLineNum()).isEqualTo(4);
        assertThat(pastEnd.toLineNum()).isEqualTo(3);
        assertThat(pastEnd.logContent()).isEmpty();
        assertThat(pastEnd.isEnd()).isTrue();

        JobLogChunkPayload missingFile = logger.readLines(9999L, triggerAt, 1, false);
        assertThat(missingFile.toLineNum()).isZero();
        assertThat(missingFile.isEnd()).isTrue();
    }

    @Test
    void rejectsNonPositiveLogIdOrTimestamp() {
        PanovaJobFileLogger logger = new PanovaJobFileLogger(logRoot.toString(), 7);
        assertThatThrownBy(() -> logger.locateLogFile(0L, 1000L))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> logger.locateLogFile(-5L, 1000L))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> logger.locateLogFile(1L, 0L))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> logger.locateLogFile(1L, -10L))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void cleansExpiredDateDirectoriesWhilePreservingRecentAndNonDateFolders() throws IOException {
        PanovaJobFileLogger logger = new PanovaJobFileLogger(logRoot.toString(), 3);
        logger.initDirectories();

        LocalDate today = LocalDate.now(TimeZones.DEFAULT_ZONE);
        Path expiredDir = Path.of(logRoot.toString(), DateTimeFormatter.ISO_LOCAL_DATE.format(today.minusDays(5)));
        Path boundaryDir = Path.of(logRoot.toString(), DateTimeFormatter.ISO_LOCAL_DATE.format(today.minusDays(3)));
        Path recentDir = Path.of(logRoot.toString(), DateTimeFormatter.ISO_LOCAL_DATE.format(today.minusDays(1)));
        Path unrelatedDir = Path.of(logRoot.toString(), "manual-notes");

        Files.createDirectories(expiredDir);
        Files.writeString(Path.of(expiredDir.toString(), "10.log"), "old");
        Files.createDirectories(boundaryDir);
        Files.writeString(Path.of(boundaryDir.toString(), "11.log"), "boundary");
        Files.createDirectories(recentDir);
        Files.writeString(Path.of(recentDir.toString(), "12.log"), "recent");
        Files.createDirectories(unrelatedDir);

        logger.cleanupExpiredLogs();

        assertThat(expiredDir).doesNotExist();
        assertThat(boundaryDir).exists();
        assertThat(recentDir).exists();
        assertThat(unrelatedDir).exists();
    }
}
