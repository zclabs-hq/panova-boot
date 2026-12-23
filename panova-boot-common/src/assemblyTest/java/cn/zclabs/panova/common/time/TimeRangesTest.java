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

package cn.zclabs.panova.common.time;

import cn.zclabs.panova.common.exception.BizException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 半开时间区间读取与校验测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
class TimeRangesTest {

    /**
     * 测试区间的起点
     */
    private static final Instant START = Instant.parse("2026-12-01T00:00:00Z");

    /**
     * 测试区间的终点
     */
    private static final Instant END = Instant.parse("2026-12-02T00:00:00Z");

    @Test
    void readsStartAndEndSafelyAcrossNullOrPartialLists() {
        assertNull(TimeRanges.start(null));
        assertNull(TimeRanges.end(null));
        assertNull(TimeRanges.at(List.of(START), -1));
        assertNull(TimeRanges.at(List.of(START), 1));

        List<Instant> partial = List.of(START);
        assertEquals(START, TimeRanges.start(partial));
        assertNull(TimeRanges.end(partial));

        List<Instant> full = List.of(START, END);
        assertEquals(START, TimeRanges.start(full));
        assertEquals(END, TimeRanges.end(full));
    }

    @Test
    void acceptsEmptySingleSidedAndOrderedHalfOpenRanges() {
        assertDoesNotThrow(() -> TimeRanges.validateHalfOpen(null));
        assertDoesNotThrow(() -> TimeRanges.validateHalfOpen(List.of()));
        assertDoesNotThrow(() -> TimeRanges.validateHalfOpen(List.of(START)));
        assertDoesNotThrow(() -> TimeRanges.validateHalfOpen(Arrays.asList(START, null)));
        assertDoesNotThrow(() -> TimeRanges.validateHalfOpen(Arrays.asList(null, END)));
        assertDoesNotThrow(() -> TimeRanges.validateHalfOpen(List.of(START, END)));
    }

    @Test
    void rejectsMoreThanTwoElementsEqualBoundsAndInvertedBounds() {
        List<Instant> tooMany = List.of(START, END, END.plusSeconds(60));
        BizException tooManyEx = assertThrows(BizException.class, () -> TimeRanges.validateHalfOpen(tooMany));
        assertEquals("common.time-range.invalid", tooManyEx.getMessageKey());

        List<Instant> equalBounds = List.of(START, START);
        BizException equalEx = assertThrows(BizException.class, () -> TimeRanges.validateHalfOpen(equalBounds));
        assertEquals("common.time-range.invalid", equalEx.getMessageKey());

        List<Instant> inverted = List.of(END, START);
        BizException customEx = assertThrows(BizException.class,
            () -> TimeRanges.validateHalfOpen(inverted, "log.query.range.invalid"));
        assertEquals("log.query.range.invalid", customEx.getMessageKey());
    }
}
