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

package cn.zclabs.panova.modules.system.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTableRegistry;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantLineScopeHandler;
import cn.zclabs.panova.modules.system.application.assembler.SysCustomFieldDefAssemblerImpl;
import cn.zclabs.panova.modules.system.application.assembler.SysRoleFieldRuleAssemblerImpl;
import cn.zclabs.panova.modules.system.domain.entity.SysCustomFieldDef;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleFieldRule;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysCustomFieldDefDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysCustomFieldDefMapper;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysRoleFieldRuleMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * 验证默认租户拦截器隔离自定义字段定义和关联角色规则
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
class SysCustomFieldDefTenantIsolationTest {

    /**
     * 当前测试打开的 MyBatis 会话
     */
    private SqlSession session;

    /**
     * 被测自定义字段定义仓储实现
     */
    private SysCustomFieldDefRepositoryImpl repository;

    @BeforeEach
    void setUp() throws Exception {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:custom-field-tenant-" + UUID.randomUUID() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        dataSource.setUser("sa");
        dataSource.setPassword("");

        try (Connection connection = dataSource.getConnection(); Statement sql = connection.createStatement()) {
            sql.execute("""
                CREATE TABLE sys_custom_field_def (
                    id BIGINT PRIMARY KEY,
                    entity_code VARCHAR(64) NOT NULL,
                    field_key VARCHAR(64) NOT NULL,
                    label VARCHAR(64) NOT NULL,
                    field_type VARCHAR(16) NOT NULL,
                    dict_code VARCHAR(64),
                    options_json VARCHAR(2000),
                    required BOOLEAN NOT NULL DEFAULT FALSE,
                    show_in_table BOOLEAN NOT NULL DEFAULT FALSE,
                    filterable BOOLEAN NOT NULL DEFAULT FALSE,
                    permission_controlled BOOLEAN NOT NULL DEFAULT FALSE,
                    sort INT NOT NULL DEFAULT 0,
                    status SMALLINT NOT NULL DEFAULT 1,
                    tenant_id BIGINT NOT NULL,
                    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
                    created_by BIGINT,
                    created_by_name VARCHAR(64),
                    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
                    updated_by BIGINT,
                    updated_by_name VARCHAR(64),
                    version INT NOT NULL DEFAULT 0,
                    deleted SMALLINT NOT NULL DEFAULT 0
                )
                """);
            sql.execute("""
                INSERT INTO sys_custom_field_def
                    (id, entity_code, field_key, label, field_type, options_json, required, show_in_table, filterable, sort, status, tenant_id, deleted)
                VALUES
                    (1, 'sales.order', 'season', '季节', 'SELECT', '["SPRING","AUTUMN"]', FALSE, TRUE, TRUE, 10, 1, 101, 0),
                    (2, 'sales.order', 'hidden_note', '停用字段', 'TEXT', NULL, FALSE, TRUE, TRUE, 20, 0, 101, 0),
                    (3, 'sales.order', 'non_filter', '不可筛选', 'TEXT', NULL, FALSE, TRUE, FALSE, 30, 1, 101, 0),
                    (4, 'sales.order', 'region', '大区', 'TEXT', NULL, TRUE, TRUE, TRUE, 10, 1, 202, 0)
                """);
        }

        MybatisPlusInterceptor interceptors = new MybatisPlusInterceptor();
        interceptors.addInnerInterceptor(
            new TenantLineInnerInterceptor(new TenantLineScopeHandler(new TenantIgnoreTableRegistry(List.of()))));

        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        configuration.setEnvironment(new Environment("custom-field-test", new JdbcTransactionFactory(), dataSource));
        configuration.addInterceptor(interceptors);
        configuration.addMapper(SysCustomFieldDefMapper.class);
        configuration.addMapper(SysRoleFieldRuleMapper.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, ""), SysCustomFieldDefDO.class);

        SqlSessionFactory factory = new SqlSessionFactoryBuilder().build(configuration);
        session = factory.openSession(true);
        repository = new SysCustomFieldDefRepositoryImpl(
            session.getMapper(SysCustomFieldDefMapper.class), new SysCustomFieldDefAssemblerImpl());
        WorkspaceTestSupport.bindUser(UserContext.ofSystem());
    }

    @AfterEach
    void tearDown() {
        if (session != null) {
            session.close();
        }
        UserContextHolder.clear();
    }

    @Test
    void roleReferencesMatchResourceAndFieldTogetherInCurrentTenant() throws Exception {
        try (Statement sql = session.getConnection().createStatement()) {
            sql.execute("""
                CREATE TABLE sys_role_field_rule (
                    id BIGINT PRIMARY KEY, tenant_id BIGINT, role_id BIGINT, resource_code VARCHAR(64),
                    field_key VARCHAR(64), deleted SMALLINT
                )
                """);
            sql.execute("""
                INSERT INTO sys_role_field_rule VALUES
                    (1, 101, 11, 'sales.order', 'ext.season', 0),
                    (2, 101, 12, 'sales.order', 'ext.region', 0),
                    (3, 101, 13, 'purchase.order', 'ext.region', 0),
                    (4, 101, 14, 'purchase.order', 'ext.season', 0),
                    (5, 101, 15, 'sales.order', 'ext.hidden_note', 0),
                    (6, 101, 16, 'sales.order', 'ext.season', 1),
                    (7, 202, 17, 'sales.order', 'ext.season', 0)
                """);
        }
        var rules = new SysRoleFieldRuleRepositoryImpl(
            session.getMapper(SysRoleFieldRuleMapper.class), new SysRoleFieldRuleAssemblerImpl());
        Map<String, Set<String>> keys = Map.of(
            "sales.order", Set.of("ext.season", "ext.hidden_note"), "purchase.order", Set.of("ext.region"));
        WorkspaceTestSupport.enter(101L);
        assertThat(rules.findByResourceFields(keys)).extracting(SysRoleFieldRule::getRoleId)
            .containsExactlyInAnyOrder(11L, 13L, 15L);
        WorkspaceTestSupport.enter(202L);
        assertThat(rules.findByResourceFields(keys)).extracting(SysRoleFieldRule::getRoleId).containsExactly(17L);
    }

    @Test
    void tenantOnlySeesOwnEnabledAndFilterableDefinitions() {
        WorkspaceTestSupport.enter(101L);
        assertThat(repository.findEnabledByEntityCode("sales.order"))
            .extracting(SysCustomFieldDef::getFieldKey, SysCustomFieldDef::getFilterable)
            .containsExactly(tuple("season", true), tuple("non_filter", false));
        assertThat(repository.existsByEntityCodeAndFieldKey("sales.order", "season")).isTrue();
        assertThat(repository.existsByEntityCodeAndFieldKey("sales.order", "region")).isFalse();
        assertThat(repository.findById(4L)).isNull();

        WorkspaceTestSupport.enter(202L);
        assertThat(repository.findEnabledByEntityCode("sales.order"))
            .extracting(SysCustomFieldDef::getFieldKey)
            .containsExactly("region");
        assertThat(repository.existsByEntityCodeAndFieldKey("sales.order", "season")).isFalse();
        assertThat(repository.findById(1L)).isNull();
    }
}
