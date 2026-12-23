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

package cn.zclabs.panova.modules.system.application.service;

import cn.zclabs.panova.infrastructure.ipregion.IpRegionLookup;
import cn.zclabs.panova.infrastructure.log.login.LoginLogRecorder;
import cn.zclabs.panova.infrastructure.security.session.SessionRevocationManager;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.infrastructure.security.token.RefreshTokenManager;
import cn.zclabs.panova.modules.system.application.assembler.SysLoginSessionAssembler;
import cn.zclabs.panova.modules.system.domain.entity.SysLoginSession;
import cn.zclabs.panova.modules.system.api.enums.LoginSessionRevokeReason;
import cn.zclabs.panova.modules.system.domain.repository.SysLoginSessionRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Objects;
import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户停用后的会话撤销：外层 afterCommit 内 REQUIRES_NEW 已提交且会话失效已执行，外层回滚不触发
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-22
 */
@SpringJUnitConfig(classes = SysLoginSessionRevokeTransactionTest.Config.class)
class SysLoginSessionRevokeTransactionTest {

    /**
     * 事务与会话撤销测试使用的租户 ID
     */
    private static final Long TENANT_ID = 88L;

    /**
     * 管理测试事务，验证提交后回调的执行边界
     */
    @Autowired
    private PlatformTransactionManager transactionManager;

    /**
     * 为数据库相关测试提供连接的数据源
     */
    @Autowired
    private DataSource dataSource;

    /**
     * 读写隔离测试数据并核对事务结果的 JDBC 入口
     */
    @Autowired
    private JdbcTemplate jdbcTemplate;

    /**
     * 被测登录会话服务，验证会话撤销与事务行为
     */
    @Autowired
    private SysLoginSessionService loginSessionService;

    /**
     * 测试中的会话撤销入口，用于核对缓存或令牌副作用
     */
    @Autowired
    private SessionRevocationManager sessionRevocationManager;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM session_revoke_probe");
        jdbcTemplate.update("DELETE FROM outer_marker");
        reset(sessionRevocationManager);
    }

    @Test
    void afterOuterCommitRevokeWriteIsCommitted() {
        AtomicBoolean outerStillActiveWhenAfterCommitStarts = new AtomicBoolean();
        AtomicInteger probeVisibleOnNewConnection = new AtomicInteger(-1);
        AtomicBoolean sessionInvalidatedInsideAfterCommit = new AtomicBoolean();
        TransactionTemplate outer = new TransactionTemplate(transactionManager);
        outer.executeWithoutResult(status -> {
            jdbcTemplate.update("INSERT INTO outer_marker(id) VALUES (1)");
            registerRevokeAfterCommit(
                outerStillActiveWhenAfterCommitStarts,
                probeVisibleOnNewConnection,
                sessionInvalidatedInsideAfterCommit);
        });

        assertTrue(outerStillActiveWhenAfterCommitStarts.get());
        assertEquals(1, probeVisibleOnNewConnection.get());
        assertTrue(sessionInvalidatedInsideAfterCommit.get());
        verify(sessionRevocationManager).revokeSessionByAccessTokenHash(2L, "hash");
        assertEquals(1, count("session_revoke_probe"));
    }

    @Test
    void outerRollbackDoesNotRevoke() {
        TransactionTemplate outer = new TransactionTemplate(transactionManager);
        assertThrows(IllegalStateException.class, () -> outer.executeWithoutResult(status -> {
            jdbcTemplate.update("INSERT INTO outer_marker(id) VALUES (1)");
            registerRevokeAfterCommit(new AtomicBoolean(), new AtomicInteger(-1), new AtomicBoolean());
            throw new IllegalStateException("rollback outer");
        }));

        assertEquals(0, count("outer_marker"));
        assertEquals(0, count("session_revoke_probe"));
        verify(sessionRevocationManager, never()).revokeSessionByAccessTokenHash(any(), any());
    }

    private void registerRevokeAfterCommit(
        AtomicBoolean outerStillActiveWhenAfterCommitStarts,
        AtomicInteger probeVisibleOnNewConnection,
        AtomicBoolean sessionInvalidatedInsideAfterCommit) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()
            || !TransactionSynchronizationManager.isActualTransactionActive()) {
            loginSessionService.revokeActiveByTenantId(TENANT_ID, LoginSessionRevokeReason.TENANT_DISABLED);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                outerStillActiveWhenAfterCommitStarts.set(
                    TransactionSynchronizationManager.isActualTransactionActive());
                loginSessionService.revokeActiveByTenantId(TENANT_ID, LoginSessionRevokeReason.TENANT_DISABLED);
                probeVisibleOnNewConnection.set(countOnNewConnection("session_revoke_probe"));
                sessionInvalidatedInsideAfterCommit.set(
                    !mockingDetails(sessionRevocationManager).getInvocations().isEmpty());
            }
        });
    }

    private int count(String table) {
        Integer value = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
        return Objects.requireNonNullElse(value, 0);
    }

    private int countOnNewConnection(String table) {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("SELECT COUNT(*) FROM " + table)) {
            if (!resultSet.next()) {
                return 0;
            }
            return resultSet.getInt(1);
        } catch (SQLException ex) {
            throw new IllegalStateException("新连接读取已提交数据失败", ex);
        }
    }

    @Configuration
    @EnableTransactionManagement(proxyTargetClass = true)
    static class Config {

        @Bean
        DataSource dataSource() {
            return new EmbeddedDatabaseBuilder()
                .setType(EmbeddedDatabaseType.H2)
                .setName("session-revoke-requires-new")
                .addScript("classpath:cn/zclabs/panova/modules/system/application/service/session-revoke-probe.sql")
                .build();
        }

        @Bean
        JdbcTemplate jdbcTemplate(DataSource dataSource) {
            return new JdbcTemplate(dataSource);
        }

        @Bean
        PlatformTransactionManager transactionManager(DataSource dataSource) {
            return new DataSourceTransactionManager(dataSource);
        }

        @Bean
        SessionRevocationManager sessionRevocationManager() {
            return mock(SessionRevocationManager.class);
        }

        @Bean
        SysLoginSessionRepository loginSessionRepository(JdbcTemplate jdbcTemplate) {
            SysLoginSessionRepository repository = mock(SysLoginSessionRepository.class);
            SysLoginSession session = SysLoginSession.builder()
                .id(1L)
                .userId(2L)
                .tenantId(TENANT_ID)
                .accessTokenHash("hash")
                .loginDevice("WEB")
                .build();
            when(repository.findActiveByTenantId(TENANT_ID)).thenReturn(List.of(session));
            when(repository.revokeAllActiveByTenantId(eq(TENANT_ID), any())).thenAnswer(invocation -> {
                Long tenantId = invocation.getArgument(0);
                jdbcTemplate.update("INSERT INTO session_revoke_probe(tenant_id) VALUES (?)", tenantId);
                return 1;
            });
            return repository;
        }

        @Bean
        SysLoginSessionService loginSessionService(
            SysLoginSessionRepository loginSessionRepository,
            SessionRevocationManager sessionRevocationManager) {
            return new SysLoginSessionService(
                loginSessionRepository,
                mock(SysUserRepository.class),
                mock(SysLoginSessionAssembler.class),
                mock(RefreshTokenManager.class),
                mock(SysSettingValueService.class),
                mock(IpRegionLookup.class),
                sessionRevocationManager,
                mock(UserContextCache.class),
                mock(LoginLogRecorder.class),
                mock(org.springframework.context.ApplicationEventPublisher.class));
        }
    }
}
