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
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTableRegistry;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantLineScopeHandler;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserContextVO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysRoleMapper;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysUserDeptMapper;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysUserMapper;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysUserOrgMapper;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysUserPositionMapper;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.sql.Connection;
import java.sql.Statement;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 用生产 Mapper XML 核对摘要关联、删除标记、停用的组织部门岗位及租户过滤
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
class UserContextSummarySqlSessionTest {

    @AfterEach
    void clearTenant() {
        UserContextHolder.clear();
    }

    @Test
    void summaryQueriesPreserveFlagsMissingMastersAndTenantBoundary() throws Exception {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:user_context_summary_" + UuidUtils.compactUuid()
            + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        try (Connection connection = dataSource.getConnection(); Statement sql = connection.createStatement()) {
            sql.execute("CREATE TABLE sys_org (id BIGINT PRIMARY KEY, name VARCHAR(64), code VARCHAR(64), sort INT, status INT, tenant_id BIGINT, deleted INT)");
            sql.execute("CREATE TABLE sys_dept (id BIGINT PRIMARY KEY, name VARCHAR(64), code VARCHAR(64), org_id BIGINT, sort INT, status INT, tenant_id BIGINT, deleted INT)");
            sql.execute("CREATE TABLE sys_position (id BIGINT PRIMARY KEY, name VARCHAR(64), code VARCHAR(64), status INT, tenant_id BIGINT, deleted INT)");
            sql.execute("CREATE TABLE sys_user_org (id BIGINT PRIMARY KEY, user_id BIGINT, org_id BIGINT, primary_flag INT, tenant_id BIGINT, deleted INT)");
            sql.execute("CREATE TABLE sys_user_dept (id BIGINT PRIMARY KEY, user_id BIGINT, dept_id BIGINT, primary_flag INT, principal_flag INT, tenant_id BIGINT, deleted INT, leader_user_ids BIGINT ARRAY)");
            sql.execute("CREATE TABLE sys_user_position (id BIGINT PRIMARY KEY, user_id BIGINT, position_id BIGINT, dept_id BIGINT, primary_flag INT, tenant_id BIGINT, deleted INT)");
            sql.execute("INSERT INTO sys_org VALUES (11,'组织甲','OA',2,1,1,0),(12,'组织乙','OB',1,1,1,0),(13,'已删组织','OD',3,1,1,1),(14,'停用组织','OS',4,0,1,0),(21,'外租户组织','OX',1,1,2,0)");
            sql.execute("INSERT INTO sys_dept VALUES (31,'部门甲','DA',11,2,1,1,0),(32,'停用部门','DD',11,1,0,1,0),(33,'已删部门','DX',11,3,1,1,1),(41,'外租户部门','DY',21,1,1,2,0)");
            sql.execute("INSERT INTO sys_position VALUES (51,'岗位甲','PA',1,1,0),(52,'已删岗位','PX',1,1,1),(53,'停用岗位','PS',0,1,0),(61,'外租户岗位','PY',1,2,0)");
            sql.execute("INSERT INTO sys_user_org VALUES (1,7,11,1,1,0),(2,7,12,0,1,0),(3,7,13,0,1,0),(4,7,21,0,2,0),(5,7,21,0,1,0),(6,7,14,0,1,0),(7,8,71,0,NULL,0),(8,7,72,0,NULL,0)");
            sql.execute("INSERT INTO sys_org (id,name,code,sort,status,tenant_id,deleted) VALUES (71,'平台组织甲','PA',1,1,NULL,0),(72,'平台组织乙','PB',2,1,NULL,0)");
            sql.execute("INSERT INTO sys_dept (id,name,code,org_id,sort,status,tenant_id,deleted) VALUES (81,'平台部门甲','PD',71,1,1,NULL,0)");
            sql.execute("INSERT INTO sys_user_dept VALUES (1,7,31,1,1,1,0,ARRAY[9, 10]),(2,7,32,0,1,1,0,NULL),(3,7,33,0,1,1,0,NULL),(4,7,41,0,1,2,0,NULL),(5,7,41,0,1,1,0,NULL),(6,8,81,1,0,NULL,0,NULL)");
            sql.execute("INSERT INTO sys_position (id,name,code,status,tenant_id,deleted) VALUES (91,'平台岗位','PP',1,NULL,0)");
            sql.execute("INSERT INTO sys_user_position VALUES (9,8,91,81,1,NULL,0)");
            sql.execute("INSERT INTO sys_user_position VALUES (1,7,51,31,1,1,0),(2,7,52,31,0,1,0),(3,7,61,41,0,2,0),(4,7,61,41,0,1,0),(5,7,51,33,0,1,0),(6,7,51,999,0,1,0),(7,7,53,31,0,1,0),(8,7,51,32,0,1,0)");
        }

        MybatisConfiguration configuration = configuration(dataSource);
        configuration.addMapper(SysUserOrgMapper.class);
        configuration.addMapper(SysUserDeptMapper.class);
        configuration.addMapper(SysUserPositionMapper.class);
        parseMapper(configuration, "mapper/system/SysUserOrgMapper.xml");
        parseMapper(configuration, "mapper/system/SysUserDeptMapper.xml");
        parseMapper(configuration, "mapper/system/SysUserPositionMapper.xml");
        SqlSessionFactory factory = new MybatisSqlSessionFactoryBuilder().build(configuration);

        WorkspaceTestSupport.enter(1L);
        try (SqlSession session = factory.openSession()) {
            List<SysUserContextVO.OrgSummary> orgSummaries = session.getMapper(SysUserOrgMapper.class)
                .selectContextSummariesByUserId(1L, 7L);
            assertEquals(List.of(11L, 12L), orgSummaries.stream().map(SysUserContextVO.OrgSummary::getId).toList());
            assertEquals(List.of(1, 0), orgSummaries.stream().map(SysUserContextVO.OrgSummary::getPrimaryFlag).toList());
            assertEquals("OA", orgSummaries.getFirst().getCode());
            assertEquals(List.of(12L, 11L), session.getMapper(SysUserOrgMapper.class)
                .selectSnapshotRowsByUserId(1L, 7L).stream().map(row -> row.getOrgId()).toList());

            List<SysUserContextVO.DeptSummary> deptSummaries = session.getMapper(SysUserDeptMapper.class)
                .selectContextSummariesByUserId(1L, 7L);
            // 停用部门 32 不进入当前用户摘要
            assertEquals(List.of(31L), deptSummaries.stream().map(SysUserContextVO.DeptSummary::getId).toList());
            assertEquals(11L, deptSummaries.getFirst().getOrgId());
            assertEquals(1, deptSummaries.getFirst().getPrimaryFlag());
            assertEquals(List.of(9L, 10L), deptSummaries.getFirst().getLeaderUserIds());

            // 直属上级查询返回未删除的部门关系，负责人查询再排除已停用的部门 32
            var leaderRows = session.getMapper(SysUserDeptMapper.class).selectLeaderRowsByUserIds(1L, List.of(7L));
            assertEquals(List.of(31L, 32L), leaderRows.stream().map(row -> row.getDeptId()).sorted().toList());
            assertEquals(List.of(9L, 10L), leaderRows.stream().filter(row -> row.getDeptId() == 31L).findFirst().orElseThrow().getLeaderUserIds());
            assertEquals(List.of(31L), session.getMapper(SysUserDeptMapper.class)
                .selectPrincipalRowsByDeptIds(1L, List.of(31L, 32L)).stream().map(row -> row.getDeptId()).toList());
            assertEquals(List.of(7L), session.getMapper(SysUserDeptMapper.class)
                .selectPrincipalRowsByDeptIds(1L, List.of(31L)).stream().map(row -> row.getUserId()).toList());
            assertEquals(List.of(7L), session.getMapper(SysUserDeptMapper.class).selectLeaderLinksByDeptId(1L, 31L)
                .stream().map(row -> row.getUserId()).toList());
            assertEquals(List.of(), session.getMapper(SysUserDeptMapper.class).selectLeaderLinksByDeptId(1L, 32L));
            // 登录摘要同样跳过停用部门，停用组织 14 和停用岗位 53 也不计入
            var snapshotRows = session.getMapper(SysUserDeptMapper.class).selectSnapshotRowsByUserId(1L, 7L);
            assertEquals(List.of(31L), snapshotRows.stream().map(row -> row.getDeptId()).toList());
            assertEquals(1, snapshotRows.getFirst().getPrincipalFlag());
            var positionRows = session.getMapper(SysUserPositionMapper.class).selectSnapshotRowsByUserId(1L, 7L);
            assertEquals(List.of(51L), positionRows.stream().map(row -> row.getPositionId()).distinct().toList());
            // 停用部门 32 中的任职不计入岗位
            assertEquals(List.of(31L, 33L, 999L), positionRows.stream().map(row -> row.getDeptId()).sorted().toList());

            // 岗位摘要同样跳过停用部门 32 中的任职
            List<SysUserContextVO.PositionSummary> positions = session.getMapper(SysUserPositionMapper.class)
                .selectContextSummariesByUserId(1L, 7L);
            assertEquals(List.of(51L, 51L, 51L),
                positions.stream().map(SysUserContextVO.PositionSummary::getId).toList());
            assertEquals("部门甲", positions.getFirst().getDeptName());
            assertEquals(1, positions.getFirst().getPrimaryFlag());
            assertNull(positions.get(1).getDeptName());
            assertNull(positions.get(2).getDeptName());
        }

        // 平台会话下直属上级查询仍按传入的工作区筛选，用户 7 在平台没有部门关系
        WorkspaceTestSupport.enter(null);
        try (SqlSession session = factory.openSession()) {
            assertEquals(List.of(), session.getMapper(SysUserDeptMapper.class).selectLeaderRowsByUserIds(null, List.of(7L)));
            assertEquals(List.of(), session.getMapper(SysUserDeptMapper.class).selectLeaderLinksByDeptId(null, 31L));
            assertEquals(List.of(), session.getMapper(SysUserDeptMapper.class).selectPrincipalRowsByDeptIds(null, List.of(31L)));
            assertEquals(3, session.getMapper(SysUserDeptMapper.class).selectLeaderRowsByUserIds(1L, List.of(7L)).size());

            // 平台摘要只返回平台关系，用户 7 只有平台组织，用户 8 有平台组织、部门和岗位
            assertEquals(List.of(72L), session.getMapper(SysUserOrgMapper.class)
                .selectContextSummariesByUserId(null, 7L).stream().map(SysUserContextVO.OrgSummary::getId).toList());
            assertEquals(List.of(), session.getMapper(SysUserDeptMapper.class)
                .selectContextSummariesByUserId(null, 7L));
            assertEquals(List.of(), session.getMapper(SysUserPositionMapper.class)
                .selectContextSummariesByUserId(null, 7L));

            assertEquals(List.of(71L), session.getMapper(SysUserOrgMapper.class)
                .selectContextSummariesByUserId(null, 8L).stream().map(SysUserContextVO.OrgSummary::getId).toList());
            assertEquals(List.of(81L), session.getMapper(SysUserDeptMapper.class)
                .selectContextSummariesByUserId(null, 8L).stream().map(SysUserContextVO.DeptSummary::getId).toList());
            assertEquals(List.of(91L), session.getMapper(SysUserPositionMapper.class)
                .selectContextSummariesByUserId(null, 8L).stream().map(SysUserContextVO.PositionSummary::getId).toList());
        }

        WorkspaceTestSupport.enter(2L);
        try (SqlSession session = factory.openSession()) {
            assertEquals(List.of(21L), session.getMapper(SysUserOrgMapper.class)
                .selectContextSummariesByUserId(2L, 7L).stream().map(SysUserContextVO.OrgSummary::getId).toList());
            assertEquals(List.of(41L), session.getMapper(SysUserDeptMapper.class)
                .selectContextSummariesByUserId(2L, 7L).stream().map(SysUserContextVO.DeptSummary::getId).toList());
        }
    }

    @Test
    void disabledPlatformRoleProtectsAccountWithoutGrantingPlatformAccess() throws Exception {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:platform_roles_" + UuidUtils.compactUuid() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        try (Connection connection = dataSource.getConnection(); Statement sql = connection.createStatement()) {
            sql.execute("CREATE TABLE sys_user (id BIGINT PRIMARY KEY, status INT, deleted INT)");
            sql.execute("CREATE TABLE sys_role (id BIGINT PRIMARY KEY, code VARCHAR(64), status INT, tenant_id BIGINT, deleted INT)");
            sql.execute("CREATE TABLE sys_user_role (user_id BIGINT, role_id BIGINT, tenant_id BIGINT, deleted INT)");
            sql.execute("CREATE TABLE sys_tenant_user (user_id BIGINT, tenant_id BIGINT, join_source INT, status INT, deleted INT)");
            sql.execute("INSERT INTO sys_user VALUES (7,1,0),(8,1,0),(9,1,0)");
            sql.execute("INSERT INTO sys_role VALUES (1,'COMMON_USER',1,NULL,0),(2,'OPS',0,NULL,0),(3,'ADMIN',1,NULL,0),(4,'STAFF',1,10,0)");
            sql.execute("INSERT INTO sys_user_role VALUES (7,1,NULL,0),(7,2,NULL,0),(7,3,NULL,1),(7,4,10,0),(8,2,NULL,0),(8,3,NULL,0),(9,1,NULL,0)");
            sql.execute("INSERT INTO sys_tenant_user VALUES (7,10,0,1,0)");
        }
        MybatisConfiguration configuration = configuration(dataSource);
        parseMapper(configuration, "mapper/system/SysUserMapper.xml");
        parseMapper(configuration, "mapper/system/SysRoleMapper.xml");
        try (SqlSession session = new MybatisSqlSessionFactoryBuilder().build(configuration).openSession()) {
            SysRoleMapper roles = session.getMapper(SysRoleMapper.class);
            SysUserMapper users = session.getMapper(SysUserMapper.class);
            WorkspaceTestSupport.enter(10L);
            assertTrue(roles.selectExistsPlatformRoleByUserId(7L, "COMMON_USER"));
            assertFalse(roles.selectExistsEnabledPlatformRoleByUserId(7L, "COMMON_USER"));
            assertTrue(roles.selectExistsEnabledPlatformRoleByUserId(8L, "COMMON_USER"));
            assertFalse(roles.selectExistsPlatformRoleByUserId(9L, "COMMON_USER"));
            assertEquals(List.of(7L), users.selectSharedAccountIds(10L, List.of(7L), "COMMON_USER"));

            WorkspaceTestSupport.enter(null);
            assertEquals(List.of(8L), users.selectActiveWorkspaceMemberIds(null, List.of(7L, 8L, 9L), "COMMON_USER"));
        }
    }

    /**
     * 为用户查询装配租户拦截器
     *
     * @param dataSource 测试数据源
     * @return {@link MybatisConfiguration} 测试会话配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-12
     */
    private static MybatisConfiguration configuration(JdbcDataSource dataSource) {
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new TenantLineInnerInterceptor(
            new TenantLineScopeHandler(new TenantIgnoreTableRegistry(List.of()))));
        configuration.addInterceptor(interceptor);
        configuration.setEnvironment(new Environment("test", new JdbcTransactionFactory(), dataSource));
        return configuration;
    }

    /**
     * 在离线 SQL 会话中加载生产 XML，使测试执行实际 JOIN 和租户插件
     *
     * @param configuration MyBatis 配置
     * @param path Mapper XML 路径
     * @throws Exception 资源读取或 XML 解析失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    private static void parseMapper(MybatisConfiguration configuration, String path) throws Exception {
        try (InputStream input = UserContextSummarySqlSessionTest.class.getClassLoader().getResourceAsStream(path)) {
            new XMLMapperBuilder(input, configuration, path, configuration.getSqlFragments()).parse();
        }
    }
}
