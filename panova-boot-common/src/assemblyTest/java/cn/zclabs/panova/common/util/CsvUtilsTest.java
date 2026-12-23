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

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link CsvUtils} 值格式化、公式注入防御和 RFC 4180 转义单元测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
class CsvUtilsTest {

    @Test
    void formatsTemporalAndDecimalValuesConsistently() {
        assertThat(CsvUtils.formatValue(null)).isEmpty();
        assertThat(CsvUtils.formatValue(new BigDecimal("1E+5"))).isEqualTo("100000");
        assertThat(CsvUtils.formatValue(new BigDecimal("-50.25"))).isEqualTo("-50.25");
        assertThat(CsvUtils.formatValue(LocalDate.of(2026, 12, 13))).isEqualTo("2026-12-13");
        assertThat(CsvUtils.formatValue(LocalTime.of(9, 5, 3))).isEqualTo("09:05:03");
        assertThat(CsvUtils.formatValue(LocalDateTime.of(2026, 12, 13, 9, 30, 0)))
            .isEqualTo("2026-12-13 09:30:00");
        assertThat(CsvUtils.formatValue(Instant.parse("2026-12-13T01:30:00Z")))
            .isEqualTo("2026-12-13 09:30:00");
        assertThat(CsvUtils.formatValue(LocalDateTime.of(2026, 12, 13, 1, 30, 0).atOffset(ZoneOffset.UTC)))
            .isEqualTo("2026-12-13 09:30:00");
    }

    @Test
    void protectsFormulaStringsWhileKeepingNumericSigns() {
        assertThat(CsvUtils.escapeCell((Object) null)).isEmpty();
        assertThat(CsvUtils.escapeCell(new BigDecimal("-50.25"))).isEqualTo("-50.25");
        assertThat(CsvUtils.escapeCell(-42)).isEqualTo("-42");

        assertThat(CsvUtils.escapeCell("=SUM(A1)")).isEqualTo("'=SUM(A1)");
        assertThat(CsvUtils.escapeCell("+123")).isEqualTo("'+123");
        assertThat(CsvUtils.escapeCell("-1+1")).isEqualTo("'-1+1");
        assertThat(CsvUtils.escapeCell("@cmd")).isEqualTo("'@cmd");
        assertThat(CsvUtils.escapeCell("\tabc")).isEqualTo("'\tabc");
        assertThat(CsvUtils.escapeCell("\rabc")).isEqualTo("\"'\\rabc\"".replace("\\r", "\r"));
        assertThat(CsvUtils.escapeCell("=SUM(A1), \"特价\""))
            .isEqualTo("\"'=SUM(A1), \"\"特价\"\"\"");
    }

    @Test
    void joinsRowWithMixedCellTypes() {
        assertThat(CsvUtils.joinRow(null)).isEmpty();
        assertThat(CsvUtils.joinRow(List.of())).isEmpty();

        String line = CsvUtils.joinRow(List.of(
            "SO-01",
            new BigDecimal("-50.25"),
            "=SUM(A1), \"特价\"",
            LocalDateTime.of(2026, 12, 13, 9, 30, 0)
        ));
        assertThat(line).isEqualTo("SO-01,-50.25,\"'=SUM(A1), \"\"特价\"\"\",2026-12-13 09:30:00");
    }
}
