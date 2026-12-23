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
import cn.zclabs.panova.common.enums.ReceiverRange;
import cn.zclabs.panova.common.enums.ReceiverRuleMode;
import cn.zclabs.panova.common.enums.ReceiverRuleType;
import cn.zclabs.panova.modules.system.api.enums.RoleCode;
import cn.zclabs.panova.modules.system.api.message.receiver.dto.ReceiverRuleCriteriaDTO;
import cn.zclabs.panova.modules.system.api.message.receiver.dto.ReceiverRuleQueryDTO;
import cn.zclabs.panova.modules.system.api.org.SysDirectLeaderApi;
import cn.zclabs.panova.modules.system.application.assembler.SysMessageSceneAssembler;
import cn.zclabs.panova.modules.system.controller.vo.role.SysRoleVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.domain.enums.ReceiverRuleSkip;
import cn.zclabs.panova.modules.system.domain.model.ReceiverRuleBasis;
import cn.zclabs.panova.modules.system.domain.model.ReceiverRuleUsers;
import cn.zclabs.panova.modules.system.domain.repository.SysDeptRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysOrgRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysPositionRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserDeptRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserOrgRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserPositionRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRoleRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 验证接收人规则的计算顺序、排除、成员筛选和失效引用检查，以及 {@link SysReceiverRuleApiService} 对外的入口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-12
 */
@ExtendWith(MockitoExtension.class)
class SysReceiverRuleServiceTest {

    /** 租户工作区 */
    private static final Long TENANT = 7L;
    /** 角色 */
    private static final Long ROLE = 10L;
    /** 已停用的角色 */
    private static final Long DISABLED_ROLE = 11L;
    /** 部门 */
    private static final Long DEPT = 100L;
    /** 单据所属部门 */
    private static final Long ANCHOR_DEPT = 200L;
    /** 已离开工作区的用户 */
    private static final Long GONE = 99L;

    @Mock
    private SysUserRepository sysUserRepository;
    @Mock
    private SysRoleRepository sysRoleRepository;
    @Mock
    private SysPositionRepository sysPositionRepository;
    @Mock
    private SysUserPositionRepository sysUserPositionRepository;
    @Mock
    private SysDeptRepository sysDeptRepository;
    @Mock
    private SysUserDeptRepository sysUserDeptRepository;
    @Mock
    private SysOrgRepository sysOrgRepository;
    @Mock
    private SysUserOrgRepository sysUserOrgRepository;
    @Mock
    private SysDirectLeaderApi sysDirectLeaderApi;
    @Mock
    private SysTenantRepository sysTenantRepository;
    @Mock
    private SysUserRoleRepository sysUserRoleRepository;

    /** 当前工作区的有效成员 */
    private final Set<Long> activeMembers = Set.of(1L, 2L, 3L, 4L, 5L, 6L);

    /** 被测用例 */
    private SysReceiverRuleService service;

    @BeforeEach
    void setUp() {
        WorkspaceTestSupport.enter(TENANT);
        service = new SysReceiverRuleService(sysDeptRepository, sysOrgRepository, sysPositionRepository,
            sysRoleRepository, sysUserDeptRepository, sysUserOrgRepository, sysUserPositionRepository,
            sysUserRepository, sysDirectLeaderApi);
        lenient().when(sysUserRepository.findActiveWorkspaceMemberIds(eq(TENANT), anyCollection()))
            .thenAnswer(invocation -> {
                Collection<Long> ids = invocation.getArgument(1);
                return ids.stream().filter(activeMembers::contains).toList();
            });
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void usersFollowRuleOrderAndKeepTheirFirstPosition() {
        // 角色、部门的查询结果由库层按用户 ID 升序返回
        when(sysRoleRepository.findEnabledVOMapByIds(List.of(ROLE)))
            .thenReturn(Map.of(ROLE, SysRoleVO.builder().id(ROLE).build()));
        when(sysRoleRepository.findAllocatedUserIdsByRoleIds(List.of(ROLE)))
            .thenReturn(new LinkedHashSet<>(List.of(1L, 2L, 3L)));
        when(sysDeptRepository.findEnabledIdsByWorkspace(TENANT, List.of(DEPT))).thenReturn(List.of(DEPT));
        when(sysDeptRepository.findEnabledSubtreeIds(List.of(DEPT), true, false)).thenReturn(Set.of(DEPT));
        when(sysUserDeptRepository.findUserIdsByDeptIds(Set.of(DEPT))).thenReturn(List.of(3L, 4L));
        List<ReceiverRuleCriteriaDTO> rules = List.of(
            include(ReceiverRuleType.USER, List.of(5L, 2L)),
            include(ReceiverRuleType.ROLE, List.of(ROLE)),
            include(ReceiverRuleType.DEPT, List.of(DEPT)),
            related());

        List<Long> userIds = service.listUserIds(basis(Map.of("creator", List.of(6L, 5L))), rules);

        assertEquals(List.of(5L, 2L, 1L, 3L, 4L, 6L), userIds);
    }

    @Test
    void leaderLevelDefaultsToTheDirectLeader() {
        ReceiverRuleCriteriaDTO rule = new ReceiverRuleCriteriaDTO(ReceiverRuleMode.INCLUDE, ReceiverRuleType.DIRECT_LEADER,
            null, "initiator", null, null, null, null);

        assertEquals(1, rule.level());
        assertEquals(3, new ReceiverRuleCriteriaDTO(ReceiverRuleMode.INCLUDE, ReceiverRuleType.DIRECT_LEADER, null,
            "initiator", null, null, null, 3).level());
    }

    @Test
    void containsUserStopsAtTheFirstMatchingIncludeRule() {
        List<ReceiverRuleCriteriaDTO> rules = List.of(
            include(ReceiverRuleType.USER, List.of(1L, 2L)),
            include(ReceiverRuleType.ROLE, List.of(ROLE)),
            exclude(List.of(2L)));

        assertTrue(service.containsUser(basis(Map.of()), rules, 1L));
        // 排除规则命中、不在包含规则里、已离开工作区的都不算
        assertFalse(service.containsUser(basis(Map.of()), rules, 2L));
        assertFalse(service.containsUser(basis(Map.of()), List.of(include(ReceiverRuleType.USER, List.of(GONE))),
            GONE));
        // 用户 1 由第一条规则命中，角色规则不再解析，有效成员只查这一个人
        verify(sysRoleRepository, never()).findAllocatedUserIdsByRoleIds(anyCollection());
        verify(sysUserRepository).findActiveWorkspaceMemberIds(TENANT, List.of(1L));
    }

    @Test
    void matchingIdsSharesRoleLookupAndChecksEachExclusion() {
        when(sysRoleRepository.findEnabledVOMapByIds(List.of(ROLE)))
            .thenReturn(Map.of(ROLE, SysRoleVO.builder().id(ROLE).build()));
        when(sysRoleRepository.findAllocatedUserIdsByRoleIds(List.of(ROLE))).thenReturn(Set.of(1L));
        var role = include(ReceiverRuleType.ROLE, List.of(ROLE));
        Map<Long, ReceiverRuleQueryDTO> queries = Map.of(
            11L, new ReceiverRuleQueryDTO(List.of(role, exclude(List.of(2L))), null, null, Map.of()),
            12L, new ReceiverRuleQueryDTO(List.of(role, exclude(List.of(1L))), null, null, Map.of()),
            13L, new ReceiverRuleQueryDTO(List.of(role), null, null, Map.of()));

        assertEquals(Set.of(11L, 13L), api().matchingIds(queries, 1L));
        verify(sysRoleRepository).findEnabledVOMapByIds(List.of(ROLE));
        verify(sysRoleRepository).findAllocatedUserIdsByRoleIds(List.of(ROLE));
        verify(sysUserRepository).findActiveWorkspaceMemberIds(TENANT, List.of(1L));
    }

    @Test
    void matchingIdsSeparatesDifferentPeopleAndRejectsInactiveMembers() {
        var rules = List.of(related());
        Map<Long, ReceiverRuleQueryDTO> queries = Map.of(
            1L, new ReceiverRuleQueryDTO(rules, null, null, Map.of("creator", List.of(1L, GONE))),
            2L, new ReceiverRuleQueryDTO(rules, null, null, Map.of("creator", List.of(2L))));

        assertEquals(Set.of(1L), api().matchingIds(queries, 1L));
        assertTrue(api().matchingIds(queries, GONE).isEmpty());
    }

    @Test
    void excludedUsersAreRemovedWhereverTheyAppear() {
        List<ReceiverRuleCriteriaDTO> rules = List.of(
            include(ReceiverRuleType.USER, List.of(1L, 2L, 3L)),
            exclude(List.of(2L)),
            related());

        List<Long> userIds = service.listUserIds(basis(Map.of("creator", List.of(2L, 4L))), rules);

        assertEquals(List.of(1L, 3L, 4L), userIds);
    }

    @Test
    void onlyActiveWorkspaceMembersAreReturned() {
        List<Long> userIds = service.listUserIds(basis(Map.of()),
            List.of(include(ReceiverRuleType.USER, List.of(GONE, 1L))));

        assertEquals(List.of(1L), userIds);
    }

    @Test
    void ruleWithInvalidReferenceIsSkippedAsAWhole() {
        when(sysRoleRepository.findEnabledVOMapByIds(List.of(ROLE, DISABLED_ROLE)))
            .thenReturn(Map.of(ROLE, SysRoleVO.builder().id(ROLE).build()));

        ReceiverRuleUsers users = service.listRuleUsers(basis(Map.of()),
            include(ReceiverRuleType.ROLE, List.of(ROLE, DISABLED_ROLE)));

        assertTrue(users.userIds().isEmpty());
        assertEquals(ReceiverRuleSkip.REFERENCE_INVALID, users.skip());
        verify(sysRoleRepository, never()).findAllocatedUserIdsByRoleIds(anyCollection());
    }

    @Test
    void missingBaseAndMissingRangeAnchorAreReportedAsSkips() {
        when(sysUserPositionRepository.findUserIdsByPositionIds(List.of(30L))).thenReturn(List.of(1L));
        when(sysPositionRepository.findEnabledIdsByWorkspace(TENANT, List.of(30L))).thenReturn(List.of(30L));
        ReceiverRuleCriteriaDTO ranged = new ReceiverRuleCriteriaDTO(ReceiverRuleMode.INCLUDE, ReceiverRuleType.POSITION,
            List.of(30L), null, ReceiverRange.SAME_DEPT, ReceiverRange.BASE_DOCUMENT, null, null);

        assertEquals(ReceiverRuleSkip.BASE_EMPTY, service.listRuleUsers(basis(Map.of()), related()).skip());
        assertEquals(ReceiverRuleSkip.RANGE_MISSING, service.listRuleUsers(basis(Map.of()), ranged).skip());
    }

    @Test
    void invalidReferencesKeepRuleOrderAndIdOrder() {
        when(sysRoleRepository.findEnabledVOMapByIds(List.of(DISABLED_ROLE, ROLE)))
            .thenReturn(Map.of(ROLE, SysRoleVO.builder().id(ROLE).build()));
        SysReceiverRuleApiService api = api();

        List<List<Long>> invalid = api.listInvalidReferences(List.of(
            include(ReceiverRuleType.USER, List.of(GONE, 1L, 98L)),
            include(ReceiverRuleType.ROLE, List.of(DISABLED_ROLE, ROLE)),
            related(), include(ReceiverRuleType.ROLE, List.of(ROLE, DISABLED_ROLE))));

        assertEquals(List.of(List.of(GONE, 98L), List.of(DISABLED_ROLE), List.of(), List.of(DISABLED_ROLE)), invalid);
        verify(sysRoleRepository).findEnabledVOMapByIds(List.of(DISABLED_ROLE, ROLE));
    }

    @Test
    void largeReferenceListsAreQueriedInBatchesWithinTheWorkspace() {
        List<Long> ids = LongStream.rangeClosed(1, 65536).boxed().toList();
        when(sysUserRepository.findActiveWorkspaceMemberIds(eq(TENANT), anyCollection())).thenAnswer(call -> {
            List<Long> batch = call.getArgument(1);
            assertTrue(batch.size() < 65535);
            return batch;
        });

        assertEquals(List.of(List.of(), List.of()), api().listInvalidReferences(List.of(
            include(ReceiverRuleType.USER, ids.subList(0, 32768)),
            include(ReceiverRuleType.USER, ids.subList(32768, ids.size())))));
    }

    @Test
    void apiUsesTheCurrentWorkspaceAndTheDocumentDepartment() {
        when(sysPositionRepository.findEnabledIdsByWorkspace(TENANT, List.of(30L))).thenReturn(List.of(30L));
        when(sysUserPositionRepository.findUserIdsByPositionIds(List.of(30L))).thenReturn(List.of(1L, 2L, 3L));
        when(sysDeptRepository.findEnabledIdsByWorkspace(TENANT, List.of(ANCHOR_DEPT)))
            .thenReturn(List.of(ANCHOR_DEPT));
        when(sysDeptRepository.findEnabledSubtreeIds(List.of(ANCHOR_DEPT), true, false))
            .thenReturn(Set.of(ANCHOR_DEPT));
        when(sysUserDeptRepository.findUserIdsByDeptIds(Set.of(ANCHOR_DEPT))).thenReturn(List.of(3L, 1L));
        ReceiverRuleCriteriaDTO ranged = new ReceiverRuleCriteriaDTO(ReceiverRuleMode.INCLUDE, ReceiverRuleType.POSITION,
            List.of(30L), null, ReceiverRange.SAME_DEPT, ReceiverRange.BASE_DOCUMENT, null, null);

        List<Long> userIds = api()
            .listUserIds(new ReceiverRuleQueryDTO(List.of(ranged), null, ANCHOR_DEPT, Map.of()));

        assertEquals(List.of(1L, 3L), userIds);
    }

    @Test
    void tenantFallbackIsTheOwnerWhileStillAnActiveMember() {
        when(sysTenantRepository.findById(TENANT)).thenReturn(tenant(3L));

        assertEquals(List.of(3L), api().listFallbackUserIds());
    }

    @Test
    void tenantFallbackIsEmptyWhenTheOwnerHasLeft() {
        when(sysTenantRepository.findById(TENANT)).thenReturn(tenant(GONE));

        assertEquals(List.of(), api().listFallbackUserIds());
    }

    @Test
    void platformFallbackIsActivePlatformAdminsInIdOrder() {
        WorkspaceTestSupport.enter(null);
        when(sysUserRoleRepository.findPlatformUserIdsByRoleCode(RoleCode.PLATFORM_ADMIN.getCode()))
            .thenReturn(List.of(1L, 8L, 9L));
        when(sysUserRepository.findActiveWorkspaceMemberIds(isNull(), eq(List.of(1L, 8L, 9L))))
            .thenReturn(List.of(9L, 1L));

        assertEquals(List.of(1L, 9L), api().listFallbackUserIds());
        verifyNoInteractions(sysTenantRepository);
    }

    @Test
    void activeMembersAreCheckedInTheCurrentWorkspace() {
        assertEquals(List.of(1L), api().listActiveMembers(List.of(GONE, 1L)));
        assertEquals(List.of(), api().listActiveMembers(List.of()));
        verify(sysUserRepository).findActiveWorkspaceMemberIds(TENANT, List.of(GONE, 1L));
    }

    @Test
    void containsUserUsesTheCurrentWorkspace() {
        assertTrue(api().containsUser(new ReceiverRuleQueryDTO(List.of(include(ReceiverRuleType.USER, List.of(2L))),
            null, null, Map.of()), 2L));
        assertFalse(api().containsUser(new ReceiverRuleQueryDTO(List.of(include(ReceiverRuleType.USER, List.of(GONE))),
            null, null, Map.of()), GONE));
    }

    private SysReceiverRuleApiService api() {
        return new SysReceiverRuleApiService(service, sysTenantRepository, sysUserRoleRepository,
            Mappers.getMapper(SysMessageSceneAssembler.class));
    }

    private static SysTenant tenant(Long ownerUserId) {
        SysTenant tenant = new SysTenant();
        tenant.setId(TENANT);
        tenant.setOwnerUserId(ownerUserId);
        return tenant;
    }

    private static ReceiverRuleBasis basis(Map<String, List<Long>> persons) {
        return new ReceiverRuleBasis(TENANT, persons, null, null);
    }

    private static ReceiverRuleCriteriaDTO include(ReceiverRuleType type, List<Long> ids) {
        return new ReceiverRuleCriteriaDTO(ReceiverRuleMode.INCLUDE, type, ids, null, null, null, null, null);
    }

    private static ReceiverRuleCriteriaDTO exclude(List<Long> ids) {
        return new ReceiverRuleCriteriaDTO(ReceiverRuleMode.EXCLUDE, ReceiverRuleType.USER, ids, null, null, null, null, null);
    }

    private static ReceiverRuleCriteriaDTO related() {
        return new ReceiverRuleCriteriaDTO(ReceiverRuleMode.INCLUDE, ReceiverRuleType.RELATED, List.of(), "creator", null,
            null, null, null);
    }
}
