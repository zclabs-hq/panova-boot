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
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.OptimisticLockerInnerInterceptor;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.modules.system.application.assembler.SysOrgAssembler;
import cn.zclabs.panova.modules.system.application.assembler.SysOrgAssemblerImpl;
import cn.zclabs.panova.modules.system.application.dto.org.SysOrgUpdateDTO;
import cn.zclabs.panova.modules.system.application.service.SysDeptService;
import cn.zclabs.panova.modules.system.application.service.SysOrgService;
import cn.zclabs.panova.modules.system.domain.entity.SysOrg;
import cn.zclabs.panova.modules.system.api.enums.OrgType;
import cn.zclabs.panova.modules.system.domain.repository.SysDeptRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserOrgRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysOrgDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysUserOrgDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysOrgMapper;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysUserOrgMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.RETURNS_MOCKS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 组织树移动：H2 SqlSession 校验自身与下级 ancestors/level，以及成环拒绝
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
class SysOrgSubtreeMoveSqlSessionTest {

    /**
     * 执行 Mapper 集成测试的 SQL 会话
     */
    private SqlSession sqlSession;

    /**
     * 被测组织服务，验证子树移动及事务处理
     */
    private SysOrgService sysOrgService;

    /**
     * 通过测试 Mapper 执行组织持久化的仓储实现
     */
    private SysOrgRepositoryImpl repository;

    /**
     * 测试中的会话撤销入口，用于核对缓存或令牌副作用
     */
    private UserContextCache userContextCache;

    /**
     * 集成测试使用的 H2 数据源
     */
    private JdbcDataSource dataSource;

    @BeforeEach
    void setUp() throws Exception {
        dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:sys_org_move_" + UuidUtils.compactUuid()
            + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        dataSource.setUser("sa");
        dataSource.setPassword("");
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("""
                CREATE TABLE sys_org (
                    id BIGINT PRIMARY KEY,
                    parent_id BIGINT NOT NULL DEFAULT 0,
                    org_type SMALLINT NOT NULL,
                    name VARCHAR(64) NOT NULL,
                    code VARCHAR(64) NOT NULL,
                    abbr VARCHAR(32),
                    level INTEGER NOT NULL DEFAULT 1,
                    ancestors VARCHAR(512) NOT NULL DEFAULT '0',
                    description VARCHAR(256),
                    sort INTEGER NOT NULL DEFAULT 0,
                    status SMALLINT NOT NULL DEFAULT 1,
                    legal_person VARCHAR(64),
                    phone VARCHAR(32),
                    email VARCHAR(128),
                    address VARCHAR(256),
                    tax_code VARCHAR(64),
                    business_license_no VARCHAR(64),
                    established_date DATE,
                    website VARCHAR(256),
                    tenant_id BIGINT,
                    created_at TIMESTAMP,
                    created_by BIGINT,
                    created_by_name VARCHAR(64),
                    updated_at TIMESTAMP,
                    updated_by BIGINT,
                    updated_by_name VARCHAR(64),
                    version INT NOT NULL DEFAULT 0,
                    deleted SMALLINT NOT NULL DEFAULT 0
                )
                """);
            statement.execute("""
                CREATE TABLE sys_user_org (
                    id BIGINT PRIMARY KEY,
                    user_id BIGINT NOT NULL,
                    org_id BIGINT NOT NULL,
                    primary_flag SMALLINT NOT NULL DEFAULT 0,
                    tenant_id BIGINT,
                    created_at TIMESTAMP,
                    created_by BIGINT,
                    created_by_name VARCHAR(64),
                    updated_at TIMESTAMP,
                    updated_by BIGINT,
                    updated_by_name VARCHAR(64),
                    version INT NOT NULL DEFAULT 0,
                    deleted SMALLINT NOT NULL DEFAULT 0
                )
                """);
            // 1/5 为集团根，10 子公司挂在 1 下，20 分公司挂在 10 下（可移动的两级子树）
            statement.execute("""
                INSERT INTO sys_org (id, parent_id, org_type, name, code, level, ancestors, sort, status, version, deleted)
                VALUES
                (1, 0, 1, '集团A', 'G-A', 1, '0', 0, 1, 0, 0),
                (5, 0, 1, '集团B', 'G-B', 1, '0', 0, 1, 0, 0),
                (10, 1, 2, '子公司', 'SUB-10', 2, '0,1', 0, 1, 0, 0),
                (20, 10, 3, '分公司', 'BR-20', 3, '0,1,10', 0, 1, 0, 0)
                """);
        }

        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new OptimisticLockerInnerInterceptor());
        configuration.addInterceptor(interceptor);
        configuration.setEnvironment(new Environment("test", new JdbcTransactionFactory(), dataSource));
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        TableInfoHelper.initTableInfo(assistant, SysOrgDO.class);
        TableInfoHelper.initTableInfo(assistant, SysUserOrgDO.class);
        configuration.addMapper(SysOrgMapper.class);
        configuration.addMapper(SysUserOrgMapper.class);
        SqlSessionFactory sqlSessionFactory = new MybatisSqlSessionFactoryBuilder().build(configuration);
        sqlSession = sqlSessionFactory.openSession(true);

        SysOrgAssembler assembler = new SysOrgAssemblerImpl();
        repository = new SysOrgRepositoryImpl(
            sqlSession.getMapper(SysOrgMapper.class),
            sqlSession.getMapper(SysUserOrgMapper.class),
            assembler);
        SysUserOrgRepository sysUserOrgRepository = mock(SysUserOrgRepository.class);
        when(sysUserOrgRepository.findUserIdsByOrgIds(anyCollection())).thenReturn(List.of());
        userContextCache = mock(UserContextCache.class);
        sysOrgService = new SysOrgService(
            assembler, mock(OperationLogRecorder.class, RETURNS_MOCKS), mock(SysDeptRepository.class), repository,
            sysUserOrgRepository, mock(SysDeptService.class),
            userContextCache);
    }

    @AfterEach
    void tearDown() {
        if (sqlSession != null) {
            sqlSession.close();
        }
    }

    @Test
    void moveSubtreeRewritesSelfAndDescendantPaths() throws Exception {
        sysOrgService.update(updateDto(10L, 5L, "SUB-10", OrgType.SUBSIDIARY.getCode(), "子公司"));

        assertRow(10L, 5L, "0,5", 2);
        assertRow(20L, 10L, "0,5,10", 3);

        assertFalse(repository.findSelfAndDescendantIds(List.of(1L)).contains(10L));
        assertFalse(repository.findSelfAndDescendantIds(List.of(1L)).contains(20L));
        Set<Long> underNewParent = repository.findSelfAndDescendantIds(List.of(5L));
        assertTrue(underNewParent.containsAll(Set.of(5L, 10L, 20L)));
    }

    @Test
    void clearingEstablishedDateWritesNull() throws Exception {
        execute("UPDATE sys_org SET established_date = DATE '2020-05-01' WHERE id = 10");

        sysOrgService.update(updateDto(10L, 1L, "SUB-10", OrgType.SUBSIDIARY.getCode(), "子公司"));

        assertNull(establishedDate(10L));
    }

    @Test
    void moveSubtreeKeepsDescendantEstablishedDate() throws Exception {
        execute("UPDATE sys_org SET established_date = DATE '2020-05-01' WHERE id = 20");

        sysOrgService.update(updateDto(10L, 5L, "SUB-10", OrgType.SUBSIDIARY.getCode(), "子公司"));

        assertRow(20L, 10L, "0,5,10", 3);
        assertEquals(LocalDate.of(2020, 5, 1), establishedDate(20L));
    }

    @Test
    void rejectsSelfAsParent() {
        BizException ex = assertThrows(BizException.class,
            () -> sysOrgService.update(updateDto(10L, 10L, "SUB-10", OrgType.SUBSIDIARY.getCode(), "子公司")));
        assertEquals("system.org.parent.self-forbidden", ex.getMessageKey());
    }

    @Test
    void rejectsHangUnderOwnDescendant() {
        BizException ex = assertThrows(BizException.class,
            () -> sysOrgService.update(updateDto(10L, 20L, "SUB-10", OrgType.SUBSIDIARY.getCode(), "子公司")));
        assertEquals("system.org.parent.descendant-forbidden", ex.getMessageKey());
        verify(userContextCache, never()).evict(anyCollection(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void disablingWithEnabledChildNeedsConfirmationThenDisablesChild() throws Exception {
        SysOrgUpdateDTO dto = updateDto(10L, 1L, "SUB-10", OrgType.SUBSIDIARY.getCode(), "子公司");
        dto.setStatus(0);

        BizException ex = assertThrows(BizException.class, () -> sysOrgService.update(dto));
        assertEquals("system.org.disable.enabled-descendants", ex.getMessageKey());
        assertStatus("sys_org", 20L, 1, 0);

        dto.setCascade(true);
        sysOrgService.update(dto);

        assertStatus("sys_org", 10L, 0, 1);
        assertStatus("sys_org", 20L, 0, 1);
        assertStatus("sys_org", 1L, 1, 0);
    }

    @Test
    void enablingRestoresDisabledChildOnlyWhenCascadeRequested() throws Exception {
        execute("UPDATE sys_org SET status = 0 WHERE id IN (10, 20)");
        SysOrgUpdateDTO dto = updateDto(10L, 1L, "SUB-10", OrgType.SUBSIDIARY.getCode(), "子公司");

        sysOrgService.update(dto);

        assertStatus("sys_org", 10L, 1, 1);
        assertStatus("sys_org", 20L, 0, 0);

        // 没有启用的下级时直接停用，不需要确认
        dto.setVersion(1);
        dto.setStatus(0);
        sysOrgService.update(dto);
        assertStatus("sys_org", 10L, 0, 2);

        dto.setVersion(2);
        dto.setStatus(1);
        dto.setCascade(true);
        sysOrgService.update(dto);

        assertStatus("sys_org", 10L, 1, 3);
        assertStatus("sys_org", 20L, 1, 1);
    }

    /**
     * 构造组织修改请求，版本为 0，状态启用
     *
     * @param id       组织 ID
     * @param parentId 新的上级组织 ID
     * @param code     组织编码
     * @param orgType  组织类型
     * @param name     组织名称
     * @return {@link SysOrgUpdateDTO} 组织修改请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private static SysOrgUpdateDTO updateDto(Long id, Long parentId, String code, Integer orgType, String name) {
        SysOrgUpdateDTO dto = new SysOrgUpdateDTO();
        dto.setId(id);
        dto.setVersion(0);
        dto.setParentId(parentId);
        dto.setOrgType(orgType);
        dto.setName(name);
        dto.setCode(code);
        dto.setStatus(1);
        dto.setSort(0);
        return dto;
    }

    /**
     * 绕过服务直接改库，准备测试数据
     *
     * @param sql 要执行的 SQL
     * @throws Exception 连接或执行失败时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private void execute(String sql) throws Exception {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    /**
     * 直接读库中的成立日期，不经过实体转换
     *
     * @param id 组织 ID
     * @return {@link LocalDate} 成立日期，未填写时为空
     * @throws Exception 连接或查询失败时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private LocalDate establishedDate(Long id) throws Exception {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT established_date FROM sys_org WHERE id = " + id)) {
            assertTrue(rs.next());
            return rs.getObject("established_date", LocalDate.class);
        }
    }

    /**
     * 同时核对库中的行和仓储读出的实体，上级、祖先路径和层级都要一致
     *
     * @param id        组织 ID
     * @param parentId  期望的上级组织 ID
     * @param ancestors 期望的祖先路径
     * @param level     期望的层级
     * @throws Exception 连接或查询失败时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private void assertRow(Long id, Long parentId, String ancestors, int level) throws Exception {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery(
                 "SELECT parent_id, ancestors, level FROM sys_org WHERE id = " + id)) {
            assertTrue(rs.next());
            assertEquals(parentId, rs.getLong("parent_id"));
            assertEquals(ancestors, rs.getString("ancestors"));
            assertEquals(level, rs.getInt("level"));
        }
        SysOrg entity = repository.findById(id);
        assertEquals(parentId, entity.getParentId());
        assertEquals(ancestors, entity.getAncestors());
        assertEquals(level, entity.getLevel());
    }

    /**
     * 直接读库核对状态与版本号
     *
     * @param table   表名
     * @param id      主键
     * @param status  期望状态
     * @param version 期望版本号
     * @throws Exception 读库失败时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private void assertStatus(String table, Long id, int status, int version) throws Exception {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT status, version FROM " + table + " WHERE id = " + id)) {
            assertTrue(rs.next());
            assertEquals(status, rs.getInt("status"));
            assertEquals(version, rs.getInt("version"));
        }
    }
}
