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
import cn.zclabs.panova.modules.system.application.assembler.SysIdentityAssembler;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysIdentityDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysIdentityMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 登录身份查重条件测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
@ExtendWith(MockitoExtension.class)
class SysIdentityRepositoryQueryTest {

    @Mock
    private SysIdentityMapper sysIdentityMapper;

    @Mock
    private SysIdentityAssembler sysIdentityAssembler;

    /**
     * 被测身份凭据仓储，验证查询条件
     */
    private SysIdentityRepositoryImpl repository;

    @BeforeAll
    static void initializeTableMetadata() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        TableInfoHelper.initTableInfo(assistant, SysIdentityDO.class);
    }

    @BeforeEach
    void setUp() {
        repository = new SysIdentityRepositoryImpl(sysIdentityMapper, sysIdentityAssembler);
    }

    @Test
    void accountUniquenessIgnoresCase() {
        repository.existsByTypeAndIdentifier(IdentityType.ACCOUNT, "Admin");

        ArgumentCaptor<LambdaQueryWrapper<SysIdentityDO>> captor = lambdaQueryCaptor();
        verify(sysIdentityMapper).exists(captor.capture());
        assertTrue(captor.getValue().getSqlSegment().contains("LOWER(identifier) = LOWER("));
    }

    @Test
    void otherIdentityTypesKeepExactComparison() {
        repository.existsByTypeAndIdentifier(IdentityType.EMAIL, "User@example.com");

        ArgumentCaptor<LambdaQueryWrapper<SysIdentityDO>> captor = lambdaQueryCaptor();
        verify(sysIdentityMapper).exists(captor.capture());
        assertTrue(captor.getValue().getSqlSegment().contains("identifier"));
        assertFalse(captor.getValue().getSqlSegment().contains("LOWER(identifier)"));
    }

    @Test
    void verifiedIdentitiesOfUsersAreReadInOneQuery() {
        repository.findVerifiedByUserIds(List.of(1L, 2L), List.of(IdentityType.EMAIL, IdentityType.PHONE));

        ArgumentCaptor<LambdaQueryWrapper<SysIdentityDO>> captor = lambdaQueryCaptor();
        verify(sysIdentityMapper).selectList(captor.capture());
        String sql = captor.getValue().getSqlSegment();
        assertTrue(sql.contains("user_id IN"));
        assertTrue(sql.contains("identity_type IN"));
        assertTrue(sql.contains("verified_flag ="));
    }

    @Test
    void emptyUsersSkipTheVerifiedIdentityQuery() {
        assertTrue(repository.findVerifiedByUserIds(List.of(), List.of(IdentityType.EMAIL)).isEmpty());

        verifyNoInteractions(sysIdentityMapper);
    }

    @Test
    void removesIdentitiesOfDeletedUsersByPrimaryKey() {
        SysIdentityDO account = new SysIdentityDO();
        account.setId(101L);
        SysIdentityDO phone = new SysIdentityDO();
        phone.setId(102L);
        when(sysIdentityMapper.selectList(any())).thenReturn(List.of(account, phone));

        repository.removeByUserIds(List.of(7L, 8L));

        ArgumentCaptor<LambdaQueryWrapper<SysIdentityDO>> captor = lambdaQueryCaptor();
        verify(sysIdentityMapper).selectList(captor.capture());
        assertTrue(captor.getValue().getSqlSegment().contains("user_id IN"));
        verify(sysIdentityMapper).deleteByIds(List.of(101L, 102L));
    }

    @Test
    void removeByUserIdsSkipsDeleteWhenNoIdentityExistsOrInputIsEmpty() {
        repository.removeByUserIds(List.of());
        verifyNoInteractions(sysIdentityMapper);

        when(sysIdentityMapper.selectList(any())).thenReturn(List.of());
        repository.removeByUserIds(List.of(7L));
        verify(sysIdentityMapper, never()).deleteByIds(any());
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static <T> ArgumentCaptor<LambdaQueryWrapper<T>> lambdaQueryCaptor() {
        return (ArgumentCaptor) ArgumentCaptor.forClass(LambdaQueryWrapper.class);
    }
}
