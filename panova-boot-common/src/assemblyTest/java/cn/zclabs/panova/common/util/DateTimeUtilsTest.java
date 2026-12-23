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

package cn.zclabs.panova.common.util;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 共用时间转换保留日志毫秒上限、时区和空值语义
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-11
 */
class DateTimeUtilsTest {

    @Test
    void elapsedMillisKeepsPrecisionAndSaturatesBothLimits() {
        Instant start = Instant.parse("2026-09-13T00:00:00Z");
        assertEquals(1234, DateTimeUtils.elapsedMillisAsInt(start, start.plusMillis(1234)));
        assertEquals(-1, DateTimeUtils.elapsedMillisAsInt(start, start.minusMillis(1)));
        assertEquals(Integer.MAX_VALUE, DateTimeUtils.elapsedMillisAsInt(start, start.plusMillis(Integer.MAX_VALUE)));
        assertEquals(Integer.MAX_VALUE, DateTimeUtils.elapsedMillisAsInt(start, start.plusMillis((long) Integer.MAX_VALUE + 1)));
        assertEquals(Integer.MIN_VALUE, DateTimeUtils.elapsedMillisAsInt(start, start.minusMillis((long) Integer.MAX_VALUE + 2)));
    }

    @Test
    void localTimeConversionPreservesExplicitZoneAndNull() {
        LocalDateTime local = LocalDateTime.of(2026, 9, 13, 8, 0);
        assertEquals(Instant.parse("2026-09-13T00:00:00Z"), DateTimeUtils.toInstant(local, ZoneOffset.ofHours(8)));
        assertEquals(local.atZone(ZoneId.systemDefault()).toInstant(), DateTimeUtils.toInstant(local, null));
        assertNull(DateTimeUtils.toInstant(null, ZoneOffset.UTC));
    }
    @Test
    void sharedCalendarFormatsPreserveSeparatorsAndLeapDay() {
        YearMonth month = YearMonth.of(2026, 2);
        LocalDate leapDay = LocalDate.of(2024, 2, 29);
        assertEquals("202602", month.format(DateTimeUtils.COMPACT_YEAR_MONTH_FORMATTER));
        assertEquals("20240229", leapDay.format(DateTimeUtils.COMPACT_DATE_FORMATTER));
        assertEquals(month, YearMonth.parse("202602", DateTimeUtils.COMPACT_YEAR_MONTH_FORMATTER));
        assertEquals(leapDay, LocalDate.parse("20240229", DateTimeUtils.COMPACT_DATE_FORMATTER));
    }

    @Test
    void endOfDayStopsAtTheLastMicrosecond() {
        LocalDate date = LocalDate.of(2026, 10, 31);
        assertEquals(LocalDateTime.of(2026, 10, 31, 23, 59, 59, 999_999_000), DateTimeUtils.endOfDay(date));
        assertNull(DateTimeUtils.endOfDay(null));
    }
}
