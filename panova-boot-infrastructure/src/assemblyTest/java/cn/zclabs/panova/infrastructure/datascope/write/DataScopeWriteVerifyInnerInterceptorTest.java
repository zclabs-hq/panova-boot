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

package cn.zclabs.panova.infrastructure.datascope.write;

import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.infrastructure.datascope.DataScopeInnerInterceptor;
import cn.zclabs.panova.infrastructure.datascope.DataScopeRuntimeProvider;
import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeAssignment;
import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeCompiler;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceRegistry;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.incrementer.DefaultIdentifierGenerator;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import cn.zclabs.panova.common.context.DataScopeContext;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.DataScopeType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.infrastructure.tablefilter.compile.ResourceFilterCompiler;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.ExecutorType;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 写入复查：业务只调用 Mapper，越权的新值在提交前被发现并整体回滚，复查次数与行数无关
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
class DataScopeWriteVerifyInnerInterceptorTest {

    /**
     * 部门 200 的用户只能写部门 200 的订单
     */
    private static final DataResourceMetadata RESOURCE = DataResourceMetadata.builder()
        .code("biz.order")
        .labelKey("订单")
        .tableName("biz_order")
        .entityType(VerifyOrderDO.class)
        .ownerColumn("created_by")
        .orgColumn("org_id")
        .deptColumn("dept_id")
        .filterFields(List.of("billType"))
        .build();

    /**
     * H2 内存库，PostgreSQL 兼容模式
     */
    private JdbcDataSource dataSource;

    /**
     * 装配完整拦截器链的会话工厂
     */
    private SqlSessionFactory sqlSessionFactory;

    /**
     * 当前测试会话，复查计数使用同一会话以共享事务
     */
    private SqlSession session;

    /**
     * 复查计数调用次数
     */
    private final AtomicInteger countCalls = new AtomicInteger();

    @BeforeEach
    void setUp() throws Exception {
        // 订单初始属于授权范围内的部门 200
        dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:write_verify_" + UuidUtils.compactUuid()
            + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        dataSource.setUser("sa");
        dataSource.setPassword("");
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("""
                CREATE TABLE biz_order (
                    id BIGINT PRIMARY KEY,
                    created_by BIGINT,
                    org_id BIGINT,
                    dept_id BIGINT,
                    bill_type VARCHAR(32),
                    remark VARCHAR(64),
                    deleted INT NOT NULL DEFAULT 0
                )
                """);
            statement.execute("INSERT INTO biz_order (id, created_by, org_id, dept_id, bill_type, remark) "
                + "VALUES (1, 7, 10, 200, 'A', 'in')");
        }

        DataResourceRegistry registry = mock(DataResourceRegistry.class);
        when(registry.findByTableName("biz_order")).thenReturn(Optional.of(RESOURCE));
        when(registry.tableNames()).thenReturn(List.of("biz_order"));
        DataScopeRuntimeProvider runtime = mock(DataScopeRuntimeProvider.class);
        when(runtime.listAssignments(any(), any())).thenReturn(List.of(
            new DataScopeAssignment(DataScopeType.DEPT, List.of(), null)));
        DataScopeCompiler compiler = new DataScopeCompiler(runtime, mock(ResourceFilterCompiler.class));

        // 提交前复查使用同一写入会话，才能读取当前事务尚未提交的记录
        DataScopeRowCounter counter = new DataScopeRowCounter() {
            @Override
            public void flushStatements() {
                session.flushStatements();
            }

            @Override
            public long countByIds(DataResourceMetadata resource, Collection<Long> ids) {
                countCalls.incrementAndGet();
                QueryWrapper<VerifyOrderDO> wrapper = new QueryWrapper<>();
                wrapper.in("id", ids);
                return session.getMapper(VerifyOrderMapper.class).selectCount(wrapper);
            }
        };

        MybatisPlusInterceptor mp = new MybatisPlusInterceptor();
        mp.addInnerInterceptor(new DataScopeInnerInterceptor(registry, compiler));
        mp.addInnerInterceptor(new DataScopeWriteVerifyInnerInterceptor(registry, counter));

        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        configuration.addInterceptor(mp);
        configuration.setEnvironment(new Environment("test", new JdbcTransactionFactory(), dataSource));
        GlobalConfigUtils.getGlobalConfig(configuration).setIdentifierGenerator(DefaultIdentifierGenerator.getInstance());
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, ""), VerifyOrderDO.class);
        configuration.addMapper(VerifyOrderMapper.class);
        sqlSessionFactory = new SqlSessionFactoryBuilder().build(configuration);

        UserContextHolder.set(new UserContext(7L, "acct", "name", null, null,
            List.of(10L), List.of("R"), List.of(10L), 10L, "org",
            List.of(200L), 200L, "dept", List.of(),
            List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null));
        DataScopeContextHolder.set(DataScopeContext.scoped());
    }

    @AfterEach
    void tearDown() {
        if (session != null) {
            session.close();
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
        TransactionSynchronizationManager.setActualTransactionActive(false);
        DataScopeContextHolder.clear();
        UserContextHolder.clear();
    }

    @Test
    void insertInsideWriteScopeCommits() throws Exception {
        inTransaction(ExecutorType.SIMPLE, mapper -> mapper.insert(order(10L, 200L)));

        assertTrue(exists(10L));
        assertEquals(1, countCalls.get());
    }

    @Test
    void insertOutsideWriteScopeRollsBackWholeTransaction() {
        assertThrows(BizException.class, () -> inTransaction(ExecutorType.SIMPLE, mapper -> {
            mapper.insert(order(10L, 200L));
            mapper.insert(order(11L, 999L));
        }));

        assertFalse(exists(10L));
        assertFalse(exists(11L));
    }

    @Test
    void generatedKeysAreReadAtCommitTime() throws Exception {
        List<VerifyOrderDO> orders = new ArrayList<>();
        inTransaction(ExecutorType.BATCH, mapper -> {
            for (int index = 0; index < 3; index++) {
                VerifyOrderDO order = order(null, 200L);
                mapper.insert(order);
                orders.add(order);
            }
        });

        assertEquals(1, countCalls.get());
        assertTrue(orders.stream().allMatch(order -> exists(order.getId())));
    }

    @Test
    void generatedKeyOutsideWriteScopeRollsBack() {
        VerifyOrderDO order = order(null, 999L);

        assertThrows(BizException.class, () -> inTransaction(ExecutorType.SIMPLE, mapper -> mapper.insert(order)));

        assertFalse(exists(order.getId()));
    }

    @Test
    void batchInsertRechecksInChunksNotPerRow() throws Exception {
        inTransaction(ExecutorType.BATCH, mapper -> {
            for (long id = 100; id < 2600; id++) {
                mapper.insert(order(id, 200L));
            }
        });

        assertEquals(3, countCalls.get());
        assertTrue(exists(2599L));
    }

    @Test
    void updateMovingRowOutOfScopeRollsBack() {
        VerifyOrderDO patch = new VerifyOrderDO();
        patch.setId(1L);
        patch.setDeptId(999L);

        assertThrows(BizException.class, () -> inTransaction(ExecutorType.SIMPLE, mapper -> {
            assertEquals(1, mapper.updateById(patch));
        }));

        assertEquals(200L, deptOf(1L));
    }

    @Test
    void updateOfUncontrolledColumnSkipsRecheck() throws Exception {
        VerifyOrderDO patch = new VerifyOrderDO();
        patch.setId(1L);
        patch.setRemark("changed");

        inTransaction(ExecutorType.SIMPLE, mapper -> assertEquals(1, mapper.updateById(patch)));

        assertEquals(0, countCalls.get());
    }

    @Test
    void rowDeletedInSameTransactionIsNotViolation() throws Exception {
        inTransaction(ExecutorType.SIMPLE, mapper -> {
            mapper.insert(order(10L, 200L));
            mapper.deleteById(10L);
        });

        assertEquals(2, countCalls.get(), "范围内计数不足时，再统计仍存在的行");
    }

    @Test
    void deletedRowDoesNotHideAnotherOutOfScopeRow() {
        assertThrows(BizException.class, () -> inTransaction(ExecutorType.SIMPLE, mapper -> {
            mapper.insert(order(10L, 200L));
            mapper.deleteById(10L);
            mapper.insert(order(11L, 999L));
        }));

        assertFalse(exists(11L));
    }

    @Test
    void controlledUpdateWithoutEntityIsDeniedBeforeWrite() {
        assertDenied(assertThrows(RuntimeException.class, () -> inTransaction(ExecutorType.SIMPLE,
            mapper -> mapper.updateDept(1L, 999L))));

        assertEquals(200L, deptOf(1L));
    }

    @Test
    void controlledWriteOutsideTransactionIsDenied() {
        session = sqlSessionFactory.openSession(true);

        assertDenied(assertThrows(RuntimeException.class,
            () -> session.getMapper(VerifyOrderMapper.class).insert(order(10L, 200L))));
        assertFalse(exists(10L));
    }

    @Test
    void unscopedWriteKeepsExplicitExemption() {
        assertDoesNotThrow(() -> inTransaction(ExecutorType.SIMPLE,
            mapper -> DataScopeContextHolder.runUnscoped(() -> mapper.insert(order(10L, 999L)))));

        assertTrue(exists(10L));
        assertEquals(0, countCalls.get());
    }

    /**
     * 用 MyBatis 会话模拟 Spring 事务的提交前回调
     * 提交前复查通过后提交，写入或复查失败时回滚
     *
     * @param executorType 执行器类型
     * @param work         写入操作
     * @throws Exception 写入或提交前复查失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private void inTransaction(ExecutorType executorType, MapperWork work) throws Exception {
        // 启用 Spring 事务同步，让写入拦截器登记提交前复查
        session = sqlSessionFactory.openSession(executorType, false);
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);

        try {
            work.run(session.getMapper(VerifyOrderMapper.class));
            for (TransactionSynchronization synchronization : TransactionSynchronizationManager.getSynchronizations()) {
                synchronization.beforeCommit(false);
            }
            session.commit();
            completion(TransactionSynchronization.STATUS_COMMITTED);
        } catch (Exception | Error exception) {
            session.rollback(true);
            completion(TransactionSynchronization.STATUS_ROLLED_BACK);
            throw exception;
        }
    }

    /**
     * 通知同步回调事务结束并关闭同步
     *
     * @param status 事务结束状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private static void completion(int status) {
        List<TransactionSynchronization> synchronizations = new ArrayList<>(
            TransactionSynchronizationManager.getSynchronizations());
        TransactionSynchronizationManager.clearSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(false);
        synchronizations.forEach(synchronization -> synchronization.afterCompletion(status));
    }

    /**
     * 写入前拒绝由 MyBatis 包装为持久化异常，根因必须是数据范围拒绝
     *
     * @param thrown 捕获的异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private static void assertDenied(Throwable thrown) {
        Throwable cause = thrown;
        while (cause != null && !(cause instanceof BizException)) {
            cause = cause.getCause();
        }
        assertTrue(cause instanceof BizException biz
            && biz.getResultCode() == cn.zclabs.panova.common.enums.ResultCode.DATA_SCOPE_RUNTIME_DENIED, thrown.toString());
    }

    private static VerifyOrderDO order(Long id, Long deptId) {
        VerifyOrderDO order = new VerifyOrderDO();
        order.setId(id);
        order.setCreatedBy(7L);
        order.setOrgId(10L);
        order.setDeptId(deptId);
        order.setBillType("A");
        return order;
    }

    private boolean exists(Long id) {
        return deptOf(id) != null;
    }

    private Long deptOf(Long id) {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("SELECT dept_id FROM biz_order WHERE id = " + id)) {
            return resultSet.next() ? resultSet.getLong(1) : null;
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    /**
     * 测试内的写入操作
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @FunctionalInterface
    private interface MapperWork {

        /**
         * 使用 Mapper 执行写入
         *
         * @param mapper 订单 Mapper
         * @throws Exception 写入失败
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-22
         */
        void run(VerifyOrderMapper mapper) throws Exception;
    }

    /**
     * 测试订单表
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @TableName("biz_order")
    public static class VerifyOrderDO {

        /**
         * 主键
         */
        @TableId(type = IdType.ASSIGN_ID)
        private Long id;

        /**
         * 归属人
         */
        private Long createdBy;

        /**
         * 组织
         */
        private Long orgId;

        /**
         * 部门
         */
        private Long deptId;

        /**
         * 单据类型，授权筛选字段
         */
        private String billType;

        /**
         * 备注，不参与授权
         */
        private String remark;

        /**
         * 逻辑删除
         */
        @TableLogic
        private Integer deleted;

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public Long getCreatedBy() {
            return createdBy;
        }

        public void setCreatedBy(Long createdBy) {
            this.createdBy = createdBy;
        }

        public Long getOrgId() {
            return orgId;
        }

        public void setOrgId(Long orgId) {
            this.orgId = orgId;
        }

        public Long getDeptId() {
            return deptId;
        }

        public void setDeptId(Long deptId) {
            this.deptId = deptId;
        }

        public String getBillType() {
            return billType;
        }

        public void setBillType(String billType) {
            this.billType = billType;
        }

        public String getRemark() {
            return remark;
        }

        public void setRemark(String remark) {
            this.remark = remark;
        }

        public Integer getDeleted() {
            return deleted;
        }

        public void setDeleted(Integer deleted) {
            this.deleted = deleted;
        }
    }

    /**
     * 测试订单 Mapper
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public interface VerifyOrderMapper extends BaseMapper<VerifyOrderDO> {

        /**
         * 不携带 DO 的受控列更新，无法确定写入主键
         *
         * @param id     订单
         * @param deptId 新部门
         * @return {@code int} 影响行数
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-22
         */
        int updateDept(@Param("id") Long id, @Param("deptId") Long deptId);
    }
}
