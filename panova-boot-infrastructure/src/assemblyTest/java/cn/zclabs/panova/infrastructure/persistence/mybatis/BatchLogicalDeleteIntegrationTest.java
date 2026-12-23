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

package cn.zclabs.panova.infrastructure.persistence.mybatis;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.exceptions.MybatisPlusException;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.BlockAttackInnerInterceptor;
import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeCompiler;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceRegistry;
import cn.zclabs.panova.infrastructure.datascope.write.persistence.DataScopeRowCountMapper;
import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeTrackingTableCatalog;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTableRegistry;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantLineScopeHandler;
import cn.zclabs.panova.infrastructure.tablefilter.FilterFieldPlaceholder;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterStatementRegistry;
import cn.zclabs.panova.modules.system.application.assembler.SysIdentityAssembler;
import cn.zclabs.panova.modules.system.application.assembler.SysPositionAssembler;
import cn.zclabs.panova.modules.system.application.assembler.SysTenantAssembler;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysIdentityMapper;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysMenuMapper;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysPositionMapper;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysTenantMapper;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysTenantUserMapper;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysUserPositionMapper;
import cn.zclabs.panova.modules.system.infrastructure.persistence.repository.SysIdentityRepositoryImpl;
import cn.zclabs.panova.modules.system.infrastructure.persistence.repository.SysPositionRepositoryImpl;
import cn.zclabs.panova.modules.system.infrastructure.persistence.repository.SysTenantRepositoryImpl;
import org.apache.ibatis.mapping.Environment;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mybatis.spring.SqlSessionTemplate;
import org.mybatis.spring.transaction.SpringManagedTransactionFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/**
 * 使用生产拦截器链和真实 Mapper 验证批量逻辑删除、范围限制及事务回滚
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-18
 */
class BatchLogicalDeleteIntegrationTest {

    /** 核对实际数据库行状态 */
    private JdbcTemplate jdbc;

    /** 通过生产 SQL 注入器执行 Mapper */
    private SqlSessionTemplate session;

    /** 复现 Service 的事务边界 */
    private TransactionTemplate transaction;

    /** 与生产配置一致的防全表写入检查 */
    private BlockAttackInnerInterceptor blockAttack;

    @BeforeEach
    void setUp() {
        WorkspaceTestSupport.enter(null);
        var dataSource = new DriverManagerDataSource(
            "jdbc:h2:mem:batch-delete-%s;MODE=PostgreSQL;DB_CLOSE_DELAY=-1".formatted(UUID.randomUUID()), "sa", Chars.EMPTY);
        jdbc = new JdbcTemplate(dataSource);
        transaction = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setEnvironment(new Environment("batch-delete-test", new SpringManagedTransactionFactory(), dataSource));
        configuration.setMapUnderscoreToCamelCase(true);
        GlobalConfigUtils.setGlobalConfig(configuration,
            new GlobalConfig().setDbConfig(new GlobalConfig.DbConfig()).setMetaObjectHandler(new AuditFieldFillHandler()));
        MybatisPlusInterceptor chain = productionInterceptors();
        configuration.addInterceptor(chain);
        configuration.addMapper(SysIdentityMapper.class);
        configuration.addMapper(SysMenuMapper.class);
        configuration.addMapper(SysTenantMapper.class);
        configuration.addMapper(SysTenantUserMapper.class);
        configuration.addMapper(SysPositionMapper.class);
        session = new SqlSessionTemplate(new MybatisSqlSessionFactoryBuilder().build(configuration));
        blockAttack = chain.getInterceptors().stream().filter(BlockAttackInnerInterceptor.class::isInstance)
            .map(BlockAttackInnerInterceptor.class::cast).findFirst().orElseThrow();
        for (String table : List.of("sys_menu", "sys_tenant", "sys_tenant_user", "sys_position")) {
            jdbc.execute("CREATE TABLE %s (id BIGINT PRIMARY KEY, tenant_id BIGINT, deleted INT DEFAULT 0, "
                .formatted(table) + "updated_at TIMESTAMP WITH TIME ZONE, updated_by BIGINT, updated_by_name VARCHAR(100))");
            jdbc.update("INSERT INTO %s (id, tenant_id) VALUES (1, 7), (2, 7), (3, 9)".formatted(table));
        }
        jdbc.execute("CREATE TABLE sys_identity (id BIGINT PRIMARY KEY, user_id BIGINT, identity_type VARCHAR(32), "
            + "identifier VARCHAR(128), deleted INT DEFAULT 0, updated_at TIMESTAMP WITH TIME ZONE, "
            + "updated_by BIGINT, updated_by_name VARCHAR(100))");
        jdbc.update("INSERT INTO sys_identity (id, user_id, identity_type, identifier) VALUES "
            + "(11, 1, 'ACCOUNT', 'alice'), (12, 1, 'PHONE', '+8613800138000'), (13, 2, 'ACCOUNT', 'bob')");
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @ParameterizedTest
    @ValueSource(strings = {"sys_menu", "sys_tenant", "sys_tenant_user"})
    void batchDeletesOnlyRequestedIds(String table) {
        assertThat(mapper(table).deleteByIds(List.of(1L, 2L))).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM %s WHERE deleted=1".formatted(table), Integer.class))
            .isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT deleted FROM %s WHERE id=3".formatted(table), Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM %s WHERE deleted=1 AND updated_at IS NOT NULL".formatted(table), Integer.class))
            .isEqualTo(2);
    }

    @ParameterizedTest
    @ValueSource(strings = {"sys_menu", "sys_tenant", "sys_tenant_user"})
    void oneElementBatchStillDeletesOnlyOneRow(String table) {
        assertThat(mapper(table).deleteByIds(List.of(1L))).isEqualTo(1);
        assertThat(mapper(table).deleteByIds(List.of(1L))).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM %s WHERE deleted=0".formatted(table), Integer.class))
            .isEqualTo(2);
    }

    @ParameterizedTest
    @MethodSource("invalidTenantIds")
    void missingOrRepeatedIdsRollBackTheWholeBatch(List<Long> ids) {
        var repository = new SysTenantRepositoryImpl(session.getMapper(SysTenantMapper.class), mock(SysTenantAssembler.class));
        assertThatThrownBy(() -> transaction.executeWithoutResult(_ -> repository.removeByIds(ids)))
            .isInstanceOf(BizException.class).hasMessage("common.row.not-accessible");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_tenant WHERE deleted=0", Integer.class)).isEqualTo(3);
    }

    static Stream<List<Long>> invalidTenantIds() {
        return Stream.of(List.of(1L, 404L), List.of(1L, 1L));
    }

    @Test
    void emptyBatchDoesNotDeleteAnything() {
        var repository = new SysTenantRepositoryImpl(session.getMapper(SysTenantMapper.class), mock(SysTenantAssembler.class));
        repository.removeByIds(List.of());
        repository.removeByIds(null);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_tenant WHERE deleted=0", Integer.class)).isEqualTo(3);
    }

    @Test
    void anotherTenantsIdStillRejectsAndRollsBackTheBatch() {
        WorkspaceTestSupport.enter(7L);
        var repository = new SysPositionRepositoryImpl(session.getMapper(SysPositionMapper.class),
            mock(SysUserPositionMapper.class), mock(SysPositionAssembler.class));
        assertThatThrownBy(() -> transaction.executeWithoutResult(_ -> repository.removeByIds(List.of(1L, 3L))))
            .isInstanceOf(BizException.class).hasMessage("common.row.not-accessible");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_position WHERE deleted=0", Integer.class)).isEqualTo(3);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "UPDATE sys_menu SET deleted=1",
        "DELETE FROM sys_menu",
        "UPDATE sys_menu SET deleted=1 WHERE deleted=0",
        "UPDATE sys_menu m SET deleted=1 WHERE m.deleted=0",
        "UPDATE sys_menu SET deleted=1 WHERE 1=1",
        "UPDATE sys_menu SET deleted=1 WHERE 1<=1 AND deleted=0",
        "UPDATE sys_menu SET deleted=1 WHERE id IN (1, 2) OR 1=1",
        "UPDATE sys_menu SET deleted=1 WHERE (id IN (1, 2) AND deleted=0) OR 1<=1",
        "UPDATE sys_menu SET deleted=1 WHERE id IN (id) AND deleted=0",
        "UPDATE sys_menu SET deleted=1 WHERE id NOT IN (1, 2) AND deleted=0"
    })
    void unsafeOrUnsupportedConditionsRemainBlocked(String sql) {
        assertThatThrownBy(() -> blockAttack.parserSingle(sql, null)).isInstanceOf(MybatisPlusException.class);
    }

    @Test
    void checkingDoesNotRewriteTheExecutedInPredicate() {
        String sql = "UPDATE sys_menu SET deleted=1 WHERE (id IN (1, 2)) AND deleted=0";
        assertThat(blockAttack.parserSingle(sql, null)).contains("id IN (1, 2)");
    }

    @Test
    void allowsPrimaryKeyExclusionAlongsideAnExplicitId() {
        String sql = "UPDATE sys_menu SET deleted=1 WHERE id NOT IN (1, 2) AND id=? AND deleted=0";
        assertThat(blockAttack.parserSingle(sql, null)).contains("id NOT IN (1, 2)");
    }

    @Test
    void removesUserIdentitiesThroughProductionInterceptors() {
        var repository = new SysIdentityRepositoryImpl(session.getMapper(SysIdentityMapper.class),
            mock(SysIdentityAssembler.class));
        repository.removeByUserIds(List.of(1L));
        assertThat(jdbc.queryForObject(
            "SELECT COUNT(*) FROM sys_identity WHERE user_id=1 AND deleted=1 AND updated_at IS NOT NULL", Integer.class))
            .isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT deleted FROM sys_identity WHERE id=13", Integer.class)).isZero();
    }

    private BaseMapper<?> mapper(String table) {
        return switch (table) {
            case "sys_menu" -> session.getMapper(SysMenuMapper.class);
            case "sys_tenant" -> session.getMapper(SysTenantMapper.class);
            case "sys_tenant_user" -> session.getMapper(SysTenantUserMapper.class);
            default -> throw new IllegalArgumentException(table);
        };
    }

    private static MybatisPlusInterceptor productionInterceptors() {
        var configuration = new MyBatisPlusConfiguration(new MyBatisPaginationProperties());
        var tenantHandler = new TenantLineScopeHandler(new TenantIgnoreTableRegistry(List.of()));
        @SuppressWarnings("unchecked")
        ObjectProvider<DataScopeRowCountMapper> provider = mock(ObjectProvider.class);
        return configuration.mybatisPlusInterceptor(tenantHandler, mock(FilterStatementRegistry.class),
            mock(DataResourceRegistry.class), new FilterFieldPlaceholder(), mock(DataScopeCompiler.class),
            mock(ChangeTrackingTableCatalog.class), provider);
    }
}
