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

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils;
import cn.zclabs.panova.common.context.OriginContext;
import cn.zclabs.panova.common.context.OriginContextHolder;
import cn.zclabs.panova.common.context.ThreadContext;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.LogSource;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.infrastructure.log.LogInstance;
import cn.zclabs.panova.infrastructure.persistence.dataobject.BaseDO;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogHeaderDTO;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.transaction.Transaction;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.Serial;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 拦截器：非追踪表不写 GUC，追踪表用事务级 set_config，表名来自 MappedStatement id
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-05
 */
@ExtendWith(MockitoExtension.class)
class ChangeTrackingContextInterceptorTest {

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
     * 被测数据库日志上下文拦截器
     */
    private ChangeTrackingContextInterceptor interceptor;

    @BeforeAll
    static void registerTables() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        GlobalConfig globalConfig = GlobalConfigUtils.defaults();
        globalConfig.getDbConfig().setLogicDeleteField("deleted");
        GlobalConfigUtils.setGlobalConfig(configuration, globalConfig);
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        TableInfoHelper.initTableInfo(assistant, TrackedProbeDO.class);
        TableInfoHelper.initTableInfo(assistant, PlainProbeDO.class);
    }

    @AfterEach
    void clearContexts() {
        ThreadContext.clearAll();
    }

    @BeforeEach
    void setUp() {
        interceptor = new ChangeTrackingContextInterceptor(catalog);
    }

    @Test
    void nonTrackedTableDoesNotCallSetConfig() throws Exception {
        when(mappedStatement.getSqlCommandType()).thenReturn(SqlCommandType.UPDATE);
        when(mappedStatement.getId()).thenReturn(PlainProbeMapper.class.getName() + ".updateById");
        when(catalog.trackedTables()).thenReturn(Set.of("t_tracked_probe"));

        interceptor.beforeUpdate(executor, mappedStatement, new Object());

        verify(executor, never()).getTransaction();
        assertEquals("t_plain_probe", interceptor.tableNameOf(mappedStatement));
    }

    @Test
    void selectDoesNotCallSetConfig() throws Exception {
        when(mappedStatement.getSqlCommandType()).thenReturn(SqlCommandType.SELECT);

        interceptor.beforeUpdate(executor, mappedStatement, new Object());

        verify(catalog, never()).trackedTables();
        verify(executor, never()).getTransaction();
    }

    @Test
    void trackedTableIssuesTransactionScopedSetConfig() throws Exception {
        bindAlice();
        when(mappedStatement.getSqlCommandType()).thenReturn(SqlCommandType.INSERT);
        when(mappedStatement.getId()).thenReturn(TrackedProbeMapper.class.getName() + ".insert");
        when(catalog.trackedTables()).thenReturn(Set.of("t_tracked_probe"));
        when(executor.getTransaction()).thenReturn(transaction);
        when(transaction.getConnection()).thenReturn(connection);
        when(connection.prepareStatement(ChangeTrackingContextInterceptor.SET_CONFIG_SQL)).thenReturn(preparedStatement);

        interceptor.beforeUpdate(executor, mappedStatement, new Object());

        assertEquals("t_tracked_probe", interceptor.tableNameOf(mappedStatement));
        verify(connection).prepareStatement("SELECT set_config(?, ?, true)");
        verify(preparedStatement).setString(1, ChangeTrackingContextInterceptor.CONTEXT_SETTING);
        ArgumentCaptor<String> jsonCaptor = ArgumentCaptor.forClass(String.class);
        verify(preparedStatement).setString(eq(2), jsonCaptor.capture());
        verify(preparedStatement).execute();
        String json = jsonCaptor.getValue();
        assertTrue(json.contains("\"tenantId\":9"));
        assertTrue(json.contains("\"occurredAt\":\""));
        assertTrue(json.contains("\"traceId\":\"trace-1\""));
        assertTrue(json.contains("\"actorId\":42"));
        assertTrue(json.contains("\"actorName\":\"Alice\""));
        assertTrue(json.contains("\"source\":\"WEB\""));
        // 不在请求线程上，没有客户端 IP
        assertTrue(json.contains("\"clientIp\":null"));
        assertTrue(json.contains("\"instance_id\":\"%s\"".formatted(LogInstance.ID)));
    }

    @Test
    void contextPayloadKeepsMissingIpAsNull() {
        Instant now = Instant.now();
        LogHeaderDTO header = new LogHeaderDTO(UuidUtils.generateV7(), now, now, null, null, null, null, LogSource.SYSTEM,
            null, null);
        Map<String, Object> payload = ChangeTrackingContextInterceptor.contextPayload(header, Map.of());
        assertTrue(payload.containsKey("clientIp"));
        assertNull(payload.get("clientIp"));
    }

    @Test
    void catalogFailureDoesNotPropagate() {
        when(mappedStatement.getSqlCommandType()).thenReturn(SqlCommandType.UPDATE);
        when(mappedStatement.getId()).thenReturn(TrackedProbeMapper.class.getName() + ".updateById");
        when(catalog.trackedTables()).thenThrow(new IllegalStateException("扫描失败"));

        assertDoesNotThrow(() -> interceptor.beforeUpdate(executor, mappedStatement, new Object()));
        verify(executor, never()).getTransaction();
    }

    @Test
    void writesSetConfigOncePerTransaction() throws Exception {
        when(mappedStatement.getSqlCommandType()).thenReturn(SqlCommandType.INSERT);
        when(mappedStatement.getId()).thenReturn(TrackedProbeMapper.class.getName() + ".insert");
        when(catalog.trackedTables()).thenReturn(Set.of("t_tracked_probe"));
        when(executor.getTransaction()).thenReturn(transaction);
        when(transaction.getConnection()).thenReturn(connection);
        when(connection.prepareStatement(ChangeTrackingContextInterceptor.SET_CONFIG_SQL)).thenReturn(preparedStatement);
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();
        try {
            interceptor.beforeUpdate(executor, mappedStatement, new Object());
            interceptor.beforeUpdate(executor, mappedStatement, new Object());
            verify(preparedStatement, times(1)).execute();
        } finally {
            completeAndClearSynchronization();
        }
    }

    @Test
    void prepareFailureDoesNotBindAndRetriesNextWrite() throws Exception {
        completeAndClearSynchronization();
        stubTrackedInsert();
        java.util.concurrent.atomic.AtomicInteger prepares = new java.util.concurrent.atomic.AtomicInteger();
        when(connection.prepareStatement(ChangeTrackingContextInterceptor.SET_CONFIG_SQL)).thenAnswer(invocation -> {
            if (prepares.getAndIncrement() == 0) {
                throw new java.sql.SQLException("prepare failed");
            }
            return preparedStatement;
        });
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();
        try {
            interceptor.beforeUpdate(executor, mappedStatement, new Object());
            interceptor.beforeUpdate(executor, mappedStatement, new Object());
            verify(preparedStatement, times(1)).execute();
            assertEquals(1, TransactionSynchronizationManager.getSynchronizations().size());
        } finally {
            completeAndClearSynchronization();
        }
    }

    /**
     * Spring 7 的 {@code clear()} 不再解绑 resources，必须先走 afterCompletion
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    private static void completeAndClearSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.getSynchronizations()
                .forEach(sync -> sync.afterCompletion(
                    org.springframework.transaction.support.TransactionSynchronization.STATUS_COMMITTED));
        }
        TransactionSynchronizationManager.unbindResourceIfPossible(ChangeTrackingContextInterceptor.CONTEXT_BOUND_RESOURCE);
        TransactionSynchronizationManager.clear();
    }

    /**
     * 绑定租户 9 下的用户 Alice 和请求入口，模拟已登录的写请求
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    private static void bindAlice() {
        MDC.put(ThreadContext.TRACE_ID_MDC_KEY, "trace-1");
        WorkspaceTestSupport.bindUser(new UserContext(42L, "alice", "Alice", null, null, List.of(), List.of(), List.of(),
            null, null, List.of(), null, null, List.of(), List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null));
        WorkspaceTestSupport.enter(9L);
        OriginContextHolder.set(OriginContext.web());
    }

    private void stubTrackedInsert() throws Exception {
        when(mappedStatement.getSqlCommandType()).thenReturn(SqlCommandType.INSERT);
        when(mappedStatement.getId()).thenReturn(TrackedProbeMapper.class.getName() + ".insert");
        when(catalog.trackedTables()).thenReturn(Set.of("t_tracked_probe"));
        when(executor.getTransaction()).thenReturn(transaction);
        when(transaction.getConnection()).thenReturn(connection);
    }

    /**
     * 追踪表 Mapper
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    interface TrackedProbeMapper extends BaseMapper<TrackedProbeDO> {
    }

    /**
     * 非追踪表 Mapper
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    interface PlainProbeMapper extends BaseMapper<PlainProbeDO> {
    }

    /**
     * 追踪探测实体
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @ChangeTracked
    @TableName("t_tracked_probe")
    static class TrackedProbeDO extends BaseDO {

            @Serial
        private static final long serialVersionUID = -6089060589400662513L;

        /**
         * 用于验证普通字段采集行为的测试名称
         */
        private String name;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }
    }

    /**
     * 非追踪探测实体
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @TableName("t_plain_probe")
    static class PlainProbeDO extends BaseDO {

            @Serial
        private static final long serialVersionUID = 6380815851897942558L;

        /**
         * 用于验证普通字段采集行为的测试名称
         */
        private String name;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }
    }
}
