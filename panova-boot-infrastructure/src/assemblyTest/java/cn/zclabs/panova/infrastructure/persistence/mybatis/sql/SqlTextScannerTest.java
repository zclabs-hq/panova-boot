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

package cn.zclabs.panova.infrastructure.persistence.mybatis.sql;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 登记表文本扫描：只用于发现后保守拒绝，跳过字符串与注释中的假命中
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-18
 */
class SqlTextScannerTest {

    @Test
    void detectsUnionAndCteMentions() {
        assertTrue(SqlTextScanner.mentionsAny(
            "WITH x AS (SELECT 1 FROM sls_order) SELECT * FROM x UNION SELECT * FROM other",
            Set.of("sls_order")));
    }

    @Test
    void skipsStringAndCommentFalsePositives() {
        assertFalse(SqlTextScanner.mentionsAny(
            "SELECT * FROM sys_user WHERE remark = 'sls_order' -- sls_order\n /* sls_order */",
            Set.of("sls_order")));
    }

    @Test
    void detectsSchemaQualifiedAndQuotedIdentifier() {
        assertTrue(SqlTextScanner.mentionsAny(
            "SELECT * FROM public.SLS_ORDER", Set.of("sls_order")));
        assertTrue(SqlTextScanner.mentionsAny(
            "SELECT * FROM \"Sls_Order\"", Set.of("sls_order")));
        assertTrue(SqlTextScanner.mentionsAny(
            "SELECT * FROM \"sls_\"\"order\"", Set.of("sls_\"order")));
    }

    @Test
    void skipsDollarQuotedString() {
        assertFalse(SqlTextScanner.mentionsAny(
            "SELECT $tag$ sls_order $tag$ FROM sys_user", Set.of("sls_order")));
    }

    @Test
    void skipsEscapedQuotesAndNestedBlockComments() {
        assertFalse(SqlTextScanner.mentionsAny(
            "SELECT 'sls_''order' FROM sys_user /* outer /* sls_order */ outer */",
            Set.of("sls_order")));
        assertEquals(1, SqlTextScanner.countJdbcPlaceholders(
            "SELECT \"column?\" FROM t WHERE note = 'it''s ?' AND id = ? /* outer /* ? */ outer */"));
    }

    @Test
    void unregisteredTableDoesNotMatch() {
        assertFalse(SqlTextScanner.mentionsAny(
            "SELECT * FROM sys_dict", List.of("sls_order")));
    }

    @Test
    void countJdbcPlaceholdersIgnoresStringCommentAndJsonbOperators() {
        assertEquals(2, SqlTextScanner.countJdbcPlaceholders(
            "SELECT id FROM t WHERE a = ? AND b = '?' AND c ?| array[1] AND d ?& array[2] AND e = ?"));
        assertEquals(1, SqlTextScanner.countJdbcPlaceholders(
            "SELECT id FROM t WHERE remark = 'has ? mark' -- trailing ?\n AND id = ?"));
        assertEquals(1, SqlTextScanner.countJdbcPlaceholders(
            "SELECT id FROM t WHERE body = $q$ ? $q$ AND id = ?"));
        assertEquals(0, SqlTextScanner.countJdbcPlaceholders(
            "SELECT meta ? 'key' FROM t /* ? */"));
        assertEquals(1, SqlTextScanner.countJdbcPlaceholders(
            "SELECT id FROM t WHERE meta ? ?"));
        assertEquals(1, SqlTextScanner.countJdbcPlaceholders(
            "SELECT id FROM t WHERE meta ? /* key */ CAST(? AS text)"));
        assertEquals(1, SqlTextScanner.countJdbcPlaceholders(
            "SELECT ? result_alias FROM t"));
    }

    @Test
    void countsTaskSearchParametersBeforeEscapeClauses() {
        String sql = """
            SELECT * FROM sys_task WHERE created_by = ?
              AND (business_no ILIKE ? ESCAPE '\\' OR CAST(payload AS TEXT) ilike ? ESCAPE '\\')
              AND result ? 'files' AND tenant_id = ?
            """;

        assertEquals(4, SqlTextScanner.countJdbcPlaceholders(sql));
    }

    @Test
    void placeholderPositionsSkipLiteralsCommentsAndJsonbOperators() {
        String sql = "SELECT * FROM t WHERE a = ? AND b = '?' AND c ?| array['x'] /* ? */ AND d IN (?, ?)";

        int[] positions = SqlTextScanner.jdbcPlaceholderPositions(sql);

        assertEquals(SqlTextScanner.countJdbcPlaceholders(sql), positions.length);
        assertArrayEquals(new int[]{sql.indexOf("= ?") + 2, sql.indexOf("(?") + 1, sql.indexOf(", ?)") + 2}, positions);
        assertEquals(0, SqlTextScanner.jdbcPlaceholderPositions(" ").length);
    }
}
