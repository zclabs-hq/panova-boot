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

import cn.zclabs.panova.modules.system.application.assembler.SysDeptAssembler;
import cn.zclabs.panova.modules.system.domain.entity.SysDept;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysDeptDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysDeptMapper;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysUserDeptMapper;
import org.apache.ibatis.executor.BatchResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 子树路径使用一次 MyBatis 批处理，并检查每条更新结果
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@ExtendWith(MockitoExtension.class)
class SysDeptRepositoryBatchUpdateTest {

    @Mock
    private SysDeptMapper sysDeptMapper;

    @Mock
    private SysDeptAssembler sysDeptAssembler;

    @Mock
    private SysUserDeptMapper sysUserDeptMapper;

    /**
     * 通过测试 Mapper 执行部门持久化的仓储实现
     */
    private SysDeptRepositoryImpl repository;

    /**
     * 批量更新测试中的第一条部门记录
     */
    private SysDept first;

    /**
     * 批量更新测试中的第二条部门记录
     */
    private SysDept second;

    @BeforeEach
    void setUp() {
        repository = new SysDeptRepositoryImpl(sysDeptMapper, sysUserDeptMapper, sysDeptAssembler);
        first = new SysDept();
        first.setId(1L);
        second = new SysDept();
        second.setId(2L);
        when(sysDeptAssembler.toDO(first)).thenReturn(new SysDeptDO());
        when(sysDeptAssembler.toDO(second)).thenReturn(new SysDeptDO());
    }

    @Test
    void sendsOneBatchCallAndAcceptsOnlyOneUpdatedRowPerNode() {
        when(sysDeptMapper.updateById(anyCollection())).thenReturn(List.of(batchResult(1, 1)));

        assertTrue(repository.updateSubtreePaths(List.of(first, second)));

        verify(sysDeptMapper, times(1)).updateById(anyCollection());
    }

    @Test
    void reportsOptimisticLockConflictFromBatchCounts() {
        when(sysDeptMapper.updateById(anyCollection())).thenReturn(List.of(batchResult(1, 0)));

        assertFalse(repository.updateSubtreePaths(List.of(first, second)));

        verify(sysDeptMapper, times(1)).updateById(anyCollection());
    }

    private static BatchResult batchResult(int... updateCounts) {
        BatchResult result = new BatchResult(null, "update sys_dept");
        result.setUpdateCounts(updateCounts);
        return result;
    }
}
