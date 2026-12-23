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

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import cn.zclabs.panova.common.enums.LogSource;
import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.infrastructure.log.LogProperties;
import cn.zclabs.panova.plugins.log.storage.api.dto.ApiLogEventDTO;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogEventDTO;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogHeaderDTO;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogApiDirection;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogResult;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 缓冲满则入队失败并节流告警
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
class LogBufferTest {

    @Test
    void offerDropsThirdEventWithoutRegistry() {
        LogProperties properties = new LogProperties();
        properties.getBuffer().setCapacity(2);
        LogBuffer buffer = new LogBuffer(properties);

        assertTrue(buffer.offer(apiEvent(1)));
        assertTrue(buffer.offer(apiEvent(2)));
        assertFalse(buffer.offer(apiEvent(3)));

        List<LogEventDTO> drained = new ArrayList<>();
        assertEquals(2, buffer.drainTo(drained, 10));
        assertEquals(2, drained.size());
    }

    /**
     * 首次丢弃立即告警，同一节流窗口内不再重复
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Test
    void firstDropWarnsImmediatelyAndThrottles() {
        LogProperties properties = new LogProperties();
        properties.getBuffer().setCapacity(1);
        LogBuffer buffer = new LogBuffer(properties);
        Logger logger = (Logger) LoggerFactory.getLogger(LogBuffer.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            assertTrue(buffer.offer(apiEvent(1)));
            assertFalse(buffer.offer(apiEvent(2)));
            assertFalse(buffer.offer(apiEvent(3)));
            long warns = appender.list.stream()
                .filter(event -> event.getFormattedMessage().contains("日志缓冲区已满"))
                .count();
            assertEquals(1, warns);
        } finally {
            logger.detachAppender(appender);
        }
    }

    private static ApiLogEventDTO apiEvent(int seq) {
        Instant now = Instant.now();
        LogHeaderDTO commonInfo = new LogHeaderDTO(UuidUtils.generateV7(), now, now, "t", null, null, null, LogSource.SYSTEM, null, null);
        return new ApiLogEventDTO(commonInfo, null, java.util.List.of(), LogApiDirection.INBOUND, now, "GET", "/p" + seq, "/p/{id}", null, 200, "200", LogResult.SUCCESS, 1, Map.of(), Map.of(), null, Map.of(), null, Map.of(), java.util.Map.of());
    }
}
