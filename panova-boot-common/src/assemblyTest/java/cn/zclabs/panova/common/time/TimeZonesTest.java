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

import org.junit.jupiter.api.Test;

import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 时间点换算、旧缓存缺字段和夏令时日界
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-11
 */
class TimeZonesTest {

    /**
     * 同一个时间点在上海和纽约只改变偏移表示，六位小数还在
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @Test
    void sameInstantKeepsPrecisionAcrossZones() {
        Instant instant = Instant.parse("2026-09-23T02:00:00.123456Z");
        assertEquals("2026-09-23T10:00:00.123456+08:00", TimeZones.formatOffset(instant, TimeZones.DEFAULT_ZONE));
        assertEquals("2026-09-22T22:00:00.123456-04:00",
            TimeZones.formatOffset(instant, ZoneId.of("America/New_York")));
        assertEquals(instant, TimeZones.parseInstant("2026-09-23T10:00:00.123456+08:00"));
        String historical = TimeZones.formatOffset(Instant.parse("1900-01-01T00:00:00Z"), TimeZones.DEFAULT_ZONE);
        assertEquals(Instant.parse("1900-01-01T00:00:00Z"), TimeZones.parseInstant(historical));
    }

    /**
     * 没有偏移的日期时间不能当成时间点
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @Test
    void datetimeWithoutOffsetIsRejected() {
        assertThrows(DateTimeParseException.class, () -> TimeZones.parseInstant("2026-09-23T10:00:00"));
    }

    /**
     * 目录按 ID 精确匹配；US/Eastern 在 JDK 列表里就接受，短名和偏移量不接受
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @Test
    void catalogMatchesZoneIdsExactly() {
        assertTrue(TimeZones.isSupportedZoneId("Asia/Shanghai"));
        assertTrue(TimeZones.isSupportedZoneId("UTC"));
        assertTrue(TimeZones.isSupportedZoneId("US/Eastern"));
        assertTrue(TimeZones.availableZoneIds().contains("Asia/Shanghai"));
        assertFalse(TimeZones.isSupportedZoneId("+08:00"));
        assertFalse(TimeZones.isSupportedZoneId("GMT+8"));
        assertFalse(TimeZones.isSupportedZoneId("EST"));
        assertFalse(TimeZones.isSupportedZoneId("SystemV/EST5"));
        assertFalse(TimeZones.availableZoneIds().contains("Etc/GMT-8"));
        assertEquals(TimeZones.DEFAULT_ZONE, TimeZones.zoneOf(TimeZones.DEFAULT_ID));
        assertThrows(DateTimeException.class, () -> TimeZones.zoneOf("not-a-zone"));
    }

    /**
     * 夏令时切换日的下一天零点按当地规则重算，春令时差 23 小时，秋令时差 25 小时
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @Test
    void calendarDayUsesNextLocalMidnightAcrossDst() {
        ZoneId newYork = ZoneId.of("America/New_York");
        LocalDate spring = LocalDate.of(2026, 3, 8);
        Instant springStart = spring.atStartOfDay(newYork).toInstant();
        Instant springNext = spring.plusDays(1).atStartOfDay(newYork).toInstant();
        assertEquals(ZoneOffset.ofHours(-5), newYork.getRules().getOffset(springStart));
        assertEquals(ZoneOffset.ofHours(-4), newYork.getRules().getOffset(springNext));
        assertEquals(Duration.ofHours(23), Duration.between(springStart, springNext));

        LocalDate autumn = LocalDate.of(2026, 11, 1);
        Instant autumnStart = autumn.atStartOfDay(newYork).toInstant();
        Instant autumnNext = autumn.plusDays(1).atStartOfDay(newYork).toInstant();
        assertEquals(ZoneOffset.ofHours(-4), newYork.getRules().getOffset(autumnStart));
        assertEquals(ZoneOffset.ofHours(-5), newYork.getRules().getOffset(autumnNext));
        assertEquals(Duration.ofHours(25), Duration.between(autumnStart, autumnNext));
    }

    /**
     * 同一时刻在日期变更线两侧落到不同的本地日期
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @Test
    void localDateDependsOnZoneNotOnViewerDefault() {
        Instant instant = Instant.parse("2026-09-23T12:00:00Z");
        assertEquals(LocalDate.of(2026, 9, 24), LocalDate.ofInstant(instant, ZoneId.of("Pacific/Kiritimati")));
        assertEquals(LocalDate.of(2026, 9, 23), LocalDate.ofInstant(instant, ZoneId.of("Pacific/Pago_Pago")));
        assertEquals(LocalDate.of(2026, 9, 23), LocalDate.ofInstant(instant, TimeZones.DEFAULT_ZONE));
    }
}
