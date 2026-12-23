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

package cn.zclabs.panova.modules.system.api.enums;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 重置周期测试：周期值、周期值校验与回推日期
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */
class ResetCycleTest {

    @Test
    void periodValueFollowsEachCycle() {
        LocalDate date = LocalDate.of(2026, 10, 11);

        assertEquals("", CodeResetCycle.NONE.periodValue(date));
        assertEquals("2026", CodeResetCycle.YEAR.periodValue(date));
        assertEquals("202610", CodeResetCycle.MONTH.periodValue(date));
        assertEquals("20261011", CodeResetCycle.DAY.periodValue(date));
        assertEquals("2026W41", CodeResetCycle.WEEK.periodValue(date));
    }

    @Test
    void weekPeriodUsesIsoWeekBasedYearAtYearEdges() {
        assertEquals("2026W01", CodeResetCycle.WEEK.periodValue(LocalDate.of(2025, 12, 29)));
        assertEquals("2026W53", CodeResetCycle.WEEK.periodValue(LocalDate.of(2026, 12, 31)));
        assertEquals("2026W53", CodeResetCycle.WEEK.periodValue(LocalDate.of(2027, 1, 1)));
        assertEquals("2027W01", CodeResetCycle.WEEK.periodValue(LocalDate.of(2027, 1, 4)));
    }

    @Test
    void periodValueRoundTripsThroughReferenceDate() {
        LocalDate today = LocalDate.of(2030, 6, 15);
        for (LocalDate date : new LocalDate[] {LocalDate.of(2025, 12, 29), LocalDate.of(2026, 12, 31),
            LocalDate.of(2027, 1, 1), LocalDate.of(2024, 2, 29)}) {
            for (CodeResetCycle cycle : CodeResetCycle.values()) {
                String period = cycle.periodValue(date);
                assertTrue(cycle.isValidPeriod(period), "%s %s".formatted(cycle, period));
                assertEquals(period, cycle.periodValue(cycle.referenceDate(period, today)),
                    "%s %s".formatted(cycle, period));
            }
        }
    }

    @Test
    void referenceDateReturnsTodayForCurrentPeriodOrNone() {
        LocalDate today = LocalDate.of(2026, 10, 11);

        assertEquals(today, CodeResetCycle.NONE.referenceDate("", today));
        assertEquals(today, CodeResetCycle.MONTH.referenceDate("202610", today));
        assertEquals(LocalDate.of(2026, 9, 1), CodeResetCycle.MONTH.referenceDate("202609", today));
        assertEquals(LocalDate.of(2026, 12, 28), CodeResetCycle.WEEK.referenceDate("2026W53", today));
    }

    @Test
    void isValidPeriodRejectsMalformedAndOutOfRangeValues() {
        assertFalse(CodeResetCycle.MONTH.isValidPeriod("202613"));
        assertFalse(CodeResetCycle.MONTH.isValidPeriod("2026-10"));
        assertFalse(CodeResetCycle.DAY.isValidPeriod("20260231"));
        assertFalse(CodeResetCycle.YEAR.isValidPeriod("abcd"));
        assertFalse(CodeResetCycle.WEEK.isValidPeriod("2027W53"));
        assertFalse(CodeResetCycle.WEEK.isValidPeriod(null));
        assertTrue(CodeResetCycle.NONE.isValidPeriod(""));
        assertFalse(CodeResetCycle.NONE.isValidPeriod("2026"));
    }

    @Test
    void shanghaiMidnightMovesToNextDayPeriod() {
        ZoneId shanghai = ZoneId.of("Asia/Shanghai");
        LocalDate beforeMidnight = ZonedDateTime.of(2026, 10, 11, 23, 59, 59, 0, shanghai).toLocalDate();
        LocalDate afterMidnight = ZonedDateTime.of(2026, 10, 12, 0, 0, 0, 0, shanghai).toLocalDate();

        assertEquals("20261011", CodeResetCycle.DAY.periodValue(beforeMidnight));
        assertEquals("20261012", CodeResetCycle.DAY.periodValue(afterMidnight));
    }
}
