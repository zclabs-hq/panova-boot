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
import cn.zclabs.panova.common.enums.LeaderState;
import cn.zclabs.panova.modules.system.api.org.dto.DirectLeaderResultDTO;
import cn.zclabs.panova.modules.system.controller.vo.user.dept.SysUserDeptVO;
import cn.zclabs.panova.modules.system.domain.repository.SysDeptRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserDeptRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * 直属上级解析：单据部门 → 主部门 → 部门负责人 → 上级部门负责人，多级上溯，失效跳过，平台与租户独立
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@ExtendWith(MockitoExtension.class)
class SysDirectLeaderApiServiceTest {

    /** 租户工作区 ID */
    private static final Long TENANT = 7L;
    /** 另一个租户工作区 ID */
    private static final Long OTHER_TENANT = 8L;
    /** 单据所属部门 */
    private static final Long BILL_DEPT = 100L;
    /** 用户的主部门 */
    private static final Long MAIN_DEPT = 200L;
    /** 主部门的上级部门 */
    private static final Long PARENT_DEPT = 300L;

    /** 被解析上级的用户 */
    private static final Long ALICE = 1L;
    /** 测试用户 B */
    private static final Long BOB = 2L;
    /** 测试用户 C */
    private static final Long CAROL = 3L;
    /** 测试用户 D */
    private static final Long DAVE = 4L;
    /** 测试用户 E */
    private static final Long ERIN = 5L;

    /** 平台后台在测试数据里用 0 表示 */
    private static final Long PLATFORM = 0L;

    @Mock
    private SysUserDeptService sysUserDeptService;

    @Mock
    private SysUserDeptRepository sysUserDeptRepository;

    @Mock
    private SysDeptRepository sysDeptRepository;

    @Mock
    private SysUserRepository sysUserRepository;

    /** 被测服务，依赖全部用内存数据替身 */
    private SysDirectLeaderApiService service;

    /** 工作区 → 用户 → 部门归属 */
    private final Map<Long, Map<Long, List<SysUserDeptVO>>> rows = new HashMap<>();

    /** 工作区 → 有效成员 */
    private final Map<Long, Set<Long>> activeMembers = new HashMap<>();

    /** 工作区 → 部门 → 负责人 */
    private final Map<Long, Map<Long, List<Long>>> principals = new HashMap<>();

    @BeforeEach
    void setUp() {
        service = new SysDirectLeaderApiService(sysUserDeptService, sysDeptRepository, sysUserDeptRepository,
            sysUserRepository);
        WorkspaceTestSupport.enter(TENANT);

        lenient().when(sysUserDeptService.mapLeaderRowsByUserIds(any(), anyCollection())).thenAnswer(invocation -> {
            Long scope = scope(invocation.getArgument(0));
            Collection<Long> userIds = invocation.getArgument(1);
            Map<Long, List<SysUserDeptVO>> scoped = rows.getOrDefault(scope, Map.of());
            return userIds.stream().filter(scoped::containsKey).collect(Collectors.toMap(id -> id, scoped::get));
        });
        lenient().when(sysUserDeptRepository.findPrincipalUserIdsByDeptIds(any(), anyCollection()))
            .thenAnswer(invocation -> {
                Map<Long, List<Long>> scoped = principals.getOrDefault(scope(invocation.getArgument(0)), Map.of());
                Collection<Long> deptIds = invocation.getArgument(1);
                return deptIds.stream().filter(scoped::containsKey).collect(Collectors.toMap(id -> id, scoped::get));
            });
        lenient().when(sysUserRepository.findActiveWorkspaceMemberIds(any(), anyCollection())).thenAnswer(invocation -> {
            Set<Long> active = activeMembers.getOrDefault(scope(invocation.getArgument(0)), Set.of());
            Collection<Long> userIds = invocation.getArgument(1);
            return userIds.stream().filter(active::contains).toList();
        });
        lenient().when(sysDeptRepository.findParentIdMapByIds(anyCollection())).thenAnswer(invocation -> {
            Collection<Long> ids = invocation.getArgument(0);
            return ids.contains(MAIN_DEPT) ? Map.of(MAIN_DEPT, PARENT_DEPT) : Map.of();
        });
        // 默认所有人都是租户和平台的有效成员，具体用例按需收窄
        activeMembers.put(TENANT, new HashSet<>(List.of(ALICE, BOB, CAROL, DAVE, ERIN)));
        activeMembers.put(PLATFORM, new HashSet<>(List.of(ALICE, BOB, CAROL, DAVE, ERIN)));
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void billDeptLeaderWinsOverPrimaryDeptLeader() {
        put(TENANT, ALICE, row(ALICE, BILL_DEPT, 0, 0, BOB), row(ALICE, MAIN_DEPT, 1, 0, CAROL));

        assertEquals(List.of(BOB), service.getDirectLeaders(ALICE, BILL_DEPT, 1).userIds());
    }

    @Test
    void fallsBackToPrimaryDeptLeaderWhenBillDeptHasNone() {
        put(TENANT, ALICE, row(ALICE, BILL_DEPT, 0, 0), row(ALICE, MAIN_DEPT, 1, 0, CAROL));

        assertEquals(List.of(CAROL), service.getDirectLeaders(ALICE, BILL_DEPT, 1).userIds());
    }

    @Test
    void returnsAllLeadersConfiguredOnTheSameDept() {
        put(TENANT, ALICE, row(ALICE, MAIN_DEPT, 1, 0, BOB, CAROL));

        assertEquals(List.of(BOB, CAROL), service.getDirectLeaders(ALICE, null, 1).userIds());
    }

    @Test
    void dropsOnlyTheInvalidLeadersAmongSeveral() {
        put(TENANT, ALICE, row(ALICE, MAIN_DEPT, 1, 0, BOB, CAROL));
        activeMembers.get(TENANT).remove(BOB);

        assertEquals(List.of(CAROL), service.getDirectLeaders(ALICE, null, 1).userIds());
    }

    @Test
    void fallsBackToPrimaryDeptWhenEveryBillDeptLeaderIsInvalid() {
        put(TENANT, ALICE, row(ALICE, BILL_DEPT, 0, 0, BOB, CAROL), row(ALICE, MAIN_DEPT, 1, 0, DAVE));
        activeMembers.get(TENANT).removeAll(List.of(BOB, CAROL));

        assertEquals(List.of(DAVE), service.getDirectLeaders(ALICE, BILL_DEPT, 1).userIds());
    }

    @Test
    void multiLevelContinuesFromEveryLeaderOfThePreviousLevel() {
        put(TENANT, ALICE, row(ALICE, MAIN_DEPT, 1, 0, BOB, CAROL));
        put(TENANT, BOB, row(BOB, MAIN_DEPT, 1, 0, DAVE));
        put(TENANT, CAROL, row(CAROL, MAIN_DEPT, 1, 0, ERIN));

        assertEquals(List.of(DAVE, ERIN), service.getDirectLeaders(ALICE, null, 2).userIds());
    }

    @Test
    void withoutBillDeptStartsFromPrimaryDept() {
        put(TENANT, ALICE, row(ALICE, BILL_DEPT, 0, 0, BOB), row(ALICE, MAIN_DEPT, 1, 0, CAROL));

        assertEquals(List.of(CAROL), service.getDirectLeaders(ALICE, null, 1).userIds());
    }

    @Test
    void fallsBackToPrimaryDeptPrincipals() {
        put(TENANT, ALICE, row(ALICE, MAIN_DEPT, 1, 0));
        principals.computeIfAbsent(TENANT, _ -> new HashMap<>()).put(MAIN_DEPT, List.of(DAVE, ERIN));

        // 同一部门有多个负责人时全部返回
        assertEquals(List.of(DAVE, ERIN), service.getDirectLeaders(ALICE, BILL_DEPT, 1).userIds());
    }

    @Test
    void principalWithoutLeaderGoesToParentDeptPrincipal() {
        put(TENANT, DAVE, row(DAVE, MAIN_DEPT, 1, 1));
        principals.computeIfAbsent(TENANT, _ -> new HashMap<>()).put(MAIN_DEPT, List.of(DAVE));
        principals.get(TENANT).put(PARENT_DEPT, List.of(ERIN));

        assertEquals(List.of(ERIN), service.getDirectLeaders(DAVE, null, 1).userIds());
    }

    @Test
    void principalWhoseParentHasNoPrincipalGetsNothing() {
        put(TENANT, DAVE, row(DAVE, MAIN_DEPT, 1, 1));
        principals.computeIfAbsent(TENANT, _ -> new HashMap<>()).put(MAIN_DEPT, List.of(DAVE));

        assertTrue(service.getDirectLeaders(DAVE, null, 1).userIds().isEmpty());
    }

    @Test
    void previewTraversesEachLevelOnceAndStopsAtCycle() {
        put(TENANT, ALICE, row(ALICE, MAIN_DEPT, 1, 0, BOB));
        put(TENANT, BOB, row(BOB, MAIN_DEPT, 1, 0, CAROL));
        put(TENANT, CAROL, row(CAROL, MAIN_DEPT, 1, 0, BOB));

        assertEquals(List.of(DirectLeaderResultDTO.found(List.of(BOB)), DirectLeaderResultDTO.found(List.of(CAROL)),
            DirectLeaderResultDTO.none(LeaderState.CYCLE)), service.listDirectLeaderLevels(ALICE, null, 5));
        verify(sysUserDeptService, times(4)).mapLeaderRowsByUserIds(any(), anyCollection());
    }

    @Test
    void walksUpMultipleLevels() {
        put(TENANT, ALICE, row(ALICE, MAIN_DEPT, 1, 0, BOB));
        put(TENANT, BOB, row(BOB, MAIN_DEPT, 1, 0, CAROL));
        put(TENANT, CAROL, row(CAROL, MAIN_DEPT, 1, 0, DAVE));

        assertEquals(List.of(BOB), service.getDirectLeaders(ALICE, null, 1).userIds());
        assertEquals(List.of(CAROL), service.getDirectLeaders(ALICE, null, 2).userIds());
        assertEquals(List.of(DAVE), service.getDirectLeaders(ALICE, null, 3).userIds());
    }

    @Test
    void stopsWithEmptyResultWhenChainIsShorterThanRequested() {
        put(TENANT, ALICE, row(ALICE, MAIN_DEPT, 1, 0, BOB));

        assertTrue(service.getDirectLeaders(ALICE, null, 2).userIds().isEmpty());
    }

    @Test
    void stopsOnCircularChainWithoutError() {
        put(TENANT, ALICE, row(ALICE, MAIN_DEPT, 1, 0, BOB));
        put(TENANT, BOB, row(BOB, MAIN_DEPT, 1, 0, ALICE));

        assertEquals(List.of(BOB), service.getDirectLeaders(ALICE, null, 1).userIds());
        assertTrue(service.getDirectLeaders(ALICE, null, 2).userIds().isEmpty());
        assertTrue(service.getDirectLeaders(ALICE, null, 5).userIds().isEmpty());
    }

    @Test
    void getDirectLeadersTellsFoundTopAndCycleApart() {
        put(TENANT, ALICE, row(ALICE, MAIN_DEPT, 1, 0, BOB));
        put(TENANT, BOB, row(BOB, MAIN_DEPT, 1, 0, CAROL));
        put(TENANT, CAROL, row(CAROL, MAIN_DEPT, 1, 0, BOB));

        assertEquals(DirectLeaderResultDTO.found(List.of(CAROL)), service.getDirectLeaders(ALICE, null, 2));
        // 第 3 级回到已出现过的 BOB，是循环；循环在第 3 级闭合，再往上没有新的上级，按到顶处理
        assertEquals(DirectLeaderResultDTO.none(LeaderState.CYCLE), service.getDirectLeaders(ALICE, null, 3));
        assertEquals(DirectLeaderResultDTO.none(LeaderState.TOP), service.getDirectLeaders(ALICE, null, 4));
        assertTrue(service.getDirectLeaders(ALICE, null, 3).userIds().isEmpty());
    }

    @Test
    void getDirectLeadersReportsTopWhenNobodyIsAbove() {
        put(TENANT, ALICE, row(ALICE, MAIN_DEPT, 1, 0, BOB));

        assertEquals(DirectLeaderResultDTO.found(List.of(BOB)), service.getDirectLeaders(ALICE, null, 1));
        assertEquals(DirectLeaderResultDTO.none(LeaderState.TOP), service.getDirectLeaders(ALICE, null, 2));
        assertEquals(DirectLeaderResultDTO.none(LeaderState.TOP), service.getDirectLeaders(CAROL, null, 1));
    }

    @Test
    void skipsLeaderWhoLeftTheWorkspaceAndFallsBackToPrimaryDept() {
        put(TENANT, ALICE, row(ALICE, BILL_DEPT, 0, 0, BOB), row(ALICE, MAIN_DEPT, 1, 0, CAROL));
        activeMembers.get(TENANT).remove(BOB);

        assertEquals(List.of(CAROL), service.getDirectLeaders(ALICE, BILL_DEPT, 1).userIds());
    }

    @Test
    void skipsAllInvalidLeadersAndFallsBackToPrincipal() {
        put(TENANT, ALICE, row(ALICE, BILL_DEPT, 0, 0, BOB), row(ALICE, MAIN_DEPT, 1, 0, CAROL));
        principals.computeIfAbsent(TENANT, _ -> new HashMap<>()).put(MAIN_DEPT, List.of(DAVE));
        activeMembers.get(TENANT).removeAll(List.of(BOB, CAROL));

        assertEquals(List.of(DAVE), service.getDirectLeaders(ALICE, BILL_DEPT, 1).userIds());
    }

    @Test
    void ignoresInvalidPrincipals() {
        put(TENANT, ALICE, row(ALICE, MAIN_DEPT, 1, 0));
        principals.computeIfAbsent(TENANT, _ -> new HashMap<>()).put(MAIN_DEPT, List.of(DAVE, ERIN));
        activeMembers.get(TENANT).remove(DAVE);

        assertEquals(List.of(ERIN), service.getDirectLeaders(ALICE, null, 1).userIds());
    }

    @Test
    void returnsEmptyWhenNothingIsConfigured() {
        assertTrue(service.getDirectLeaders(ALICE, BILL_DEPT, 1).userIds().isEmpty());
    }

    @Test
    void platformAndTenantReportingLinesAreIndependent() {
        put(TENANT, ALICE, row(ALICE, MAIN_DEPT, 1, 0, BOB));
        put(PLATFORM, ALICE, row(ALICE, MAIN_DEPT, 1, 0, CAROL));
        put(OTHER_TENANT, ALICE, row(ALICE, MAIN_DEPT, 1, 0, DAVE));

        assertEquals(List.of(BOB), service.getDirectLeaders(ALICE, null, 1).userIds());

        WorkspaceTestSupport.enter(null);
        assertEquals(List.of(CAROL), service.getDirectLeaders(ALICE, null, 1).userIds());

        WorkspaceTestSupport.enter(OTHER_TENANT);
        activeMembers.put(OTHER_TENANT, Set.of(ALICE, DAVE));
        assertEquals(List.of(DAVE), service.getDirectLeaders(ALICE, null, 1).userIds());
    }

    @Test
    void leaderWhoIsNotMemberOfThisWorkspaceIsInvalidThere() {
        put(TENANT, ALICE, row(ALICE, MAIN_DEPT, 1, 0, BOB));
        activeMembers.put(PLATFORM, Set.of(ALICE));

        assertEquals(List.of(BOB), service.getDirectLeaders(ALICE, null, 1).userIds());

        // 平台后台里 BOB 不是有效成员，也没有平台汇报关系
        WorkspaceTestSupport.enter(null);
        assertTrue(service.getDirectLeaders(ALICE, null, 1).userIds().isEmpty());
    }

    @Test
    void rejectsNonPositiveLevels() {
        assertThrows(IllegalArgumentException.class, () -> service.getDirectLeaders(ALICE, null, 0));
        assertThrows(IllegalArgumentException.class, () -> service.getDirectLeaders(null, null, 1));
    }

    private void put(Long scope, Long userId, SysUserDeptVO... userRows) {
        rows.computeIfAbsent(scope, _ -> new HashMap<>()).put(userId, new ArrayList<>(List.of(userRows)));
    }

    private static Long scope(Long tenantId) {
        return Objects.requireNonNullElse(tenantId, PLATFORM);
    }

    private static SysUserDeptVO row(Long userId, Long deptId, int primary, int principal, Long... leaderUserIds) {
        return SysUserDeptVO.builder().userId(userId).deptId(deptId).primaryFlag(primary).principalFlag(principal)
            .leaderUserIds(Arrays.stream(leaderUserIds).filter(Objects::nonNull).toList()).build();
    }
}
