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
import cn.zclabs.panova.modules.system.application.assembler.SysDeptAssembler;
import cn.zclabs.panova.modules.system.application.assembler.SysDeptAssemblerImpl;
import cn.zclabs.panova.modules.system.application.dto.dept.SysDeptUpdateDTO;
import cn.zclabs.panova.modules.system.application.service.SysDeptPositionService;
import cn.zclabs.panova.modules.system.application.service.SysDeptService;
import cn.zclabs.panova.modules.system.domain.entity.SysDept;
import cn.zclabs.panova.modules.system.domain.repository.SysOrgRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserDeptRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysDeptDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysUserDeptDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysDeptMapper;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysUserDeptMapper;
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
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.RETURNS_MOCKS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 部门树移动：H2 SqlSession 校验三级子树 ancestors/level、成环与跨组织拒绝
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
class SysDeptSubtreeMoveSqlSessionTest {

    /**
     * 执行 Mapper 集成测试的 SQL 会话
     */
    private SqlSession sqlSession;

    /**
     * 被测部门服务，验证子树移动及事务处理
     */
    private SysDeptService sysDeptService;

    /**
     * 通过测试 Mapper 执行部门持久化的仓储实现
     */
    private SysDeptRepositoryImpl repository;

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
        dataSource.setURL("jdbc:h2:mem:sys_dept_move_" + UuidUtils.compactUuid()
            + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        dataSource.setUser("sa");
        dataSource.setPassword("");
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("""
                CREATE TABLE sys_dept (
                    id BIGINT PRIMARY KEY,
                    org_id BIGINT NOT NULL,
                    parent_id BIGINT NOT NULL DEFAULT 0,
                    ancestors VARCHAR(512) NOT NULL DEFAULT '0',
                    level INTEGER NOT NULL DEFAULT 1,
                    name VARCHAR(64) NOT NULL,
                    code VARCHAR(64) NOT NULL,
                    sort INTEGER NOT NULL DEFAULT 0,
                    status SMALLINT NOT NULL DEFAULT 1,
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
                CREATE TABLE sys_user_dept (
                    id BIGINT PRIMARY KEY,
                    user_id BIGINT NOT NULL,
                    dept_id BIGINT NOT NULL,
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
            // 1 和 5 是同组织的顶级部门，10→20→30 三级子树从 1 下移到 5 下
            // 200 是另一组织的顶级部门，用于验证跨组织移动被拒绝
            statement.execute("""
                INSERT INTO sys_dept (id, org_id, parent_id, ancestors, level, name, code, sort, status, version, deleted)
                VALUES
                (1, 100, 0, '0', 1, '根部门', 'D-1', 0, 1, 0, 0),
                (5, 100, 0, '0', 1, '新上级根', 'D-5', 0, 1, 0, 0),
                (10, 100, 1, '0,1', 2, '待挪', 'D-10', 0, 1, 0, 0),
                (20, 100, 10, '0,1,10', 3, '子级', 'D-20', 0, 1, 0, 0),
                (30, 100, 20, '0,1,10,20', 4, '孙级', 'D-30', 0, 1, 0, 0),
                (200, 999, 0, '0', 1, '外组织根', 'D-200', 0, 1, 0, 0)
                """);
        }

        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new OptimisticLockerInnerInterceptor());
        configuration.addInterceptor(interceptor);
        configuration.setEnvironment(new Environment("test", new JdbcTransactionFactory(), dataSource));
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        TableInfoHelper.initTableInfo(assistant, SysDeptDO.class);
        TableInfoHelper.initTableInfo(assistant, SysUserDeptDO.class);
        configuration.addMapper(SysDeptMapper.class);
        configuration.addMapper(SysUserDeptMapper.class);
        SqlSessionFactory sqlSessionFactory = new MybatisSqlSessionFactoryBuilder().build(configuration);
        sqlSession = sqlSessionFactory.openSession(true);

        SysDeptAssembler assembler = new SysDeptAssemblerImpl();
        repository = new SysDeptRepositoryImpl(
            sqlSession.getMapper(SysDeptMapper.class),
            sqlSession.getMapper(SysUserDeptMapper.class),
            assembler);
        SysUserDeptRepository sysUserDeptRepository = mock(SysUserDeptRepository.class);
        when(sysUserDeptRepository.findUserIdsByDeptIds(anyCollection())).thenReturn(List.of());
        userContextCache = mock(UserContextCache.class);
        sysDeptService = new SysDeptService(
            assembler, mock(OperationLogRecorder.class, RETURNS_MOCKS), repository, mock(SysOrgRepository.class),
            sysUserDeptRepository,
            mock(SysDeptPositionService.class), userContextCache);
    }

    @AfterEach
    void tearDown() {
        if (sqlSession != null) {
            sqlSession.close();
        }
    }

    @Test
    void moveThreeLevelSubtreeRewritesAllDescendantPaths() throws Exception {
        sysDeptService.update(updateDto(10L, 100L, 5L, "D-10", "待挪"));

        assertRow(10L, 5L, "0,5", 2);
        assertRow(20L, 10L, "0,5,10", 3);
        assertRow(30L, 20L, "0,5,10,20", 4);

        Set<Long> underOld = repository.findSelfAndDescendantIds(List.of(1L));
        assertEquals(Set.of(1L), underOld);

        Set<Long> underNew = repository.findSelfAndDescendantIds(List.of(5L));
        assertTrue(underNew.containsAll(Set.of(5L, 10L, 20L, 30L)));
    }

    @Test
    void rejectsSelfAsParent() {
        BizException ex = assertThrows(BizException.class,
            () -> sysDeptService.update(updateDto(10L, 100L, 10L, "D-10", "待挪")));
        assertEquals("system.dept.parent.self-forbidden", ex.getMessageKey());
    }

    @Test
    void rejectsHangUnderOwnDescendant() {
        BizException ex = assertThrows(BizException.class,
            () -> sysDeptService.update(updateDto(10L, 100L, 30L, "D-10", "待挪")));
        assertEquals("system.dept.parent.descendant-forbidden", ex.getMessageKey());
    }

    @Test
    void rejectsOrgIdChange() {
        BizException ex = assertThrows(BizException.class,
            () -> sysDeptService.update(updateDto(10L, 999L, 1L, "D-10", "待挪")));
        assertEquals("system.dept.org.immutable", ex.getMessageKey());
        verify(userContextCache, never()).evict(anyCollection(), any());
    }

    @Test
    void rejectsCrossOrgParent() {
        BizException ex = assertThrows(BizException.class,
            () -> sysDeptService.update(updateDto(10L, 100L, 200L, "D-10", "待挪")));
        assertEquals("system.dept.parent.org-mismatch", ex.getMessageKey());
        verify(userContextCache, never()).evict(anyCollection(), any());
    }

    @Test
    void disablingWithEnabledChildrenNeedsConfirmationThenDisablesWholeSubtree() throws Exception {
        SysDeptUpdateDTO dto = updateDto(10L, 100L, 1L, "D-10", "待挪");
        dto.setStatus(0);

        BizException ex = assertThrows(BizException.class, () -> sysDeptService.update(dto));
        assertEquals("system.dept.disable.enabled-descendants", ex.getMessageKey());
        assertStatus("sys_dept", 20L, 1, 0);

        dto.setCascade(true);
        sysDeptService.update(dto);

        assertStatus("sys_dept", 10L, 0, 1);
        assertStatus("sys_dept", 20L, 0, 1);
        assertStatus("sys_dept", 30L, 0, 1);
        assertStatus("sys_dept", 1L, 1, 0);
    }

    @Test
    void enablingRestoresDisabledChildrenOnlyWhenCascadeRequested() throws Exception {
        SysDeptUpdateDTO dto = updateDto(10L, 100L, 1L, "D-10", "待挪");
        dto.setStatus(0);
        dto.setCascade(true);
        sysDeptService.update(dto);

        dto.setVersion(1);
        dto.setStatus(1);
        dto.setCascade(false);
        sysDeptService.update(dto);

        assertStatus("sys_dept", 10L, 1, 2);
        assertStatus("sys_dept", 20L, 0, 1);
        assertStatus("sys_dept", 30L, 0, 1);

        // 没有启用的下级时直接停用，不需要确认
        dto.setVersion(2);
        dto.setStatus(0);
        sysDeptService.update(dto);
        assertStatus("sys_dept", 10L, 0, 3);

        dto.setVersion(3);
        dto.setStatus(1);
        dto.setCascade(true);
        sysDeptService.update(dto);

        assertStatus("sys_dept", 10L, 1, 4);
        assertStatus("sys_dept", 20L, 1, 2);
        assertStatus("sys_dept", 30L, 1, 2);
    }

    private static SysDeptUpdateDTO updateDto(Long id, Long orgId, Long parentId, String code, String name) {
        SysDeptUpdateDTO dto = new SysDeptUpdateDTO();
        dto.setId(id);
        dto.setVersion(0);
        dto.setOrgId(orgId);
        dto.setParentId(parentId);
        dto.setCode(code);
        dto.setName(name);
        dto.setStatus(1);
        dto.setSort(0);
        return dto;
    }

    private void assertRow(Long id, Long parentId, String ancestors, int level) throws Exception {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery(
                 "SELECT parent_id, ancestors, level FROM sys_dept WHERE id = " + id)) {
            assertTrue(rs.next());
            assertEquals(parentId, rs.getLong("parent_id"));
            assertEquals(ancestors, rs.getString("ancestors"));
            assertEquals(level, rs.getInt("level"));
        }
        SysDept entity = repository.findById(id);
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
