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
import com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTableRegistry;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantLineScopeHandler;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.modules.system.api.enums.RoleCode;
import cn.zclabs.panova.modules.system.application.assembler.SysRoleMenuAssembler;
import cn.zclabs.panova.modules.system.application.guard.RoleAssignGuard;
import cn.zclabs.panova.modules.system.application.service.SysRoleMenuService;
import cn.zclabs.panova.modules.system.application.service.SysRoleService;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleMenu;
import cn.zclabs.panova.modules.system.domain.repository.SysMenuRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantMenuRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysRoleMenuMapper;
import cn.zclabs.panova.modules.system.infrastructure.persistence.repository.SysRoleMenuRepositoryImpl;
import org.apache.ibatis.mapping.Environment;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.mybatis.spring.SqlSessionTemplate;
import org.mybatis.spring.transaction.SpringManagedTransactionFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 真实 Mapper 批量写入后，同一事务重新查询必须读到新授权
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-18
 */
class BatchWriteReadConsistencyTest {
    /** 验证事务提交和回滚后的数据库记录 */
    private JdbcTemplate jdbc;
    /** 复现创建租户的外层事务 */
    private TransactionTemplate transaction;
    /** 使用真实 Mapper 和对象转换的角色菜单仓储 */
    private SysRoleMenuRepositoryImpl repository;
    /** 生产对象转换器 */
    private SysRoleMenuAssembler assembler;

    @BeforeEach
    void setUp() {
        WorkspaceTestSupport.enter(7L);
        var dataSource = new DriverManagerDataSource(
            "jdbc:h2:mem:batch-read-%s;MODE=PostgreSQL;DB_CLOSE_DELAY=-1".formatted(UUID.randomUUID()), "sa", Chars.EMPTY);
        jdbc = new JdbcTemplate(dataSource);
        transaction = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        jdbc.execute("""
            CREATE TABLE sys_role_menu (
                id BIGINT PRIMARY KEY, tenant_id BIGINT, role_id BIGINT, menu_id BIGINT,
                created_at TIMESTAMP WITH TIME ZONE, created_by BIGINT, created_by_name VARCHAR(100),
                updated_at TIMESTAMP WITH TIME ZONE, updated_by BIGINT, updated_by_name VARCHAR(100),
                version INT DEFAULT 0, deleted INT DEFAULT 0,
                CONSTRAINT uk_sys_role_menu_tenant UNIQUE (tenant_id, role_id, menu_id)
            )
            """);
        var configuration = new MybatisConfiguration();
        configuration.setEnvironment(new Environment("batch-read-test", new SpringManagedTransactionFactory(), dataSource));
        configuration.setMapUnderscoreToCamelCase(true);
        var production = new MyBatisPlusConfiguration(new MyBatisPaginationProperties());
        production.localCacheScopeCustomizer().customize(configuration);
        production.uuidTypeHandlerCustomizer().customize(configuration);
        GlobalConfigUtils.setGlobalConfig(configuration,
            new GlobalConfig().setDbConfig(new GlobalConfig.DbConfig()).setMetaObjectHandler(new AuditFieldFillHandler()));
        var chain = new MybatisPlusInterceptor();
        chain.addInnerInterceptor(new TenantLineInnerInterceptor(
            new TenantLineScopeHandler(new TenantIgnoreTableRegistry(List.of()))));
        configuration.addInterceptor(chain);
        configuration.addMapper(SysRoleMenuMapper.class);
        // SqlSessionTemplate 自行管理会话，不支持手动关闭
        @SuppressWarnings("resource")
        var session = new SqlSessionTemplate(new MybatisSqlSessionFactoryBuilder().build(configuration));
        assembler = Mappers.getMapper(SysRoleMenuAssembler.class);
        repository = new SysRoleMenuRepositoryImpl(session.getMapper(SysRoleMenuMapper.class), assembler);
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void readsBatchInsertInTheSameTransaction() {
        transaction.executeWithoutResult(_ -> {
            assertThat(repository.findByRoleId(3L)).isEmpty();
            repository.saveAll(List.of(SysRoleMenu.of(3L, 8L)));

            assertThat(repository.findByRoleId(3L)).extracting(SysRoleMenu::getMenuId).containsExactly(8L);
        });
    }

    @Test
    void initializingBaseRoleThenActivatingPlanDoesNotInsertTwice() {
        jdbc.update("INSERT INTO sys_role_menu (id, role_id, menu_id) VALUES (1, 100, 8)");
        var roles = mock(SysRoleService.class);
        var menus = mock(SysMenuRepository.class);
        when(roles.getIdByCode(RoleCode.COMMON_USER.getCode())).thenReturn(100L);
        when(roles.getTenantCommonUserRoleId(7L)).thenReturn(3L);
        when(menus.findNonDirectoryIdsByDomain(2)).thenReturn(Set.of(8L));
        var service = new SysRoleMenuService(menus, repository, mock(SysTenantMenuRepository.class),
            mock(OperationLogRecorder.class),
            roles, mock(RoleAssignGuard.class), mock(UserContextCache.class), assembler);

        transaction.executeWithoutResult(_ -> {
            UserContextHolder.runInPlatform(() -> service.grantTenantBaseMenus(7L, 3L));
            var syncResult = service.grantTenantBaseOnActivation(7L, Set.of(8L), List.of(8L));
            assertThat(syncResult.changedRoleIds()).isEmpty();
            assertThat(syncResult.impactedUserIds()).isEmpty();
        });

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_role_menu WHERE tenant_id=7", Integer.class)).isEqualTo(1);
    }

    @Test
    void tenantSwitchAndBatchInsertDoNotReuseEarlierEmptyResults() {
        transaction.executeWithoutResult(_ -> {
            assertThat(repository.findByRoleId(3L)).isEmpty();
            UserContextHolder.runInWorkspace(9L, () -> {
                assertThat(repository.findByRoleId(3L)).isEmpty();
                repository.saveAll(List.of(SysRoleMenu.of(3L, 9L)));
                assertThat(repository.findByRoleId(3L)).extracting(SysRoleMenu::getMenuId).containsExactly(9L);
            });
            assertThat(repository.findByRoleId(3L)).isEmpty();
            repository.saveAll(List.of(SysRoleMenu.of(3L, 8L)));
            assertThat(repository.findByRoleId(3L)).extracting(SysRoleMenu::getMenuId).containsExactly(8L);
        });
    }

    @Test
    void batchInsertStillRollsBackWithTheOuterTransaction() {
        assertThatThrownBy(() -> transaction.executeWithoutResult(_ -> {
            repository.saveAll(List.of(SysRoleMenu.of(3L, 8L)));
            throw new IllegalStateException("rollback");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_role_menu", Integer.class)).isZero();
    }
}
