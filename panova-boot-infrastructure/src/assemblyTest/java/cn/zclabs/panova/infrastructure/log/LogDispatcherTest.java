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

package cn.zclabs.panova.infrastructure.log;

import cn.zclabs.panova.common.enums.LogSource;
import cn.zclabs.panova.common.enums.OperationType;
import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.infrastructure.log.writer.LogBuffer;
import cn.zclabs.panova.infrastructure.log.writer.LogFallbackAppender;
import cn.zclabs.panova.plugins.log.storage.api.LogStorage;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogEventDTO;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogHeaderDTO;
import cn.zclabs.panova.plugins.log.storage.api.dto.LoginLogEventDTO;
import cn.zclabs.panova.plugins.log.storage.api.dto.OperationLogEventDTO;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogLoginAction;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 缓冲满时落到 log-fallback.jsonl；未启用存储插件或写入失败时，操作日志同样落到该文件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
@ExtendWith(MockitoExtension.class)
class LogDispatcherTest {

    @Mock
    private LogStorage storage;

    @Mock
    private LogFallbackAppender fallbackAppender;

    @Test
    void fullBufferFallsBackInsteadOfDropping() {
        LogProperties properties = new LogProperties();
        properties.getBuffer().setCapacity(1);
        LogBuffer buffer = new LogBuffer(properties);
        LogDispatcher recorder = new LogDispatcher(buffer, fallbackAppender, provider(null));

        recorder.dispatchLogin(loginEvent(1));
        verify(fallbackAppender, never()).append(any());
        recorder.dispatchLogin(loginEvent(2));
        verify(fallbackAppender).append(any(LogEventDTO.class));
    }

    @Test
    void missingStorageFallsBackOnSyncOperation() {
        LogDispatcher recorder = new LogDispatcher(new LogBuffer(new LogProperties()), fallbackAppender,
            provider(null));
        OperationLogEventDTO event = operationEvent();
        recorder.dispatchOperation(event);
        verify(fallbackAppender).append(event);
        verifyNoInteractions(storage);
    }

    @Test
    void registeredStorageWritesOperation() {
        LogDispatcher recorder = new LogDispatcher(new LogBuffer(new LogProperties()), fallbackAppender,
            provider(storage));
        OperationLogEventDTO event = operationEvent();
        recorder.dispatchOperation(event);
        verify(storage).writeAll(List.of(event));
        verify(fallbackAppender, never()).append(any());
    }

    @Test
    void storageFailureFallsBackOnSyncOperation() {
        doThrow(new IllegalStateException("db down")).when(storage).writeAll(any());
        LogDispatcher recorder = new LogDispatcher(new LogBuffer(new LogProperties()), fallbackAppender,
            provider(storage));
        OperationLogEventDTO event = operationEvent();
        recorder.dispatchOperation(event);
        verify(fallbackAppender).append(event);
    }

    /**
     * 构造日志存储来源，传入空值时模拟未启用存储插件
     *
     * @param storage 日志存储，可为空
     * @return {@link ObjectProvider} 日志存储来源
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private static ObjectProvider<LogStorage> provider(LogStorage storage) {
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        if (storage != null) {
            beans.addBean("logStorage", storage);
        }
        return beans.getBeanProvider(LogStorage.class);
    }

    private static LoginLogEventDTO loginEvent(int seq) {
        Instant now = Instant.now();
        LogHeaderDTO header = new LogHeaderDTO(UuidUtils.generateV7(), now, now, "t", null, null, null, LogSource.WEB,
            "1.1.1.1", null);
        return new LoginLogEventDTO(
            header, (long) seq, 1L, "a", LogLoginAction.LOGIN, LogResult.SUCCESS, null, "ua", "PC", null, Map.of());
    }

    private static OperationLogEventDTO operationEvent() {
        Instant now = Instant.now();
        LogHeaderDTO header = new LogHeaderDTO(UuidUtils.generateV7(), now, now, "t", null, null, null, LogSource.WEB,
            "1.1.1.1", null);
        return new OperationLogEventDTO(header, "1", null, OperationType.UPDATE, "更新用户", null, null, null, Map.of());
    }
}
