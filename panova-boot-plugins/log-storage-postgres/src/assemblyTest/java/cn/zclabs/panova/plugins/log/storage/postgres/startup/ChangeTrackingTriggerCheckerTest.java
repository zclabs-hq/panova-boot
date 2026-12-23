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

package cn.zclabs.panova.plugins.log.storage.postgres.startup;

import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeTrackingTableCatalog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.BeanInitializationException;
import org.springframework.boot.DefaultApplicationArguments;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.AbstractSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 启动校验：非 PostgreSQL 跳过，缺触发器中止启动
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-17
 */
@ExtendWith(MockitoExtension.class)
class ChangeTrackingTriggerCheckerTest {

    @Mock
    private DataSource dataSource;

    @Mock
    private ChangeTrackingTableCatalog catalog;

    @Mock
    private Connection connection;

    @Mock
    private DatabaseMetaData databaseMetaData;

    @Mock
    private PreparedStatement preparedStatement;

    @Mock
    private ResultSet resultSet;

    @Test
    void isPostgresDetectsProductName() throws Exception {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getMetaData()).thenReturn(databaseMetaData);
        when(databaseMetaData.getDatabaseProductName()).thenReturn("PostgreSQL");
        assertTrue(ChangeTrackingTriggerChecker.isPostgres(dataSource));

        when(databaseMetaData.getDatabaseProductName()).thenReturn("H2");
        assertFalse(ChangeTrackingTriggerChecker.isPostgres(dataSource));
    }

    @Test
    void nonPostgresSkipsQuietly() throws Exception {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getMetaData()).thenReturn(databaseMetaData);
        when(databaseMetaData.getDatabaseProductName()).thenReturn("H2");
        ChangeTrackingTriggerChecker checker = new ChangeTrackingTriggerChecker(catalog, dataSource);

        assertDoesNotThrow(() -> checker.run(new DefaultApplicationArguments()));
        verify(connection, never()).prepareStatement(anyString());
    }

    @Test
    void missingTriggerFailsStartup() throws Exception {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getMetaData()).thenReturn(databaseMetaData);
        when(databaseMetaData.getDatabaseProductName()).thenReturn("PostgreSQL");
        when(connection.prepareStatement(anyString())).thenReturn(preparedStatement);
        when(preparedStatement.executeQuery()).thenReturn(resultSet);
        when(resultSet.next()).thenReturn(false);
        when(catalog.all()).thenReturn(List.of(
            new ChangeTrackingTableCatalog.TrackedTable("sys_user", Set.of(), Set.of())));
        ChangeTrackingTriggerChecker checker = new ChangeTrackingTriggerChecker(catalog, dataSource);

        BeanInitializationException ex = assertThrows(
            BeanInitializationException.class,
            () -> checker.run(new DefaultApplicationArguments()));
        assertTrue(ex.getMessage().contains("sys_user"));
    }

    @Test
    void disabledOrPartialTriggerCountsAsMissing() {
        assertFalse(ChangeTrackingTriggerChecker.usableCaptureTrigger("D",
            ChangeTrackingTriggerChecker.REQUIRED_TRIGGER_TYPE_FLAGS));
        assertFalse(ChangeTrackingTriggerChecker.usableCaptureTrigger("R",
            ChangeTrackingTriggerChecker.REQUIRED_TRIGGER_TYPE_FLAGS));
        assertFalse(ChangeTrackingTriggerChecker.usableCaptureTrigger("A",
            ChangeTrackingTriggerChecker.REQUIRED_TRIGGER_TYPE_FLAGS));
        assertFalse(ChangeTrackingTriggerChecker.usableCaptureTrigger(null,
            ChangeTrackingTriggerChecker.REQUIRED_TRIGGER_TYPE_FLAGS));
        assertFalse(ChangeTrackingTriggerChecker.usableCaptureTrigger("O",
            ChangeTrackingTriggerChecker.TRIGGER_TYPE_ROW
                | ChangeTrackingTriggerChecker.TRIGGER_TYPE_INSERT));
        assertTrue(ChangeTrackingTriggerChecker.usableCaptureTrigger("O",
            ChangeTrackingTriggerChecker.REQUIRED_TRIGGER_TYPE_FLAGS));
        assertTrue(ChangeTrackingTriggerChecker.usableCaptureTrigger("O", 29));
        assertFalse(ChangeTrackingTriggerChecker.usableCaptureTrigger("O", 31));
        assertFalse(ChangeTrackingTriggerChecker.usableCaptureTrigger("O", 93));
        assertFalse(ChangeTrackingTriggerChecker.usableCaptureTrigger("O",
            ChangeTrackingTriggerChecker.REQUIRED_TRIGGER_TYPE_FLAGS
                | ChangeTrackingTriggerChecker.TRIGGER_TYPE_BEFORE));
        assertFalse(ChangeTrackingTriggerChecker.usableCaptureTrigger("O",
            ChangeTrackingTriggerChecker.REQUIRED_TRIGGER_TYPE_FLAGS
                | ChangeTrackingTriggerChecker.TRIGGER_TYPE_INSTEAD));
    }

    @Test
    void maskedColumnMismatchFailsStartup() throws Exception {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getMetaData()).thenReturn(databaseMetaData);
        when(databaseMetaData.getDatabaseProductName()).thenReturn("PostgreSQL");
        when(connection.prepareStatement(anyString())).thenReturn(preparedStatement);
        when(preparedStatement.executeQuery()).thenReturn(resultSet);
        when(resultSet.next()).thenReturn(true, false);
        when(resultSet.getString("table_name")).thenReturn("sys_user");
        when(resultSet.getBytes("tgargs")).thenReturn("\0\0".getBytes());
        when(resultSet.getString("tgenabled")).thenReturn("O");
        when(resultSet.getInt("tgtype"))
            .thenReturn(ChangeTrackingTriggerChecker.REQUIRED_TRIGGER_TYPE_FLAGS);
        when(catalog.all()).thenReturn(List.of(
            new ChangeTrackingTableCatalog.TrackedTable("sys_user", Set.of(), Set.of("secret_token"))));
        ChangeTrackingTriggerChecker checker = new ChangeTrackingTriggerChecker(catalog, dataSource);

        BeanInitializationException ex = assertThrows(
            BeanInitializationException.class,
            () -> checker.run(new DefaultApplicationArguments()));
        assertTrue(ex.getMessage().contains("secret_token"));
    }

    @Test
    void unknownDeclaredColumnsRejectsNullList() {
        ChangeTrackingTriggerChecker checker = new ChangeTrackingTriggerChecker(catalog, dataSource);
        assertThrows(NullPointerException.class, () -> checker.unknownDeclaredColumns(null));
    }

    @Test
    void connectionFailureFailsStartupInsteadOfSkipping() throws Exception {
        when(dataSource.getConnection()).thenThrow(new SQLException("connection refused"));
        ChangeTrackingTriggerChecker checker = new ChangeTrackingTriggerChecker(catalog, dataSource);

        BeanInitializationException ex = assertThrows(
            BeanInitializationException.class,
            () -> checker.run(new DefaultApplicationArguments()));
        assertTrue(ex.getMessage().contains("无法连接数据库"));
    }

    @Test
    void parseTgArgsSplitsIgnoredAndMasked() {
        byte[] tgargs = "last_login_ip,last_login_time,preferences\0api_key\0".getBytes(StandardCharsets.UTF_8);
        ChangeTrackingTriggerChecker.DatabaseTrigger trigger =
            ChangeTrackingTriggerChecker.parseTgArgs("sys_user", tgargs);
        assertEquals("sys_user", trigger.tableName());
        assertEquals(Set.of("last_login_ip", "last_login_time", "preferences"), trigger.ignoredColumns());
        assertEquals(Set.of("api_key"), trigger.maskedColumns());
    }

    @Test
    void parseTgArgsEmptyMeansNoColumns() {
        ChangeTrackingTriggerChecker.DatabaseTrigger trigger =
            ChangeTrackingTriggerChecker.parseTgArgs("sys_role", new byte[0]);
        assertTrue(trigger.ignoredColumns().isEmpty());
        assertTrue(trigger.maskedColumns().isEmpty());
    }

    @Test
    void compareFlagsMissingExtraAndMismatch() {
        ChangeTrackingTableCatalog.TrackedTable user = new ChangeTrackingTableCatalog.TrackedTable(
            "sys_user", Set.of("last_login_ip"), Set.of());
        ChangeTrackingTableCatalog.TrackedTable role = new ChangeTrackingTableCatalog.TrackedTable(
            "sys_role", Set.of(), Set.of());
        ChangeTrackingTriggerChecker.DatabaseTrigger userTrigger =
            new ChangeTrackingTriggerChecker.DatabaseTrigger("sys_user", Set.of("preferences"), Set.of());
        ChangeTrackingTriggerChecker.DatabaseTrigger tenantTrigger =
            new ChangeTrackingTriggerChecker.DatabaseTrigger("sys_tenant", Set.of(), Set.of());

        ChangeTrackingTriggerChecker.Comparison comparison = ChangeTrackingTriggerChecker.compare(
            List.of(user, role), List.of(userTrigger, tenantTrigger));

        assertEquals(List.of("sys_role"), comparison.missingTriggers());
        assertEquals(List.of("sys_tenant"), comparison.extraTriggers());
        assertEquals(1, comparison.ignoredColumnMismatches().size());
        assertTrue(comparison.ignoredColumnMismatches().getFirst().contains("sys_user"));
        assertTrue(comparison.maskedColumnMismatches().isEmpty());
    }

    @Test
    void compareSplitsMaskedMismatchFromIgnored() {
        ChangeTrackingTableCatalog.TrackedTable user = new ChangeTrackingTableCatalog.TrackedTable(
            "sys_user", Set.of(), Set.of("secret_token"));
        ChangeTrackingTriggerChecker.DatabaseTrigger userTrigger =
            new ChangeTrackingTriggerChecker.DatabaseTrigger("sys_user", Set.of(), Set.of());

        ChangeTrackingTriggerChecker.Comparison comparison =
            ChangeTrackingTriggerChecker.compare(List.of(user), List.of(userTrigger));

        assertTrue(comparison.ignoredColumnMismatches().isEmpty());
        assertEquals(1, comparison.maskedColumnMismatches().size());
        assertTrue(comparison.maskedColumnMismatches().getFirst().contains("secret_token"));
    }

    @Test
    void parseTgArgsKeepsEmptyIgnoredSoMaskedIsNotShifted() {
        byte[] tgargs = "\0password\0".getBytes(StandardCharsets.UTF_8);
        ChangeTrackingTriggerChecker.DatabaseTrigger trigger =
            ChangeTrackingTriggerChecker.parseTgArgs("sys_user", tgargs);
        assertTrue(trigger.ignoredColumns().isEmpty());
        assertEquals(Set.of("password"), trigger.maskedColumns());
    }

    @Test
    void unknownColumnsReportsMissingDeclaredNames() {
        ChangeTrackingTableCatalog.TrackedTable table = new ChangeTrackingTableCatalog.TrackedTable(
            "sys_user", Set.of("no_such"), Set.of("also_missing"));
        List<String> unknown = ChangeTrackingTriggerChecker.unknownColumns(table, Set.of("id", "name"));
        assertEquals(List.of("表 sys_user 忽略列 no_such 不存在", "表 sys_user 遮罩列 also_missing 不存在"), unknown);
    }

    @Test
    void columnsOfKeepsTabsAndDropsOnlyEmptySegments() {
        assertEquals(Set.of("last_login_ip", "preferences"),
            ChangeTrackingTriggerChecker.columnsOf(" last_login_ip , , preferences "));
        assertEquals(Set.of("a", "\tb"), ChangeTrackingTriggerChecker.columnsOf("a,\tb"));
        assertEquals(Set.of("\t", "a", "b"), ChangeTrackingTriggerChecker.columnsOf("a,\t,b"));
        assertTrue(ChangeTrackingTriggerChecker.columnsOf("").isEmpty());
        assertTrue(ChangeTrackingTriggerChecker.columnsOf(null).isEmpty());
        assertTrue(ChangeTrackingTriggerChecker.columnsOf(" , , ").isEmpty());
        assertEquals(Set.of("a"), ChangeTrackingTriggerChecker.columnsOf("a, a"));
    }

    @Test
    void compareLastValueWinsAndKeepsFirstKeyOrder() {
        ChangeTrackingTableCatalog.TrackedTable firstUser = new ChangeTrackingTableCatalog.TrackedTable(
            "sys_user", Set.of("old"), Set.of());
        ChangeTrackingTableCatalog.TrackedTable role = new ChangeTrackingTableCatalog.TrackedTable(
            "sys_role", Set.of(), Set.of());
        ChangeTrackingTableCatalog.TrackedTable lastUser = new ChangeTrackingTableCatalog.TrackedTable(
            "sys_user", Set.of("new"), Set.of());
        ChangeTrackingTriggerChecker.DatabaseTrigger lastUserTrigger =
            new ChangeTrackingTriggerChecker.DatabaseTrigger("sys_user", Set.of("new"), Set.of());

        ChangeTrackingTriggerChecker.Comparison missingOrder = ChangeTrackingTriggerChecker.compare(
            List.of(firstUser, role, lastUser), List.of());
        assertEquals(List.of("sys_user", "sys_role"), missingOrder.missingTriggers());

        ChangeTrackingTriggerChecker.Comparison lastWins = ChangeTrackingTriggerChecker.compare(
            List.of(firstUser, role, lastUser), List.of(lastUserTrigger));
        assertEquals(List.of("sys_role"), lastWins.missingTriggers());
        assertTrue(lastWins.ignoredColumnMismatches().isEmpty());
    }

    @Test
    void compareCopyOfRejectsNullTableNameInMissingOrExtra() {
        ChangeTrackingTableCatalog.TrackedTable nullAnnotated =
            new ChangeTrackingTableCatalog.TrackedTable(null, Set.of(), Set.of());
        ChangeTrackingTriggerChecker.DatabaseTrigger nullTrigger =
            new ChangeTrackingTriggerChecker.DatabaseTrigger(null, Set.of(), Set.of());

        assertThrows(NullPointerException.class,
            () -> ChangeTrackingTriggerChecker.compare(List.of(nullAnnotated), List.of()));
        assertThrows(NullPointerException.class,
            () -> ChangeTrackingTriggerChecker.compare(List.of(), List.of(nullTrigger)));

        ChangeTrackingTriggerChecker.Comparison bothNull =
            ChangeTrackingTriggerChecker.compare(List.of(nullAnnotated), List.of(nullTrigger));
        assertTrue(bothNull.missingTriggers().isEmpty());
        assertTrue(bothNull.extraTriggers().isEmpty());
    }

    @Test
    void compareRejectsNullMissingAfterMatchingTablesAreCompared() {
        AtomicBoolean compared = new AtomicBoolean();
        ChangeTrackingTableCatalog.TrackedTable user = new ChangeTrackingTableCatalog.TrackedTable(
            "sys_user", recordingEqualsSet(Set.of("last_login_ip"), compared), Set.of());
        ChangeTrackingTableCatalog.TrackedTable nameless = new ChangeTrackingTableCatalog.TrackedTable(
            null, Set.of(), Set.of());
        ChangeTrackingTriggerChecker.DatabaseTrigger userTrigger =
            new ChangeTrackingTriggerChecker.DatabaseTrigger("sys_user", Set.of("preferences"), Set.of());

        assertThrows(NullPointerException.class,
            () -> ChangeTrackingTriggerChecker.compare(List.of(user, nameless), List.of(userTrigger)));
        assertTrue(compared.get());
    }

    @Test
    void compareRejectsNullExtraAfterMatchingTablesAreCompared() {
        AtomicBoolean compared = new AtomicBoolean();
        ChangeTrackingTableCatalog.TrackedTable user = new ChangeTrackingTableCatalog.TrackedTable(
            "sys_user", recordingEqualsSet(Set.of("last_login_ip"), compared), Set.of());
        ChangeTrackingTriggerChecker.DatabaseTrigger userTrigger =
            new ChangeTrackingTriggerChecker.DatabaseTrigger("sys_user", Set.of("preferences"), Set.of());
        ChangeTrackingTriggerChecker.DatabaseTrigger nameless =
            new ChangeTrackingTriggerChecker.DatabaseTrigger(null, Set.of(), Set.of());

        assertThrows(NullPointerException.class,
            () -> ChangeTrackingTriggerChecker.compare(List.of(user), List.of(userTrigger, nameless)));
        assertTrue(compared.get());
    }

    @Test
    void compareKeepsFirstSeenOrderForMissingAndExtra() {
        ChangeTrackingTableCatalog.TrackedTable role = new ChangeTrackingTableCatalog.TrackedTable(
            "sys_role", Set.of(), Set.of());
        ChangeTrackingTableCatalog.TrackedTable user = new ChangeTrackingTableCatalog.TrackedTable(
            "sys_user", Set.of(), Set.of());
        ChangeTrackingTriggerChecker.DatabaseTrigger tenant =
            new ChangeTrackingTriggerChecker.DatabaseTrigger("sys_tenant", Set.of(), Set.of());
        ChangeTrackingTriggerChecker.DatabaseTrigger org =
            new ChangeTrackingTriggerChecker.DatabaseTrigger("sys_org", Set.of(), Set.of());

        ChangeTrackingTriggerChecker.Comparison comparison =
            ChangeTrackingTriggerChecker.compare(List.of(role, user), List.of(tenant, org));

        assertEquals(List.of("sys_role", "sys_user"), comparison.missingTriggers());
        assertEquals(List.of("sys_tenant", "sys_org"), comparison.extraTriggers());
    }

    @Test
    void compareEmptyCollectionsStayEmpty() {
        ChangeTrackingTriggerChecker.Comparison comparison =
            ChangeTrackingTriggerChecker.compare(List.of(), List.of());
        assertTrue(comparison.missingTriggers().isEmpty());
        assertTrue(comparison.extraTriggers().isEmpty());
        assertTrue(comparison.ignoredColumnMismatches().isEmpty());
        assertTrue(comparison.maskedColumnMismatches().isEmpty());
    }

    @Test
    void compareAndColumnsOfReturnImmutableViews() {
        ChangeTrackingTriggerChecker.Comparison comparison =
            ChangeTrackingTriggerChecker.compare(List.of(), List.of());
        assertThrows(UnsupportedOperationException.class, () -> comparison.missingTriggers().add("sys_user"));
        Set<String> columns = ChangeTrackingTriggerChecker.columnsOf("a");
        assertThrows(UnsupportedOperationException.class, () -> columns.add("b"));
        List<String> unknown = ChangeTrackingTriggerChecker.unknownColumns(
            new ChangeTrackingTableCatalog.TrackedTable("sys_user", Set.of(), Set.of()), Set.of());
        assertThrows(UnsupportedOperationException.class, () -> unknown.add("x"));
    }

    private static Set<String> recordingEqualsSet(Set<String> values, AtomicBoolean equalsCalled) {
        Set<String> delegate = Set.copyOf(values);
        return new AbstractSet<>() {
            @Override
            public Iterator<String> iterator() {
                return delegate.iterator();
            }

            @Override
            public int size() {
                return delegate.size();
            }

            @Override
            public boolean equals(Object other) {
                equalsCalled.set(true);
                return delegate.equals(other);
            }

            @Override
            public int hashCode() {
                return delegate.hashCode();
            }
        };
    }
}
