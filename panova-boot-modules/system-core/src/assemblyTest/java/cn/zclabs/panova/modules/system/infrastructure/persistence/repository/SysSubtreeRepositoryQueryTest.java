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

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import cn.zclabs.panova.modules.system.application.assembler.SysDeptAssembler;
import cn.zclabs.panova.modules.system.application.assembler.SysOrgAssembler;
import cn.zclabs.panova.modules.system.domain.entity.SysDept;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysDeptDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysOrgDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysDeptMapper;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysOrgMapper;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysUserDeptMapper;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysUserOrgMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 子树查询只加载计算所需列，并在无有效根节点时跳过数据库
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@ExtendWith(MockitoExtension.class)
class SysSubtreeRepositoryQueryTest {

    @Mock
    private SysDeptMapper sysDeptMapper;

    @Mock
    private SysDeptAssembler sysDeptAssembler;

    @Mock
    private SysUserDeptMapper sysUserDeptMapper;

    @Mock
    private SysOrgMapper sysOrgMapper;

    @Mock
    private SysOrgAssembler sysOrgAssembler;

    @Mock
    private SysUserOrgMapper sysUserOrgMapper;

    /**
     * 通过测试 Mapper 执行部门持久化的仓储实现
     */
    private SysDeptRepositoryImpl sysDeptRepository;

    /**
     * 通过测试 Mapper 执行组织持久化的仓储实现
     */
    private SysOrgRepositoryImpl sysOrgRepository;

    @BeforeAll
    static void initializeTableMetadata() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        TableInfoHelper.initTableInfo(assistant, SysDeptDO.class);
        TableInfoHelper.initTableInfo(assistant, SysOrgDO.class);
    }

    @BeforeEach
    void setUp() {
        sysDeptRepository = new SysDeptRepositoryImpl(sysDeptMapper, sysUserDeptMapper, sysDeptAssembler);
        sysOrgRepository = new SysOrgRepositoryImpl(sysOrgMapper, sysUserOrgMapper, sysOrgAssembler);
    }

    @Test
    void invalidRootsSkipDatabaseQueries() {
        assertTrue(sysDeptRepository.findEnabledSubtreeIds(List.of(), true, true).isEmpty());
        assertTrue(sysOrgRepository.findEnabledSubtreeIds(Arrays.asList(null, null), true, true).isEmpty());

        verify(sysDeptMapper, never()).selectList(any());
        verify(sysOrgMapper, never()).selectList(any());
    }

    @Test
    void descendantQuerySelectsOnlyIdAndAncestorPath() {
        SysDeptDO root = dept(1L, "0");
        SysDeptDO child = dept(2L, "0,1");
        when(sysDeptMapper.selectList(any())).thenReturn(List.of(root, child));

        Set<Long> result = sysDeptRepository.findEnabledSubtreeIds(List.of(1L), true, true);

        assertEquals(Set.of(1L, 2L), result);
        ArgumentCaptor<LambdaQueryWrapper<SysDeptDO>> captor = lambdaQueryCaptor();
        verify(sysDeptMapper).selectList(captor.capture());
        assertEquals("id,ancestors", captor.getValue().getSqlSelect());
        assertTrue(captor.getValue().getSqlSegment().contains("status"));
        assertAncestorPatterns(captor.getValue().getSqlSegment(), captor.getValue().getParamNameValuePairs().values());
    }

    @Test
    void descendantQueryDropsPartialIdMatchesReturnedBySql() {
        when(sysDeptMapper.selectList(any())).thenReturn(List.of(dept(1L, "0"), dept(2L, "0,1"), dept(11L, "0,11")));

        Set<Long> result = sysDeptRepository.findEnabledSubtreeIds(List.of(1L), true, true);

        assertEquals(Set.of(1L, 2L), result);
    }

    @Test
    void selfAndDescendantsLoadsMatchingEntitiesInOneQuery() {
        when(sysDeptMapper.selectList(any())).thenReturn(List.of(dept(1L, "0"), dept(2L, "0,1"), dept(11L, "0,11")));
        when(sysDeptAssembler.toEntity(any())).thenAnswer(invocation -> toDept(invocation.getArgument(0)));

        List<SysDept> result = sysDeptRepository.findSelfAndDescendants(List.of(1L));

        assertEquals(List.of(1L, 2L), result.stream().map(SysDept::getId).toList());
        ArgumentCaptor<LambdaQueryWrapper<SysDeptDO>> captor = lambdaQueryCaptor();
        verify(sysDeptMapper).selectList(captor.capture());
        verify(sysDeptMapper, never()).selectByIds(any());
        assertNull(captor.getValue().getSqlSelect());
        assertAncestorPatterns(captor.getValue().getSqlSegment(), captor.getValue().getParamNameValuePairs().values());
    }

    @Test
    void orgDescendantQueryNarrowsByAncestorPattern() {
        when(sysOrgMapper.selectList(any())).thenReturn(List.of(org(1L, "0"), org(2L, "0,1"), org(11L, "0,11")));

        Set<Long> result = sysOrgRepository.findEnabledSubtreeIds(List.of(1L), true, true);

        assertEquals(Set.of(1L, 2L), result);
        ArgumentCaptor<LambdaQueryWrapper<SysOrgDO>> captor = lambdaQueryCaptor();
        verify(sysOrgMapper).selectList(captor.capture());
        assertEquals("id,ancestors", captor.getValue().getSqlSelect());
        assertAncestorPatterns(captor.getValue().getSqlSegment(), captor.getValue().getParamNameValuePairs().values());
    }

    @Test
    void selfOnlyQueryUsesIdProjectionAndPrimaryKeyCondition() {
        when(sysOrgMapper.selectList(any())).thenReturn(List.of(org(1L), org(2L)));

        Set<Long> result = sysOrgRepository.findEnabledSubtreeIds(List.of(1L), true, false);

        assertEquals(Set.of(1L), result);
        ArgumentCaptor<LambdaQueryWrapper<SysOrgDO>> captor = lambdaQueryCaptor();
        verify(sysOrgMapper).selectList(captor.capture());
        assertEquals("id", captor.getValue().getSqlSelect());
        assertTrue(captor.getValue().getSqlSegment().contains("id"));
        assertTrue(captor.getValue().getSqlSegment().contains("status"));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static <T> ArgumentCaptor<LambdaQueryWrapper<T>> lambdaQueryCaptor() {
        return (ArgumentCaptor) ArgumentCaptor.forClass(LambdaQueryWrapper.class);
    }

    private static SysDeptDO dept(Long id, String ancestors) {
        SysDeptDO row = new SysDeptDO();
        row.setId(id);
        row.setAncestors(ancestors);
        return row;
    }

    private static SysOrgDO org(Long id) {
        return org(id, null);
    }

    private static SysOrgDO org(Long id, String ancestors) {
        SysOrgDO row = new SysOrgDO();
        row.setId(id);
        row.setAncestors(ancestors);
        return row;
    }

    private static SysDept toDept(SysDeptDO row) {
        SysDept entity = new SysDept();
        entity.setId(row.getId());
        entity.setAncestors(row.getAncestors());
        return entity;
    }

    private static void assertAncestorPatterns(String sql, Collection<Object> params) {
        assertTrue(sql.contains("ancestors"));
        assertTrue(sql.toUpperCase().contains("LIKE"));
        assertTrue(params.contains("1"));
        assertTrue(params.contains("1,%"));
        assertTrue(params.contains("%,1,%"));
        assertTrue(params.contains("%,1"));
    }
}
