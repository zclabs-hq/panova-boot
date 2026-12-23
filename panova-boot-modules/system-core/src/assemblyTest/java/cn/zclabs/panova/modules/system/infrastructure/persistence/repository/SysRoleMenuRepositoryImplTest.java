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
import cn.zclabs.panova.modules.system.application.assembler.SysRoleMenuAssembler;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysRoleMenuDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysRoleMenuMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.any;

/**
 * 批量撤权只生成一条同时限定角色和菜单的删除条件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@ExtendWith(MockitoExtension.class)
class SysRoleMenuRepositoryImplTest {

    @Mock
    private SysRoleMenuMapper mapper;

    @Mock
    private SysRoleMenuAssembler assembler;

    /** 捕获删除条件，核对角色和菜单两个集合均参与限定 */
    @Captor
    private ArgumentCaptor<LambdaQueryWrapper<SysRoleMenuDO>> wrapperCaptor;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new Configuration(), "test"), SysRoleMenuDO.class);
    }

    @Test
    void removesRoleAndMenuIntersectionInOneDelete() {
        SysRoleMenuRepositoryImpl repository = new SysRoleMenuRepositoryImpl(mapper, assembler);
        repository.removeByRoleIdsAndMenuIds(List.of(3L, 4L), List.of(11L, 12L));

        verify(mapper).delete(wrapperCaptor.capture());
        String sql = wrapperCaptor.getValue().getSqlSegment();
        assertTrue(sql.contains("roleId IN"), sql);
        assertTrue(sql.contains("menuId IN"), sql);
        assertEquals(Set.of(3L, 4L, 11L, 12L), Set.copyOf(wrapperCaptor.getValue().getParamNameValuePairs().values()));
    }

    @Test
    void emptyInputDoesNotDelete() {
        SysRoleMenuRepositoryImpl repository = new SysRoleMenuRepositoryImpl(mapper, assembler);
        repository.removeByRoleIdsAndMenuIds(List.of(), List.of(11L));
        repository.removeByRoleIdsAndMenuIds(List.of(3L), List.of());

        verify(mapper, never()).delete(any());
    }
}
