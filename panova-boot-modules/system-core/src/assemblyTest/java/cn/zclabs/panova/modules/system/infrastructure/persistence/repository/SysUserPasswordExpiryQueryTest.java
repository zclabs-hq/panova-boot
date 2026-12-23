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
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterCompiler;
import cn.zclabs.panova.modules.system.application.assembler.SysUserAssembler;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysUserDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysUserMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 密码到期提醒用户的筛选条件：只取启用用户，起算时间按最近改密时间回退建号时间，上限由调用方传入
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-15
 */
@ExtendWith(MockitoExtension.class)
class SysUserPasswordExpiryQueryTest {

    @Mock
    private SysUserMapper sysUserMapper;

    @Mock
    private SysUserAssembler sysUserAssembler;

    @Mock
    private TableFilterCompiler tableFilterCompiler;

    /**
     * 被测用户仓储，验证查询条件
     */
    private SysUserRepositoryImpl repository;

    @BeforeAll
    static void initializeTableMetadata() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        TableInfoHelper.initTableInfo(assistant, SysUserDO.class);
    }

    @BeforeEach
    void setUp() {
        repository = new SysUserRepositoryImpl(sysUserMapper, sysUserAssembler, tableFilterCompiler);
    }

    @Test
    void expiringUsersAreEnabledAndAnchoredOnPasswordChangeOrCreation() {
        Instant anchorBefore = Instant.parse("2026-08-03T01:00:00Z");
        SysUserDO row = new SysUserDO();
        SysUser user = new SysUser();
        when(sysUserMapper.selectList(any())).thenReturn(List.of(row));
        when(sysUserAssembler.toEntity(row)).thenReturn(user);

        List<SysUser> users = repository.findPasswordExpiringUsers(anchorBefore);

        assertEquals(List.of(user), users);
        ArgumentCaptor<LambdaQueryWrapper<SysUserDO>> captor = lambdaQueryCaptor();
        verify(sysUserMapper).selectList(captor.capture());
        LambdaQueryWrapper<SysUserDO> wrapper = captor.getValue();
        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("status ="), sql);
        assertTrue(sql.contains("COALESCE(last_password_update_time, created_at) <= "), sql);
        assertTrue(sql.contains("ORDER BY id ASC"), sql);
        assertTrue(wrapper.getParamNameValuePairs().containsValue(1), "启用状态");
        assertTrue(wrapper.getParamNameValuePairs().containsValue(anchorBefore), "起算时间上限");
    }

    @Test
    void missingAnchorBoundSkipsTheQuery() {
        assertTrue(repository.findPasswordExpiringUsers(null).isEmpty());

        verifyNoInteractions(sysUserMapper, sysUserAssembler);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static <T> ArgumentCaptor<LambdaQueryWrapper<T>> lambdaQueryCaptor() {
        return (ArgumentCaptor) ArgumentCaptor.forClass(LambdaQueryWrapper.class);
    }
}
