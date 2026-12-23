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

package cn.zclabs.panova.modules.system.domain.enums;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.temporal.ChronoField;
import java.time.temporal.IsoFields;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 日期格式测试：输出、位数、覆盖的日期字段与周格式判断
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */
class CodeDateFormatTest {

    @Test
    void formatsEveryPattern() {
        LocalDate date = LocalDate.of(2026, 3, 5);

        assertEquals("2026", CodeDateFormat.YYYY.format(date));
        assertEquals("26", CodeDateFormat.YY.format(date));
        assertEquals("03", CodeDateFormat.MM.format(date));
        assertEquals("05", CodeDateFormat.DD.format(date));
        assertEquals("202603", CodeDateFormat.YYYYMM.format(date));
        assertEquals("2603", CodeDateFormat.YYMM.format(date));
        assertEquals("20260305", CodeDateFormat.YYYYMMDD.format(date));
        assertEquals("260305", CodeDateFormat.YYMMDD.format(date));
    }

    @Test
    void weekFormatsUseIsoWeekBasedYear() {
        LocalDate date = LocalDate.of(2027, 1, 1);

        assertEquals("2026", CodeDateFormat.WEEK_YEAR.format(date));
        assertEquals("26", CodeDateFormat.WEEK_YEAR2.format(date));
        assertEquals("53", CodeDateFormat.WEEK.format(date));
    }

    @Test
    void lengthMatchesFormattedOutput() {
        LocalDate date = LocalDate.of(2026, 12, 31);
        for (CodeDateFormat format : CodeDateFormat.values()) {
            assertEquals(format.length(), format.format(date).length(), format.name());
        }
    }

    @Test
    void fieldsDescribeCoveredDateParts() {
        assertEquals(Set.of(ChronoField.YEAR), CodeDateFormat.YY.fields());
        assertTrue(CodeDateFormat.YYYYMMDD.fields().containsAll(
            Set.of(ChronoField.YEAR, ChronoField.MONTH_OF_YEAR, ChronoField.DAY_OF_MONTH)));
        assertEquals(Set.of(IsoFields.WEEK_OF_WEEK_BASED_YEAR), CodeDateFormat.WEEK.fields());
    }

    @Test
    void weekOnlyIsTrueOnlyForWeekFormats() {
        assertTrue(CodeDateFormat.WEEK_YEAR.weekOnly());
        assertTrue(CodeDateFormat.WEEK_YEAR2.weekOnly());
        assertTrue(CodeDateFormat.WEEK.weekOnly());
        assertFalse(CodeDateFormat.YYYYMMDD.weekOnly());
        assertFalse(CodeDateFormat.MM.weekOnly());
    }

    @Test
    void fromCodeFindsByWireCode() {
        assertEquals(CodeDateFormat.YYYYMM, CodeDateFormat.fromCode("yyyyMM").orElseThrow());
        assertEquals(CodeDateFormat.WEEK, CodeDateFormat.fromCode("WEEK").orElseThrow());
        assertTrue(CodeDateFormat.fromCode("bogus").isEmpty());
    }
}
