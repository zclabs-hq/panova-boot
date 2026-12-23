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

package cn.zclabs.panova.infrastructure.persistence.metadata;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 列注释查询：空注释不进 Map.entry，JDBC 失败抛出，非法表名拒绝
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-18
 */
@ExtendWith(MockitoExtension.class)
class TableColumnCommentQueryTest {

    @Mock
    private JdbcClient jdbcClient;

    @Test
    void skipsNullDescriptionWithoutNpe() throws SQLException {
        TableColumnCommentQuery query = new TableColumnCommentQuery(jdbcClient);
        stubRows(row("nickname", null), row("account", "账号"));

        Map<String, String> labels = query.labelsOf("sys_user");

        assertEquals(Map.of("account", "账号"), labels);
        assertEquals("nickname", query.labelOf("sys_user", "nickname"));
        assertEquals("账号", query.labelOf("sys_user", "account"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void jdbcFailurePropagates() {
        TableColumnCommentQuery query = new TableColumnCommentQuery(jdbcClient);
        JdbcClient.StatementSpec statement = mock(JdbcClient.StatementSpec.class);
        when(jdbcClient.sql(anyString())).thenReturn(statement);
        when(statement.param(anyString(), any())).thenReturn(statement);
        when(statement.query(any(RowMapper.class)))
            .thenThrow(new DataAccessResourceFailureException("pg_description unavailable"));

        assertThrows(DataAccessResourceFailureException.class, () -> query.labelsOf("sys_user"));
    }

    @Test
    void rejectsIllegalTableName() {
        TableColumnCommentQuery query = new TableColumnCommentQuery(jdbcClient);
        assertThrows(IllegalArgumentException.class, () -> query.labelsOf("sys_user;drop"));
        assertThrows(IllegalArgumentException.class, () -> query.labelsOf(""));
    }

    @Test
    void blankCommentFallsBackToColumnName() throws SQLException {
        TableColumnCommentQuery query = new TableColumnCommentQuery(jdbcClient);
        stubRows(row("status", "   "));

        assertTrue(query.labelsOf("sys_user").isEmpty());
        assertEquals("status", query.labelOf("sys_user", "status"));
    }

    @SuppressWarnings("unchecked")
    private void stubRows(ResultSet... rows) throws SQLException {
        JdbcClient.StatementSpec statement = mock(JdbcClient.StatementSpec.class);
        JdbcClient.MappedQuerySpec<Object> mapped = mock(JdbcClient.MappedQuerySpec.class);
        when(jdbcClient.sql(anyString())).thenReturn(statement);
        when(statement.param(anyString(), any())).thenReturn(statement);
        when(statement.query(any(RowMapper.class))).thenAnswer(invocation -> {
            RowMapper<?> mapper = invocation.getArgument(0);
            for (ResultSet row : rows) {
                mapper.mapRow(row, 0);
            }
            when(mapped.list()).thenReturn(List.of());
            return mapped;
        });
    }

    private static ResultSet row(String name, String description) throws SQLException {
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.getString("attname")).thenReturn(name);
        when(resultSet.getString("description")).thenReturn(description);
        return resultSet;
    }
}
