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

import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogEventDTO;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;

/**
 * 将未写入存储的事件发送到 PANOVA_LOG_FALLBACK 日志通道，实际文件与落盘策略由日志配置决定
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@Slf4j
@Component
public class LogFallbackAppender {

    /**
     * 备用事件的独立日志通道，预期由日志配置路由到 log-fallback.jsonl
     */
    private static final Logger FALLBACK = LoggerFactory.getLogger("PANOVA_LOG_FALLBACK");

    /**
     * 将单个非空事件序列化为 JSON 并发送到备用通道，序列化失败只记录错误
     *
     * @param event 日志事件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public void append(LogEventDTO event) {
        try {
            String json = JsonUtils.toJson(Map.of("type", event.type().name(), "event", event));
            if (json == null) {
                log.error("log-fallback.jsonl 序列化失败, type={}", event.type());
                return;
            }
            FALLBACK.info(json);
        } catch (RuntimeException ex) {
            log.error("log-fallback.jsonl 序列化失败, type={}", event.type(), ex);
        }
    }

    /**
     * 批量落到 log-fallback.jsonl
     *
     * @param events 日志事件集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public void appendAll(Collection<? extends LogEventDTO> events) {
        if (events == null) {
            return;
        }
        events.forEach(this::append);
    }
}
