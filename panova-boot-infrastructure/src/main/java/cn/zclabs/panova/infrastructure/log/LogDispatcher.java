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

import cn.zclabs.panova.infrastructure.log.writer.LogBuffer;
import cn.zclabs.panova.infrastructure.log.writer.LogFallbackAppender;
import cn.zclabs.panova.plugins.log.storage.api.LogStorage;
import cn.zclabs.panova.plugins.log.storage.api.dto.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 分发日志事件，操作日志同步写入，其余日志经内存缓冲交给 LogWriteWorker 批量写入
 * 事务提交时机由 OperationLogRecorder 控制；存储不可用、写入失败或缓冲满时尝试备用通道
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LogDispatcher {

    private final LogBuffer logBuffer;
    private final LogFallbackAppender fallbackAppender;

    private final ObjectProvider<LogStorage> logStorageProvider;

    /**
     * 同步写入一条操作日志
     *
     * @param event 操作日志
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public void dispatchOperation(OperationLogEventDTO event) {
        dispatchOperations(List.of(event));
    }

    /**
     * 同步批量写入已构造的操作记录，调用方负责确定事务提交时机
     * 未启用存储插件或写入抛出运行时异常时转交备用日志通道
     *
     * @param events 已冻结的操作记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public void dispatchOperations(List<OperationLogEventDTO> events) {
        if (events.isEmpty()) {
            return;
        }
        try {
            LogStorage storage = logStorageProvider.getIfAvailable();
            if (storage == null) {
                events.forEach(fallbackAppender::append);
                return;
            }
            storage.writeAll(new ArrayList<>(events));
        } catch (RuntimeException ex) {
            log.warn("操作日志写入失败，写入回退文件", ex);
            events.forEach(fallbackAppender::append);
        }
    }

    /**
     * 投递接口日志到缓冲
     *
     * @param event 接口日志
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public void dispatchApi(ApiLogEventDTO event) {
        offerOrFallback(event);
    }

    /**
     * 投递异常日志到缓冲
     *
     * @param event 异常日志
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public void dispatchException(ExceptionLogEventDTO event) {
        offerOrFallback(event);
    }

    /**
     * 投递登录日志到缓冲
     *
     * @param event 登录日志
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public void dispatchLogin(LoginLogEventDTO event) {
        offerOrFallback(event);
    }

    /**
     * 尝试将事件入队，缓冲满时交给备用日志通道，不在本方法等待数据库写入
     *
     * @param event 日志事件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    private void offerOrFallback(LogEventDTO event) {
        if (!logBuffer.offer(event)) {
            fallbackAppender.append(event);
        }
    }
}
