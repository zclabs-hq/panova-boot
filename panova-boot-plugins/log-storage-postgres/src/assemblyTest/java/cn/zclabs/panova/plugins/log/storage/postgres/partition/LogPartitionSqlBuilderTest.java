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
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import cn.zclabs.panova.plugins.log.storage.postgres.partition.LogPartitionPlanner.PartitionDefinition;

/**
 * 验证所有分区 SQL 构造入口都会拒绝非法名称，合法输入仍生成原有语句
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-17
 */
class LogPartitionSqlBuilderTest {

    /**
     * 生成分区 SQL 时使用的测试父表名
     */
    private static final String PARENT_TABLE = "log_api";
    /**
     * 生成分区 SQL 时使用的测试分区名
     */
    private static final String PARTITION_NAME = "log_api_20260101";
    /**
     * 测试分区范围的起点，包含该时刻
     */
    private static final Instant FROM = Instant.parse("2026-01-01T00:00:00Z");
    /**
     * 测试分区范围的终点，不包含该时刻
     */
    private static final Instant TO = Instant.parse("2026-01-02T00:00:00Z");

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "log_api;DROP TABLE users", "log_api--", "log_api/*comment*/",
        "log api", "log_api'", "\"log_api\"", "public.log_api", "log_api\n", "日志", "1log_api", "LOG_API", "log$api"})
    void rejectsInvalidNamesAtEverySqlEntry(String invalidName) {
        assertAll(
            () -> assertThrows(IllegalArgumentException.class,
                () -> LogPartitionSqlBuilder.createPartitionSql(new PartitionDefinition(invalidName, PARTITION_NAME, FROM, TO))),
            () -> assertThrows(IllegalArgumentException.class,
                () -> LogPartitionSqlBuilder.createPartitionSql(new PartitionDefinition(PARENT_TABLE, invalidName, FROM, TO))),
            () -> assertThrows(IllegalArgumentException.class,
                () -> LogPartitionSqlBuilder.detachPartitionSql(invalidName, PARTITION_NAME)),
            () -> assertThrows(IllegalArgumentException.class,
                () -> LogPartitionSqlBuilder.detachPartitionSql(PARENT_TABLE, invalidName)),
            () -> assertThrows(IllegalArgumentException.class,
                () -> LogPartitionSqlBuilder.dropPartitionSql(invalidName)),
            () -> assertThrows(IllegalArgumentException.class,
                () -> LogPartitionSqlBuilder.createStandaloneTableSql(
                    new PartitionDefinition(invalidName, PARTITION_NAME, FROM, TO))),
            () -> assertThrows(IllegalArgumentException.class,
                () -> LogPartitionSqlBuilder.attachPartitionSql(
                    new PartitionDefinition(PARENT_TABLE, invalidName, FROM, TO))),
            () -> assertThrows(IllegalArgumentException.class,
                () -> LogPartitionSqlBuilder.countDefaultRowsSql(invalidName)),
            () -> assertThrows(IllegalArgumentException.class,
                () -> LogPartitionSqlBuilder.defaultPartitionStartsSql(invalidName, PartitionGranularity.DAY)),
            () -> assertThrows(IllegalArgumentException.class,
                () -> LogPartitionSqlBuilder.lockParentOnlySql(invalidName)),
            () -> assertThrows(IllegalArgumentException.class,
                () -> LogPartitionSqlBuilder.lockDefaultSql(invalidName)),
            () -> assertThrows(IllegalArgumentException.class,
                () -> LogPartitionSqlBuilder.moveDefaultRowsSql(
                    new PartitionDefinition(PARENT_TABLE, invalidName, FROM, TO), "log_api_default")),
            () -> assertThrows(IllegalArgumentException.class,
                () -> LogPartitionSqlBuilder.overlappingDefaultRowsSql(
                    new PartitionDefinition(PARENT_TABLE, PARTITION_NAME, FROM, TO), invalidName)),
            () -> assertThrows(IllegalArgumentException.class,
                () -> LogPartitionSqlBuilder.nonEmptyDefaultTablesSql(Arrays.asList(invalidName))));
    }

    @Test
    void nonEmptyDefaultTablesSqlRejectsEmptyParentsAndBuildsUnionQuery() {
        assertThrows(IllegalArgumentException.class, () -> LogPartitionSqlBuilder.nonEmptyDefaultTablesSql(null));
        assertThrows(IllegalArgumentException.class, () -> LogPartitionSqlBuilder.nonEmptyDefaultTablesSql(List.of()));

        String sql = LogPartitionSqlBuilder.nonEmptyDefaultTablesSql(List.of("log_api", "log_login", "log_api"));
        assertEquals("""
            SELECT 'log_api' AS parent_table WHERE EXISTS (SELECT 1 FROM log_api_default LIMIT 1)
            UNION ALL
            SELECT 'log_login' AS parent_table WHERE EXISTS (SELECT 1 FROM log_login_default LIMIT 1)""", sql);
    }

    @Test
    void keepsValidPartitionSqlAndUtcBoundaries() {
        assertEquals("CREATE TABLE IF NOT EXISTS log_api_20260101 PARTITION OF log_api "
            + "FOR VALUES FROM ('2026-01-01T00:00:00Z') TO ('2026-01-02T00:00:00Z')",
            LogPartitionSqlBuilder.createPartitionSql(new PartitionDefinition(PARENT_TABLE, PARTITION_NAME, FROM, TO)));
        assertEquals("ALTER TABLE log_api DETACH PARTITION log_api_20260101",
            LogPartitionSqlBuilder.detachPartitionSql(PARENT_TABLE, PARTITION_NAME));
        assertEquals("DROP TABLE IF EXISTS log_api_20260101", LogPartitionSqlBuilder.dropPartitionSql(PARTITION_NAME));
        PartitionDefinition definition = new PartitionDefinition(PARENT_TABLE, PARTITION_NAME, FROM, TO);
        assertEquals("CREATE TABLE log_api_20260101 (LIKE log_api INCLUDING DEFAULTS INCLUDING CONSTRAINTS)",
            LogPartitionSqlBuilder.createStandaloneTableSql(definition));
        String moveSql = LogPartitionSqlBuilder.moveDefaultRowsSql(definition, "log_api_default");
        assertTrue(moveSql.contains("WITH moved AS ("));
        assertTrue(moveSql.contains("DELETE FROM log_api_default WHERE recorded_at >= '2026-01-01T00:00:00Z' "
            + "AND recorded_at < '2026-01-02T00:00:00Z'"));
        assertTrue(moveSql.contains("RETURNING *"));
        assertTrue(moveSql.contains("INSERT INTO log_api_20260101 SELECT * FROM moved"));
        assertEquals("LOCK TABLE ONLY log_api IN ACCESS EXCLUSIVE MODE",
            LogPartitionSqlBuilder.lockParentOnlySql(PARENT_TABLE));
        assertEquals("LOCK TABLE log_api_default IN ACCESS EXCLUSIVE MODE",
            LogPartitionSqlBuilder.lockDefaultSql("log_api_default"));
        assertEquals("SELECT EXISTS (SELECT 1 FROM log_api_default WHERE recorded_at >= '2026-01-01T00:00:00Z' "
            + "AND recorded_at < '2026-01-02T00:00:00Z')",
            LogPartitionSqlBuilder.overlappingDefaultRowsSql(definition, "log_api_default"));
        assertEquals("ALTER TABLE log_api ATTACH PARTITION log_api_20260101 "
            + "FOR VALUES FROM ('2026-01-01T00:00:00Z') TO ('2026-01-02T00:00:00Z')",
            LogPartitionSqlBuilder.attachPartitionSql(definition));
        assertEquals("SELECT count(*) FROM log_api_default",
            LogPartitionSqlBuilder.countDefaultRowsSql("log_api_default"));
    }

    @Test
    void rangeBoundsMatchRequiresSameUtcInstants() {
        assertTrue(LogPartitionSqlBuilder.rangeBoundsMatch(
            "FOR VALUES FROM ('2026-01-01 00:00:00+00') TO ('2026-01-02 00:00:00+00')", FROM, TO));
        assertFalse(LogPartitionSqlBuilder.rangeBoundsMatch(
            "FOR VALUES FROM ('2026-02-01 00:00:00+00') TO ('2026-03-01 00:00:00+00')", FROM, TO));
        assertFalse(LogPartitionSqlBuilder.rangeBoundsMatch("DEFAULT", FROM, TO));
        assertFalse(LogPartitionSqlBuilder.rangeBoundsMatch(null, FROM, TO));
    }
}
