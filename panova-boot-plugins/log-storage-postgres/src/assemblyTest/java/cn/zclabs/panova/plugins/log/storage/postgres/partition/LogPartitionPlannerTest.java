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

package cn.zclabs.panova.plugins.log.storage.postgres.partition;

import cn.zclabs.panova.plugins.log.storage.postgres.enums.PartitionGranularity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import cn.zclabs.panova.plugins.log.storage.postgres.partition.LogPartitionPlanner.PartitionDefinition;

/**
 * 分区规划按 UTC 算名称和边界
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-17
 */
class LogPartitionPlannerTest {

    /**
     * 月分区提前 3 个月得到当月加 3 个，共 4 个，名称和边界对得上
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    @Test
    void monthPlanCoversCurrentAndAhead() {
        Instant now = Instant.parse("2026-09-15T10:00:00Z");
        List<PartitionDefinition> specs = LogPartitionPlanner.planPartitions(
            "log_operation", PartitionGranularity.MONTH, now, 7, 3);

        assertEquals(4, specs.size());
        assertEquals("log_operation_202609", specs.getFirst().partitionName());
        assertEquals(Instant.parse("2026-09-01T00:00:00Z"), specs.getFirst().from());
        assertEquals(Instant.parse("2026-10-01T00:00:00Z"), specs.getFirst().to());
        assertEquals("log_operation_202612", specs.get(3).partitionName());
        assertEquals(Instant.parse("2026-12-01T00:00:00Z"), specs.get(3).from());
        assertEquals(Instant.parse("2027-01-01T00:00:00Z"), specs.get(3).to());
    }

    /**
     * 从 2026-11 提前 3 个月会跨到 2027-02
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    @Test
    void monthPlanCrossesYear() {
        Instant now = Instant.parse("2026-11-20T00:00:00Z");
        List<PartitionDefinition> specs = LogPartitionPlanner.planPartitions(
            "log_operation", PartitionGranularity.MONTH, now, 0, 3);

        assertEquals(List.of(
            "log_operation_202611",
            "log_operation_202612",
            "log_operation_202701",
            "log_operation_202702"), specs.stream().map(PartitionDefinition::partitionName).toList());
        assertEquals(Instant.parse("2026-11-01T00:00:00Z"), specs.getFirst().from());
        assertEquals(Instant.parse("2027-03-01T00:00:00Z"), specs.get(3).to());
    }

    /**
     * 日分区提前 7 天得到当天加 7 个，共 8 个
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    @Test
    void dayPlanCoversCurrentAndAhead() {
        Instant now = Instant.parse("2026-09-10T15:00:00Z");
        List<PartitionDefinition> specs = LogPartitionPlanner.planPartitions(
            "log_api", PartitionGranularity.DAY, now, 7, 3);

        assertEquals(8, specs.size());
        assertEquals("log_api_20260910", specs.getFirst().partitionName());
        assertEquals(Instant.parse("2026-09-10T00:00:00Z"), specs.getFirst().from());
        assertEquals(Instant.parse("2026-09-11T00:00:00Z"), specs.getFirst().to());
        assertEquals("log_api_20260917", specs.get(7).partitionName());
        assertEquals(Instant.parse("2026-09-17T00:00:00Z"), specs.get(7).from());
        assertEquals(Instant.parse("2026-09-18T00:00:00Z"), specs.get(7).to());
    }

    /**
     * 分区名读回的起点和规划时的 from 一致
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    @Test
    void boundaryStartMatchesPlanFrom() {
        Instant now = Instant.parse("2026-09-10T00:00:00Z");
        for (PartitionDefinition spec : LogPartitionPlanner.planPartitions("log_api", PartitionGranularity.DAY, now, 2, 0)) {
            assertEquals(Optional.of(spec.from()),
                LogPartitionPlanner.parsePartitionStart(spec.parentTable(), spec.partitionName(),
                    PartitionGranularity.DAY));
        }
        for (PartitionDefinition spec : LogPartitionPlanner.planPartitions("log_operation", PartitionGranularity.MONTH, now, 0, 1)) {
            assertEquals(Optional.of(spec.from()),
                LogPartitionPlanner.parsePartitionStart(spec.parentTable(), spec.partitionName(),
                    PartitionGranularity.MONTH));
        }
    }

    /**
     * 默认分区解析不出起点
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    @Test
    void defaultPartitionHasNoBoundary() {
        assertTrue(LogPartitionPlanner.parsePartitionStart("log_api", "log_api_default", PartitionGranularity.DAY)
            .isEmpty());
        assertTrue(LogPartitionPlanner.parsePartitionStart("log_operation", "log_operation_default",
            PartitionGranularity.MONTH).isEmpty());
        assertEquals("log_api_default", LogPartitionPlanner.defaultPartitionName("log_api"));
    }

    @Test
    void retainWindowUsesUtcPeriodAndDoesNotCountExistingTables() {
        Instant now = Instant.parse("2026-09-15T10:00:00Z");
        assertEquals(Instant.parse("2025-12-01T00:00:00Z"),
            LogPartitionPlanner.calculateRetentionStart(PartitionGranularity.MONTH, 10, now));
        assertEquals(Instant.parse("2026-09-06T00:00:00Z"),
            LogPartitionPlanner.calculateRetentionStart(PartitionGranularity.DAY, 10, now));
        assertEquals(Instant.parse("2026-09-01T00:00:00Z"),
            LogPartitionPlanner.calculateRetentionStart(PartitionGranularity.MONTH, 1, now));
        assertEquals(Instant.parse("2026-09-15T00:00:00Z"),
            LogPartitionPlanner.calculateRetentionStart(PartitionGranularity.DAY, 1, now));
    }

    @Test
    void retainWindowUsesUtcDayAndMonthBoundaries() {
        assertEquals(Instant.parse("2026-09-15T00:00:00Z"),
            LogPartitionPlanner.calculateRetentionStart(PartitionGranularity.DAY, 1, Instant.parse("2026-09-15T00:00:00Z")));
        assertEquals(Instant.parse("2026-09-14T00:00:00Z"),
            LogPartitionPlanner.calculateRetentionStart(PartitionGranularity.DAY, 1, Instant.parse("2026-09-14T23:59:59Z")));
        assertEquals(Instant.parse("2026-10-01T00:00:00Z"),
            LogPartitionPlanner.calculateRetentionStart(PartitionGranularity.MONTH, 1, Instant.parse("2026-10-01T00:00:00Z")));
        assertEquals(Instant.parse("2026-09-01T00:00:00Z"),
            LogPartitionPlanner.calculateRetentionStart(PartitionGranularity.MONTH, 1, Instant.parse("2026-09-30T23:59:59Z")));
    }

    @Test
    void illegalAndNonCanonicalDayNamesAreUnknown() {
        assertTrue(LogPartitionPlanner.parsePartitionStart("log_api", "log_api_20260230", PartitionGranularity.DAY)
            .isEmpty());
        assertTrue(LogPartitionPlanner.parsePartitionStart("log_api", "log_api_20260229", PartitionGranularity.DAY)
            .isEmpty());
        assertTrue(LogPartitionPlanner.parsePartitionStart("log_api", "log_api_20260931", PartitionGranularity.DAY)
            .isEmpty());
        assertEquals(Optional.of(Instant.parse("2024-02-29T00:00:00Z")),
            LogPartitionPlanner.parsePartitionStart("log_api", "log_api_20240229", PartitionGranularity.DAY));
    }

    @Test
    void monthPlanStartsAtMonthBoundaryEvenOnLastDay() {
        List<PartitionDefinition> partitions = LogPartitionPlanner.planPartitions(
            "log_login", PartitionGranularity.MONTH, Instant.parse("2024-01-31T23:59:59Z"), 0, 2);

        assertEquals(List.of(
            new PartitionDefinition("log_login", "log_login_202401",
                Instant.parse("2024-01-01T00:00:00Z"), Instant.parse("2024-02-01T00:00:00Z")),
            new PartitionDefinition("log_login", "log_login_202402",
                Instant.parse("2024-02-01T00:00:00Z"), Instant.parse("2024-03-01T00:00:00Z")),
            new PartitionDefinition("log_login", "log_login_202403",
                Instant.parse("2024-03-01T00:00:00Z"), Instant.parse("2024-04-01T00:00:00Z"))), partitions);
    }

    @Test
    void dayPlanIncludesLeapDayAndCrossesMonth() {
        List<PartitionDefinition> partitions = LogPartitionPlanner.planPartitions(
            "log_api", PartitionGranularity.DAY, Instant.parse("2024-02-28T23:59:59Z"), 2, 0);

        assertEquals(List.of(
            new PartitionDefinition("log_api", "log_api_20240228",
                Instant.parse("2024-02-28T00:00:00Z"), Instant.parse("2024-02-29T00:00:00Z")),
            new PartitionDefinition("log_api", "log_api_20240229",
                Instant.parse("2024-02-29T00:00:00Z"), Instant.parse("2024-03-01T00:00:00Z")),
            new PartitionDefinition("log_api", "log_api_20240301",
                Instant.parse("2024-03-01T00:00:00Z"), Instant.parse("2024-03-02T00:00:00Z"))), partitions);
    }

    @ParameterizedTest
    @EnumSource(PartitionGranularity.class)
    void zeroAheadKeepsOnlyCurrentUtcPeriod(PartitionGranularity granularity) {
        Instant now = Instant.parse("2024-02-29T16:30:00Z");
        PartitionDefinition expected = granularity == PartitionGranularity.DAY
            ? new PartitionDefinition("log_api", "log_api_20240229",
                Instant.parse("2024-02-29T00:00:00Z"), Instant.parse("2024-03-01T00:00:00Z"))
            : new PartitionDefinition("log_api", "log_api_202402",
                Instant.parse("2024-02-01T00:00:00Z"), Instant.parse("2024-03-01T00:00:00Z"));

        assertEquals(List.of(expected), LogPartitionPlanner.planPartitions("log_api", granularity, now, 0, 0));
        assertEquals(expected, LogPartitionPlanner.planPartition("log_api", granularity, now));
        assertEquals(expected.from(), LogPartitionPlanner.calculateRetentionStart(granularity, 1, now));
        assertEquals(expected.partitionName(), LogPartitionPlanner.buildPartitionName("log_api", granularity, now));
        assertEquals(Optional.of(expected.from()),
            LogPartitionPlanner.parsePartitionStart("log_api", expected.partitionName(), granularity));
    }

    @Test
    void retentionCrossesLeapDayAndMonthEnd() {
        assertEquals(Instant.parse("2024-02-29T00:00:00Z"), LogPartitionPlanner.calculateRetentionStart(
            PartitionGranularity.DAY, 2, Instant.parse("2024-03-01T12:00:00Z")));
        assertEquals(Instant.parse("2024-02-01T00:00:00Z"), LogPartitionPlanner.calculateRetentionStart(
            PartitionGranularity.MONTH, 2, Instant.parse("2024-03-31T12:00:00Z")));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void retentionRejectsNonPositiveCounts(int count) {
        for (PartitionGranularity granularity : PartitionGranularity.values()) {
            assertThrows(IllegalArgumentException.class, () -> LogPartitionPlanner.calculateRetentionStart(
                granularity, count, Instant.parse("2026-10-05T00:00:00Z")));
        }
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"log_api_default", "other_202609", "log_api_extra_202609", "log_api_20261",
        "log_api_20260901", "log_api_202600", "log_api_202613", "log_api_abcdef", "log_api_202609 "})
    void invalidMonthNamesHaveNoBoundary(String name) {
        assertEquals(Optional.empty(), LogPartitionPlanner.parsePartitionStart("log_api", name, PartitionGranularity.MONTH));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"other_20260901", "log_api_extra_20260901", "log_api_202609", "log_api_202609011",
        "log_api_20260001", "log_api_20260900", "log_api_abcdefgh", "log_api_20260901 "})
    void invalidDayNamesHaveNoBoundary(String name) {
        assertEquals(Optional.empty(), LogPartitionPlanner.parsePartitionStart("log_api", name, PartitionGranularity.DAY));
    }
}
