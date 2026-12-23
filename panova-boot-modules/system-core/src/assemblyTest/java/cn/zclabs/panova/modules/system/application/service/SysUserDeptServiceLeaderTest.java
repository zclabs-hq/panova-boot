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

package cn.zclabs.panova.modules.system.application.service;

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.modules.system.application.dto.user.SysUserContextUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.user.dept.SysUserDeptVO;
import cn.zclabs.panova.modules.system.domain.entity.SysUserDept;
import cn.zclabs.panova.modules.system.domain.repository.SysDeptRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserDeptRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 直属上级保存校验：不能是本人、必须是工作区有效成员、沿上级链不能成环、平台与租户各自独立
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@ExtendWith(MockitoExtension.class)
class SysUserDeptServiceLeaderTest {

    /** 被配置的用户 */
    private static final Long USER_A = 1L;
    /** 测试用户 B */
    private static final Long USER_B = 2L;
    /** 测试用户 C */
    private static final Long USER_C = 3L;
    /** 被配置的部门 */
    private static final Long DEPT = 100L;
    /** 部门所属组织 */
    private static final Long ORG = 10L;
    /** 租户工作区 ID */
    private static final Long TENANT = 7L;

    @Mock
    private SysUserDeptRepository sysUserDeptRepository;

    @Mock
    private SysDeptRepository sysDeptRepository;

    @Mock
    private UserContextCache userContextCache;

    @Mock
    private SysUserRepository sysUserRepository;

    /** 捕获保存的部门归属 */
    @Captor
    private ArgumentCaptor<List<SysUserDept>> saved;

    @InjectMocks
    private SysUserDeptService service;

    @BeforeEach
    void setUp() {
        WorkspaceTestSupport.enter(TENANT);
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void savesLeaderOnTheDeptBinding() {
        stubDept();
        when(sysUserRepository.findActiveWorkspaceMemberIds(eq(TENANT), anyCollection())).thenReturn(List.of(USER_B));
        when(sysUserDeptRepository.findLeaderLinksByDeptId(TENANT, DEPT)).thenReturn(List.of());

        service.bindContext(USER_A, List.of(binding(USER_B)), Set.of(ORG));

        verify(sysUserDeptRepository).saveAll(saved.capture());
        assertEquals(List.of(USER_B), saved.getValue().getFirst().getLeaderUserIds());
    }

    @Test
    void leaderIsOptional() {
        stubDept();

        service.bindContext(USER_A, List.of(binding()), Set.of(ORG));

        verify(sysUserDeptRepository).saveAll(saved.capture());
        assertNull(saved.getValue().getFirst().getLeaderUserIds());
        verify(sysUserRepository, never()).findActiveWorkspaceMemberIds(any(), anyCollection());
    }

    @Test
    void rejectsSelfAsLeader() {
        stubDept();

        BizException ex = assertThrows(BizException.class,
            () -> service.bindContext(USER_A, List.of(binding(USER_A)), Set.of(ORG)));

        assertEquals("system.user-dept.leader.self", ex.getMessageKey());
        verify(sysUserDeptRepository, never()).removeByUserId(any());
    }

    @Test
    void rejectsLeaderOutsideTheWorkspace() {
        stubDept();
        when(sysUserRepository.findActiveWorkspaceMemberIds(eq(TENANT), anyCollection())).thenReturn(List.of());

        BizException ex = assertThrows(BizException.class,
            () -> service.bindContext(USER_A, List.of(binding(USER_B)), Set.of(ORG)));

        assertEquals("system.user-dept.leader.invalid", ex.getMessageKey());
        verify(sysUserDeptRepository, never()).saveAll(any());
    }

    @Test
    void rejectsDirectCycle() {
        stubDept();
        when(sysUserRepository.findActiveWorkspaceMemberIds(eq(TENANT), anyCollection())).thenReturn(List.of(USER_B));
        // B 的上级已经是 A，再把 A 的上级设为 B 就成环
        when(sysUserDeptRepository.findLeaderLinksByDeptId(TENANT, DEPT)).thenReturn(List.of(link(USER_B, USER_A)));

        BizException ex = assertThrows(BizException.class,
            () -> service.bindContext(USER_A, List.of(binding(USER_B)), Set.of(ORG)));

        assertEquals("system.user-dept.leader.circular", ex.getMessageKey());
        verify(sysUserDeptRepository, never()).saveAll(any());
    }

    @Test
    void rejectsIndirectCycle() {
        stubDept();
        when(sysUserRepository.findActiveWorkspaceMemberIds(eq(TENANT), anyCollection())).thenReturn(List.of(USER_B));
        // B → C → A
        when(sysUserDeptRepository.findLeaderLinksByDeptId(TENANT, DEPT))
            .thenReturn(List.of(link(USER_B, USER_C), link(USER_C, USER_A)));

        BizException ex = assertThrows(BizException.class,
            () -> service.bindContext(USER_A, List.of(binding(USER_B)), Set.of(ORG)));

        assertEquals("system.user-dept.leader.circular", ex.getMessageKey());
    }

    @Test
    void acceptsLongChainThatDoesNotReturn() {
        stubDept();
        when(sysUserRepository.findActiveWorkspaceMemberIds(eq(TENANT), anyCollection())).thenReturn(List.of(USER_B));
        when(sysUserDeptRepository.findLeaderLinksByDeptId(TENANT, DEPT))
            .thenReturn(List.of(link(USER_B, USER_C)));

        service.bindContext(USER_A, List.of(binding(USER_B)), Set.of(ORG));

        verify(sysUserDeptRepository).saveAll(any());
    }

    @Test
    void stopsWhenExistingDataAlreadyContainsAnUnrelatedLoop() {
        stubDept();
        when(sysUserRepository.findActiveWorkspaceMemberIds(eq(TENANT), anyCollection())).thenReturn(List.of(USER_B));
        // B ↔ C 已是历史遗留的环，不涉及 A，不应死循环，也不拦截 A 的保存
        when(sysUserDeptRepository.findLeaderLinksByDeptId(TENANT, DEPT))
            .thenReturn(List.of(link(USER_B, USER_C), link(USER_C, USER_B)));

        service.bindContext(USER_A, List.of(binding(USER_B)), Set.of(ORG));

        verify(sysUserDeptRepository).saveAll(any());
    }

    @Test
    void savesMultipleLeaders() {
        stubDept();
        when(sysUserRepository.findActiveWorkspaceMemberIds(eq(TENANT), anyCollection())).thenReturn(List.of(USER_B, USER_C));
        when(sysUserDeptRepository.findLeaderLinksByDeptId(TENANT, DEPT)).thenReturn(List.of());

        service.bindContext(USER_A, List.of(binding(USER_B, USER_C)), Set.of(ORG));

        verify(sysUserDeptRepository).saveAll(saved.capture());
        assertEquals(List.of(USER_B, USER_C), saved.getValue().getFirst().getLeaderUserIds());
    }

    @Test
    void rejectsMoreThanFiveLeaders() {
        stubDept();

        BizException ex = assertThrows(BizException.class,
            () -> service.bindContext(USER_A, List.of(binding(2L, 3L, 4L, 5L, 6L, 7L)), Set.of(ORG)));

        assertEquals("system.user-dept.leader.too-many", ex.getMessageKey());
    }

    @Test
    void rejectsDuplicateLeaders() {
        stubDept();

        BizException ex = assertThrows(BizException.class,
            () -> service.bindContext(USER_A, List.of(binding(USER_B, USER_B)), Set.of(ORG)));

        assertEquals("system.user-dept.leader.duplicate", ex.getMessageKey());
    }

    @Test
    void rejectsWhenAnyOneOfSeveralLeadersIsInvalid() {
        stubDept();
        when(sysUserRepository.findActiveWorkspaceMemberIds(eq(TENANT), anyCollection())).thenReturn(List.of(USER_B));

        BizException ex = assertThrows(BizException.class,
            () -> service.bindContext(USER_A, List.of(binding(USER_B, USER_C)), Set.of(ORG)));

        assertEquals("system.user-dept.leader.invalid", ex.getMessageKey());
    }

    @Test
    void rejectsCycleThroughSecondLeaderBranch() {
        stubDept();
        when(sysUserRepository.findActiveWorkspaceMemberIds(eq(TENANT), anyCollection())).thenReturn(List.of(USER_B, USER_C));
        // A → [B, C]，C → [A]
        when(sysUserDeptRepository.findLeaderLinksByDeptId(TENANT, DEPT)).thenReturn(List.of(link(USER_C, USER_A)));

        BizException ex = assertThrows(BizException.class,
            () -> service.bindContext(USER_A, List.of(binding(USER_B, USER_C)), Set.of(ORG)));

        assertEquals("system.user-dept.leader.circular", ex.getMessageKey());
    }

    @Test
    void platformWorkspaceChecksMembershipAndChainWithoutTenant() {
        WorkspaceTestSupport.enter(null);
        stubDept();
        when(sysUserRepository.findActiveWorkspaceMemberIds(eq(null), anyCollection())).thenReturn(List.of(USER_B));
        when(sysUserDeptRepository.findLeaderLinksByDeptId(null, DEPT)).thenReturn(List.of());

        service.bindContext(USER_A, List.of(binding(USER_B)), Set.of(ORG));

        verify(sysUserRepository).findActiveWorkspaceMemberIds(eq(null), anyCollection());
        verify(sysUserDeptRepository).findLeaderLinksByDeptId(null, DEPT);
        verify(sysUserRepository, never()).findActiveWorkspaceMemberIds(eq(TENANT), anyCollection());
    }

    @Test
    void tenantWorkspaceNeverReadsPlatformChain() {
        stubDept();
        when(sysUserRepository.findActiveWorkspaceMemberIds(eq(TENANT), anyCollection())).thenReturn(List.of(USER_B));
        when(sysUserDeptRepository.findLeaderLinksByDeptId(TENANT, DEPT)).thenReturn(List.of());

        service.bindContext(USER_A, List.of(binding(USER_B)), Set.of(ORG));

        verify(sysUserDeptRepository, never()).findLeaderLinksByDeptId(null, DEPT);
    }

    private void stubDept() {
        when(sysDeptRepository.findOrgIdMapByIds(any())).thenReturn(Map.of(DEPT, ORG));
    }

    private static SysUserContextUpdateDTO.DeptBinding binding(Long... leaderUserIds) {
        SysUserContextUpdateDTO.DeptBinding dto = new SysUserContextUpdateDTO.DeptBinding();
        dto.setDeptId(DEPT);
        dto.setPrimaryFlag(1);
        dto.setPrincipalFlag(0);
        dto.setLeaderUserIds(Arrays.stream(leaderUserIds).filter(Objects::nonNull).toList());
        return dto;
    }

    private static SysUserDeptVO link(Long userId, Long... leaderUserIds) {
        return SysUserDeptVO.builder().userId(userId).deptId(DEPT).leaderUserIds(List.of(leaderUserIds)).build();
    }
}
