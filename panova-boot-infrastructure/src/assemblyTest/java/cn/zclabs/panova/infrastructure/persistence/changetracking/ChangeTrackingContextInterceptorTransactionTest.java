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

package cn.zclabs.panova.infrastructure.persistence.changetracking;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.transaction.Transaction;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * 用真实事务管理器验证 GUC 标记随 REQUIRES_NEW 挂起和恢复
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-05
 */
@ExtendWith(MockitoExtension.class)
class ChangeTrackingContextInterceptorTransactionTest {

    @Mock
    private ChangeTrackingTableCatalog catalog;

    @Mock
    private Executor executor;

    @Mock
    private Transaction transaction;

    @Mock
    private Connection connection;

    @Mock
    private PreparedStatement preparedStatement;

    @Mock
    private MappedStatement mappedStatement;

    /**
     * 被测拦截器
     */
    private ChangeTrackingContextInterceptor interceptor;

    @BeforeAll
    static void registerTables() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        GlobalConfig globalConfig = GlobalConfigUtils.defaults();
        globalConfig.getDbConfig().setLogicDeleteField("deleted");
        GlobalConfigUtils.setGlobalConfig(configuration, globalConfig);
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        TableInfoHelper.initTableInfo(assistant, ChangeTrackingContextInterceptorTest.TrackedProbeDO.class);
    }

    @BeforeEach
    void setUp() {
        interceptor = new ChangeTrackingContextInterceptor(catalog);
    }

    @Test
    void requiresNewWritesSetConfigAgainAndRestoresOuterFlag() throws Exception {
        AtomicInteger setConfig = new AtomicInteger();
        TransactionSynchronizationManager.unbindResourceIfPossible(ChangeTrackingContextInterceptor.CONTEXT_BOUND_RESOURCE);
        TransactionSynchronizationManager.clear();
        when(mappedStatement.getSqlCommandType()).thenReturn(SqlCommandType.INSERT);
        when(mappedStatement.getId()).thenReturn(ChangeTrackingContextInterceptorTest.TrackedProbeMapper.class.getName() + ".insert");
        when(catalog.trackedTables()).thenReturn(Set.of("t_tracked_probe"));
        assertEquals("t_tracked_probe", interceptor.tableNameOf(mappedStatement));
        when(executor.getTransaction()).thenReturn(transaction);
        when(transaction.getConnection()).thenReturn(connection);
        when(connection.prepareStatement(ChangeTrackingContextInterceptor.SET_CONFIG_SQL)).thenAnswer(invocation -> {
            setConfig.incrementAndGet();
            return preparedStatement;
        });

        DataSource dataSource = new EmbeddedDatabaseBuilder()
            .setType(EmbeddedDatabaseType.H2)
            .generateUniqueName(true)
            .build();
        PlatformTransactionManager transactionManager = new DataSourceTransactionManager(dataSource);
        TransactionTemplate outer = new TransactionTemplate(transactionManager);
        TransactionTemplate inner = new TransactionTemplate(transactionManager);
        inner.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        outer.execute(status -> {
            assertTrue(TransactionSynchronizationManager.isActualTransactionActive());
            interceptor.beforeUpdate(executor, mappedStatement, new Object());
            assertEquals(1, setConfig.get());
            inner.execute(innerStatus -> {
                assertTrue(TransactionSynchronizationManager.isActualTransactionActive());
                interceptor.beforeUpdate(executor, mappedStatement, new Object());
                assertEquals(2, setConfig.get());
                return null;
            });
            interceptor.beforeUpdate(executor, mappedStatement, new Object());
            assertEquals(2, setConfig.get());
            return null;
        });

        assertEquals(2, setConfig.get());
        assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
        assertFalse(TransactionSynchronizationManager.isSynchronizationActive());
    }
}
