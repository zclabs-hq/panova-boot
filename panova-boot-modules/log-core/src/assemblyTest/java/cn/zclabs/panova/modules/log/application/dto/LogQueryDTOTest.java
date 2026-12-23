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

package cn.zclabs.panova.modules.log.application.dto;

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.UuidUtils;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 日志查询默认时间范围与跨度校验
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
class LogQueryDTOTest {

    /**
     * 缺省补齐为结束时间往前 7 天
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Test
    void applyDefaultRangeFillsSevenDays() {
        LogQueryDTO query = new LogQueryDTO();
        Instant before = Instant.now();
        query.applyDefaultRange();
        Instant after = Instant.now();

        assertTrue(!query.getRecordedAt().get(1).isBefore(before) && !query.getRecordedAt().get(1).isAfter(after.plusSeconds(1)));
        assertEquals(7, ChronoUnit.DAYS.between(query.getRecordedAt().get(0), query.getRecordedAt().get(1)));
    }

    /**
     * 只传起点时补齐当前时刻为终点
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Test
    void applyDefaultRangeFillsMissingEnd() {
        LogQueryDTO query = new LogQueryDTO();
        Instant from = Instant.now().minus(3, ChronoUnit.DAYS);
        query.setRecordedAt(List.of(from));
        Instant before = Instant.now();
        query.applyDefaultRange();
        Instant after = Instant.now();

        assertEquals(from, query.getRecordedAt().get(0));
        assertTrue(!query.getRecordedAt().get(1).isBefore(before) && !query.getRecordedAt().get(1).isAfter(after.plusSeconds(1)));
    }

    /**
     * 起点晚于终点时拒绝
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Test
    void applyDefaultRangeRejectsInvertedRange() {
        LogQueryDTO query = new LogQueryDTO();
        Instant now = Instant.now();
        query.setRecordedAt(List.of(now, now.minus(1, ChronoUnit.DAYS)));

        BizException exception = assertThrows(BizException.class, query::applyDefaultRange);
        assertEquals("log.query.range.invalid", exception.getMessageKey());
    }

    /**
     * 跨度超过 90 天时拒绝
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Test
    void applyDefaultRangeRejectsRangeOverNinetyDays() {
        LogQueryDTO query = new LogQueryDTO();
        Instant to = Instant.now();
        query.setRecordedAt(List.of(to.minus(91, ChronoUnit.DAYS), to));

        BizException exception = assertThrows(BizException.class, query::applyDefaultRange);
        assertEquals("log.query.range.too-long", exception.getMessageKey());
    }

    /**
     * 超过两项时拒绝，避免把多个时间窗塞进同一字段
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Test
    void applyDefaultRangeRejectsMoreThanTwoInstants() {
        LogQueryDTO query = new LogQueryDTO();
        Instant now = Instant.now();
        query.setRecordedAt(List.of(now.minus(2, ChronoUnit.DAYS), now.minus(1, ChronoUnit.DAYS), now));

        BizException exception = assertThrows(BizException.class, query::applyDefaultRange);
        assertEquals("log.query.range.invalid", exception.getMessageKey());
    }
    @Test
    void rejectsEmptyWindowAndFractionPastLimit() {
        LogQueryDTO query = new LogQueryDTO();
        Instant end = Instant.parse("2026-09-22T00:00:00Z");
        query.setRecordedAt(List.of(end, end));
        assertThrows(BizException.class, query::applyDefaultRange);
        query.setRecordedAt(List.of(end.minus(90, ChronoUnit.DAYS).minusNanos(1), end));
        assertThrows(BizException.class, query::applyDefaultRange);
        query.setRecordedAt(List.of(end.minus(90, ChronoUnit.DAYS), end));
        query.applyDefaultRange();
        assertEquals(end, query.getRecordedAt().get(1));
    }

    /**
     * 日志详情只接受 UUIDv7；空 ID 交给必填约束处理
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Test
    void detailIdRequiresUuidV7() {
        LogRecordQueryDTO query = new LogRecordQueryDTO();
        assertTrue(query.isIdVersionValid());
        query.setId(UUID.fromString("550e8400-e29b-41d4-a716-446655440000"));
        assertTrue(!query.isIdVersionValid());
        query.setId(UuidUtils.generateV7());
        assertTrue(query.isIdVersionValid());
    }

}
