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

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import cn.zclabs.panova.plugins.log.storage.postgres.partition.LogPartitionPlanner.PartitionDefinition;

/**
 * 使用真实 Spring 事务管理器和 JdbcClient，验证连接复用、事务顺序与异常边界
 * JDBC 连接使用桩对象，不连接真实数据库
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-17
 */
@ExtendWith(MockitoExtension.class)
class LogPartitionManagerTest {

    @Mock
    private DataSource dataSource;

    @Mock
    private Connection connection;

    @Mock
    private PreparedStatement timeoutStatement;

    @Mock
    private PreparedStatement detachStatement;

    @Mock
    private PreparedStatement dropStatement;

    @Mock
    private PreparedStatement lockParentStatement;

    @Mock
    private PreparedStatement lockDefaultStatement;

    @Mock
    private PreparedStatement boundStatement;

    @Mock
    private PreparedStatement existsStatement;

    @Mock
    private PreparedStatement overlappingStatement;

    @Mock
    private PreparedStatement standaloneStatement;

    @Mock
    private PreparedStatement moveStatement;

    @Mock
    private PreparedStatement attachStatement;

    @Mock
    private PreparedStatement createPartitionStatement;

    /**
     * 管理测试数据库事务，验证提交和回滚行为
     */
    private DataSourceTransactionManager transactionManager;
    /**
     * 被测日志分区管理器，验证创建、迁移和清理
     */
    private LogPartitionManager partitionManager;

    @BeforeEach
    void setUp() {
        transactionManager = new DataSourceTransactionManager(dataSource);
        partitionManager = new LogPartitionManager(JdbcClient.create(dataSource), transactionManager);
    }

    @Test
    void detachUsesOneConnectionAndCommitsAfterBothStatements() throws Exception {
        stubPartitionConnection();
        partitionManager.removePartition("log_api", "log_api_20260101", Duration.ofSeconds(2));

        InOrder order = inOrder(connection, timeoutStatement, detachStatement, dropStatement);
        order.verify(connection).setAutoCommit(false);
        order.verify(timeoutStatement).setString(1, "2000ms");
        order.verify(timeoutStatement).executeQuery();
        order.verify(detachStatement).executeUpdate();
        order.verify(dropStatement).executeUpdate();
        order.verify(connection).commit();
        order.verify(connection).setAutoCommit(true);
        order.verify(connection).close();
        verify(dataSource, times(1)).getConnection();
        verify(connection, never()).rollback();

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(connection, times(3)).prepareStatement(sql.capture());
        assertEquals(List.of("SELECT set_config('lock_timeout', ?, true)",
            "ALTER TABLE log_api DETACH PARTITION log_api_20260101",
            "DROP TABLE IF EXISTS log_api_20260101"), sql.getAllValues());
        assertTrue(sql.getAllValues().stream().noneMatch(value -> value.contains("CONCURRENTLY")));
    }

    @Test
    void detachFailureRollsBackAndDoesNotDrop() throws Exception {
        stubPartitionConnection();
        SQLException failure = new SQLException("lock timeout", "55P03");
        when(detachStatement.executeUpdate()).thenThrow(failure);

        IllegalStateException error = assertThrows(IllegalStateException.class,
            () -> partitionManager.removePartition("log_api", "log_api_20260101"));

        assertSame(failure, NestedExceptionUtils.getMostSpecificCause(error));
        verify(connection).rollback();
        verify(connection, never()).commit();
        verifyNoInteractions(dropStatement);
        verify(connection).setAutoCommit(true);
        verify(connection).close();
    }

    @Test
    void dropFailureRollsBackTheWholeTransaction() throws Exception {
        stubPartitionConnection();
        when(dropStatement.executeUpdate()).thenThrow(new SQLException("drop failed"));

        assertThrows(IllegalStateException.class, () -> partitionManager.removePartition("log_api", "log_api_20260101"));

        verify(detachStatement).executeUpdate();
        verify(connection).rollback();
        verify(connection, never()).commit();
    }

    @Test
    void partitionTransactionIsIndependentOfOuterRollback() throws Exception {
        stubPartitionConnection();
        Connection outerConnection = mock(Connection.class);
        when(outerConnection.getAutoCommit()).thenReturn(true);
        when(dataSource.getConnection()).thenReturn(outerConnection, connection);

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            partitionManager.removePartition("log_api", "log_api_20260101");
            status.setRollbackOnly();
        });

        verify(connection).commit();
        verify(connection, never()).rollback();
        verify(outerConnection).rollback();
        verify(outerConnection, never()).commit();
        verify(dataSource, times(2)).getConnection();
    }

    @Test
    void commitFailureIsReportedWithoutClaimingRollbackSucceeded() throws Exception {
        stubPartitionConnection();
        SQLException failure = new SQLException("commit outcome unknown");
        doThrow(failure).when(connection).commit();

        IllegalStateException error = assertThrows(IllegalStateException.class,
            () -> partitionManager.removePartition("log_api", "log_api_20260101"));

        assertSame(failure, NestedExceptionUtils.getMostSpecificCause(error));
        verify(connection).close();
    }

    @ParameterizedTest
    @MethodSource("lockTimeouts")
    void lockTimeoutHasBoundedPositiveMilliseconds(Duration duration, String expected) throws Exception {
        stubPartitionConnection();
        partitionManager.removePartition("log_api", "log_api_20260101", duration);
        verify(timeoutStatement).setString(1, expected);
    }

    static Stream<Arguments> lockTimeouts() {
        return Stream.of(Arguments.of(null, "5000ms"), Arguments.of(Duration.ZERO, "5000ms"),
            Arguments.of(Duration.ofSeconds(-1), "5000ms"), Arguments.of(Duration.ofNanos(1), "1ms"));
    }

    @Test
    void invalidIdentifiersFailBeforeConnectionAcquisition() {
        assertThrows(IllegalArgumentException.class, () -> partitionManager.removePartition("log_api; DROP", "p"));
        assertThrows(IllegalArgumentException.class, () -> partitionManager.removePartition("log_api", "p; DROP"));
        assertThrows(IllegalArgumentException.class, () -> partitionManager.listPartitionNames(null));
        verifyNoInteractions(dataSource);
    }

    @Test
    void partitionLookupBindsParentAndDeduplicatesNames() throws Exception {
        PreparedStatement query = mock(PreparedStatement.class);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.prepareStatement(anyString())).thenReturn(query);
        stubQueryResult(query, "p_one", "p_one", "p_two");

        assertEquals(Set.of("p_one", "p_two"), partitionManager.listPartitionNames("log_api"));

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(connection).prepareStatement(sql.capture());
        assertTrue(sql.getValue().contains("to_regclass(?)"));
        verify(query).setString(1, "log_api");
    }

    @Test
    void batchPartitionLookupRejectsInvalidNamesAndHandlesEmptyInput() {
        assertEquals(Map.of(), partitionManager.listPartitionNamesByParents(List.of()));
        assertEquals(Set.of(), partitionManager.findNonEmptyDefaultTables(List.of()));
        assertThrows(IllegalArgumentException.class,
            () -> partitionManager.listPartitionNamesByParents(List.of("log_api", "bad;name")));
        assertThrows(IllegalArgumentException.class,
            () -> partitionManager.findNonEmptyDefaultTables(List.of("log_api", "bad;name")));
        verifyNoInteractions(dataSource);
    }

    @Test
    void batchPartitionLookupGroupsByParentAndIncludesEmptyParents() throws Exception {
        PreparedStatement query = mock(PreparedStatement.class);
        ResultSet result = mock(ResultSet.class);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.prepareStatement(anyString())).thenReturn(query);
        when(query.executeQuery()).thenReturn(result);
        when(result.next()).thenReturn(true, true, true, false);
        when(result.getString("parent_name")).thenReturn("log_api", "log_api", "log_api");
        when(result.getString("child_name")).thenReturn("p_one", "p_one", "p_two");

        Map<String, Set<String>> partitions = partitionManager
            .listPartitionNamesByParents(List.of("log_api", "log_login"));

        assertEquals(Map.of(
            "log_api", Set.of("p_one", "p_two"),
            "log_login", Set.of()), partitions);
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(connection).prepareStatement(sql.capture());
        assertTrue(sql.getValue().contains("p.relname IN (?, ?)"));
    }

    @Test
    void findNonEmptyDefaultTablesQueriesOnceAndDeduplicatesParents() throws Exception {
        PreparedStatement query = mock(PreparedStatement.class);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.prepareStatement(anyString())).thenReturn(query);
        stubQueryResult(query, "log_exception", "log_login");

        Set<String> populated = partitionManager.findNonEmptyDefaultTables(List.of("log_api", "log_exception", "log_login"));

        assertEquals(Set.of("log_exception", "log_login"), populated);
        verify(dataSource, times(1)).getConnection();
    }

    @Test
    void createPartitionMovesDefaultRowsAfterParentThenDefaultLocks() throws Exception {
        stubCreateConnection();
        stubEmpty(boundStatement);
        stubBoolean(existsStatement, false);
        stubBoolean(overlappingStatement, true);

        partitionManager.createPartition(januaryDefinition());

        InOrder order = inOrder(connection, timeoutStatement, lockParentStatement, lockDefaultStatement,
            boundStatement, existsStatement, overlappingStatement, standaloneStatement, moveStatement, attachStatement);
        order.verify(connection).setAutoCommit(false);
        order.verify(timeoutStatement).executeQuery();
        order.verify(lockParentStatement).executeUpdate();
        order.verify(lockDefaultStatement).executeUpdate();
        order.verify(boundStatement).executeQuery();
        order.verify(existsStatement).executeQuery();
        order.verify(overlappingStatement).executeQuery();
        order.verify(standaloneStatement).executeUpdate();
        order.verify(moveStatement).executeUpdate();
        order.verify(attachStatement).executeUpdate();
        order.verify(connection).commit();
        verify(createPartitionStatement, never()).executeUpdate();
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(connection, atLeastOnce()).prepareStatement(sql.capture());
        assertTrue(sql.getAllValues().contains("LOCK TABLE ONLY log_api IN ACCESS EXCLUSIVE MODE"));
        assertTrue(sql.getAllValues().contains("LOCK TABLE log_api_default IN ACCESS EXCLUSIVE MODE"));
        assertTrue(sql.getAllValues().stream().anyMatch(value -> value.contains("WITH moved") && value.contains("RETURNING")));
    }

    @Test
    void createPartitionCreatesDirectlyWhenDefaultRangeIsEmpty() throws Exception {
        stubCreateConnection();
        stubEmpty(boundStatement);
        stubBoolean(existsStatement, false);
        stubBoolean(overlappingStatement, false);

        partitionManager.createPartition(januaryDefinition());

        verify(createPartitionStatement).executeUpdate();
        verify(standaloneStatement, never()).executeUpdate();
        verify(moveStatement, never()).executeUpdate();
        verify(connection).commit();
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(connection, atLeastOnce()).prepareStatement(sql.capture());
        assertTrue(sql.getAllValues().contains("CREATE TABLE IF NOT EXISTS log_api_20260101 PARTITION OF log_api "
            + "FOR VALUES FROM ('2026-01-01T00:00:00Z') TO ('2026-01-02T00:00:00Z')"));
    }

    @Test
    void createPartitionSkipsWhenAlreadyAttachedWithMatchingBounds() throws Exception {
        stubCreateConnection();
        stubQueryResult(boundStatement,
            "FOR VALUES FROM ('2026-01-01 00:00:00+00') TO ('2026-01-02 00:00:00+00')");

        partitionManager.createPartition(januaryDefinition());

        verify(existsStatement, never()).executeQuery();
        verify(overlappingStatement, never()).executeQuery();
        verify(createPartitionStatement, never()).executeUpdate();
        verify(standaloneStatement, never()).executeUpdate();
        verify(attachStatement, never()).executeUpdate();
        verify(connection).commit();
    }

    @Test
    void createPartitionRejectsAttachedPartitionWithDifferentBounds() throws Exception {
        stubCreateConnection();
        stubQueryResult(boundStatement,
            "FOR VALUES FROM ('2026-02-01 00:00:00+00') TO ('2026-03-01 00:00:00+00')");

        IllegalStateException error = assertThrows(IllegalStateException.class,
            () -> partitionManager.createPartition(januaryDefinition()));

        assertTrue(error.getMessage().contains("分区状态不一致"));
        verify(existsStatement, never()).executeQuery();
        verify(overlappingStatement, never()).executeQuery();
        verify(attachStatement, never()).executeUpdate();
        verify(createPartitionStatement, never()).executeUpdate();
        verify(connection).rollback();
        verify(connection, never()).commit();
    }

    @Test
    void createPartitionRejectsLeftoverStandaloneWithSameName() throws Exception {
        stubCreateConnection();
        stubEmpty(boundStatement);
        stubBoolean(existsStatement, true);

        IllegalStateException error = assertThrows(IllegalStateException.class,
            () -> partitionManager.createPartition(januaryDefinition()));

        assertTrue(error.getMessage().contains("分区状态不一致"));
        verify(overlappingStatement, never()).executeQuery();
        verify(standaloneStatement, never()).executeUpdate();
        verify(attachStatement, never()).executeUpdate();
        verify(connection).rollback();
        verify(connection, never()).commit();
    }

    @Test
    void createPartitionCommitFailureIsReportedWithoutClaimingRollback() throws Exception {
        stubCreateConnection();
        stubEmpty(boundStatement);
        stubBoolean(existsStatement, false);
        stubBoolean(overlappingStatement, false);
        SQLException failure = new SQLException("commit outcome unknown");
        doThrow(failure).when(connection).commit();

        IllegalStateException error = assertThrows(IllegalStateException.class,
            () -> partitionManager.createPartition(januaryDefinition()));

        assertSame(failure, NestedExceptionUtils.getMostSpecificCause(error));
        assertFalse(error.getMessage().contains("回滚"));
        verify(connection).close();
    }

    @Test
    void createPartitionRejectsInvalidNamesBeforeConnectionAcquisition() {
        assertThrows(IllegalArgumentException.class,
            () -> partitionManager.createPartition(new PartitionDefinition("log_api; DROP", "p",
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-01-02T00:00:00Z"))));
        verifyNoInteractions(dataSource);
    }

    /**
     * 按三条语句分别提供 JDBC 桩，事务控制仍由真实 Spring 管理器执行
     *
     * @throws SQLException JDBC 桩声明的异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    private void stubPartitionConnection() throws SQLException {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getAutoCommit()).thenReturn(true);
        when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
            String sql = invocation.getArgument(0);
            if (sql.startsWith("SELECT set_config")) {
                return timeoutStatement;
            }
            return sql.startsWith("ALTER TABLE") ? detachStatement : dropStatement;
        });
        stubQueryResult(timeoutStatement, "configured");
    }

    /**
     * 创建路径按语句前缀分发 JDBC 桩
     *
     * @throws SQLException JDBC 桩声明的异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    private void stubCreateConnection() throws SQLException {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getAutoCommit()).thenReturn(true);
        when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
            String sql = invocation.getArgument(0);
            if (sql.startsWith("SELECT set_config")) {
                return timeoutStatement;
            }
            if (sql.startsWith("LOCK TABLE ONLY")) {
                return lockParentStatement;
            }
            if (sql.startsWith("LOCK TABLE ")) {
                return lockDefaultStatement;
            }
            if (sql.contains("pg_get_expr")) {
                return boundStatement;
            }
            if (sql.contains("to_regclass") && sql.contains("IS NOT NULL")) {
                return existsStatement;
            }
            if (sql.startsWith("SELECT EXISTS")) {
                return overlappingStatement;
            }
            if (sql.startsWith("CREATE TABLE IF NOT EXISTS")) {
                return createPartitionStatement;
            }
            if (sql.startsWith("CREATE TABLE ")) {
                return standaloneStatement;
            }
            if (sql.contains("WITH moved")) {
                return moveStatement;
            }
            if (sql.contains("ATTACH PARTITION")) {
                return attachStatement;
            }
            throw new AssertionError(sql);
        });
        stubQueryResult(timeoutStatement, "configured");
    }

    /**
     * 一月日分区规格
     *
     * @return {@link PartitionDefinition} 规格
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    private static PartitionDefinition januaryDefinition() {
        return new PartitionDefinition("log_api", "log_api_20260101",
            Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-01-02T00:00:00Z"));
    }

    /**
     * 空结果集
     *
     * @param statement 查询语句
     * @throws SQLException JDBC 桩声明的异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    private static void stubEmpty(PreparedStatement statement) throws SQLException {
        ResultSet result = mock(ResultSet.class);
        when(statement.executeQuery()).thenReturn(result);
        when(result.next()).thenReturn(false);
    }

    /**
     * 单行布尔查询
     *
     * @param statement 查询语句
     * @param value     返回值
     * @throws SQLException JDBC 桩声明的异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    private static void stubBoolean(PreparedStatement statement, boolean value) throws SQLException {
        ResultSet result = mock(ResultSet.class);
        ResultSetMetaData metadata = mock(ResultSetMetaData.class);
        when(statement.executeQuery()).thenReturn(result);
        when(result.getMetaData()).thenReturn(metadata);
        when(metadata.getColumnCount()).thenReturn(1);
        when(result.next()).thenReturn(true, false);
        when(result.getBoolean(1)).thenReturn(value);
    }

    /**
     * 模拟单列查询结果，支持空结果及重复值
     *
     * @param statement 查询语句
     * @param values 返回行
     * @throws SQLException JDBC 桩声明的异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    private static void stubQueryResult(PreparedStatement statement, String... values) throws SQLException {
        ResultSet result = mock(ResultSet.class);
        ResultSetMetaData metadata = mock(ResultSetMetaData.class);
        when(statement.executeQuery()).thenReturn(result);
        when(result.getMetaData()).thenReturn(metadata);
        when(metadata.getColumnCount()).thenReturn(1);
        AtomicInteger cursor = new AtomicInteger(-1);
        when(result.next()).thenAnswer(invocation -> cursor.incrementAndGet() < values.length);
        when(result.getString(1)).thenAnswer(invocation -> values[cursor.get()]);
    }
}
