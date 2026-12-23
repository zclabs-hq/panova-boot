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
import cn.zclabs.panova.common.enums.ReceiverRuleType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.tree.FlatTreeBuilder;
import cn.zclabs.panova.modules.system.api.org.dto.DeptOptionDTO;
import cn.zclabs.panova.modules.system.api.org.dto.MemberOptionDTO;
import cn.zclabs.panova.modules.system.application.assembler.SysUserAssembler;
import cn.zclabs.panova.modules.system.application.dto.dept.SysDeptQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.dept.SysDeptVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserContextVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserVO;
import cn.zclabs.panova.modules.system.controller.vo.user.dept.SysUserDeptVO;
import cn.zclabs.panova.modules.system.domain.entity.SysUserPosition;
import cn.zclabs.panova.modules.system.domain.repository.SysDeptRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysOrgRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysPositionRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserDeptRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserPositionRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 验证组织归属入口：选人和部门选项、姓名和主岗位名称、规则引用对象的名称以及组织部门校验
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-06
 */
@ExtendWith(MockitoExtension.class)
class SysOrgAffiliationApiServiceTest {

    /** 租户工作区 */
    private static final Long TENANT = 7L;
    /** 部门 */
    private static final Long DEPT = 100L;
    /** 主部门 */
    private static final Long PRIMARY_DEPT = 200L;

    @Mock
    private SysOrgRepository sysOrgRepository;
    @Mock
    private SysDeptRepository sysDeptRepository;
    @Mock
    private SysRoleRepository sysRoleRepository;
    @Mock
    private SysPositionRepository sysPositionRepository;
    @Mock
    private SysUserRepository sysUserRepository;
    @Mock
    private SysUserDeptRepository sysUserDeptRepository;
    @Mock
    private SysUserPositionRepository sysUserPositionRepository;

    /** 被测入口 */
    private SysOrgAffiliationApiService service;

    @BeforeEach
    void setUp() {
        WorkspaceTestSupport.enter(TENANT);
        service = new SysOrgAffiliationApiService(sysDeptRepository, sysOrgRepository, sysPositionRepository,
            sysRoleRepository, sysUserDeptRepository, sysUserPositionRepository, sysUserRepository,
            Mappers.getMapper(SysUserAssembler.class));
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void memberOptionsAreSearchedInTheQueryAndCarryThePrimaryDept() {
        SysUserContextVO.LeaderCandidate member = new SysUserContextVO.LeaderCandidate();
        member.setId(1L);
        member.setName("张三");
        member.setAccount("zhangsan");
        when(sysUserRepository.findMatchingWorkspaceMembers(TENANT, "张", List.of(2L), 5)).thenReturn(List.of(member));
        when(sysUserDeptRepository.findPrimaryRowsByUserIds(TENANT, List.of(1L)))
            .thenReturn(List.of(primaryRow()));

        assertEquals(List.of(new MemberOptionDTO(1L, "张三", "zhangsan", "销售部")),
            service.listMemberOptions("张", List.of(2L), 5));
    }

    @Test
    void memberOptionsWithoutRoomOrMatchesSkipTheDeptLookup() {
        assertEquals(List.of(), service.listMemberOptions("张", List.of(), 0));
        verify(sysUserRepository, never()).findMatchingWorkspaceMembers(any(), anyString(), anyCollection(), anyInt());

        when(sysUserRepository.findMatchingWorkspaceMembers(TENANT, "无", List.of(), 5)).thenReturn(List.of());
        assertEquals(List.of(), service.listMemberOptions("无", List.of(), 5));
        verifyNoInteractions(sysUserDeptRepository);
    }

    @Test
    void deptOptionsAreEnabledDepartmentsAndOrphansHangUnderTheRoot() {
        // 部门 300 的上级 999 已停用，不在列表中，因此作为顶级节点返回
        when(sysDeptRepository.findList(any(SysDeptQueryDTO.class))).thenReturn(List.of(
            dept(DEPT, FlatTreeBuilder.ROOT_PARENT_ID, "总部"),
            dept(PRIMARY_DEPT, DEPT, "销售部"),
            dept(300L, 999L, "华东区")));

        assertEquals(List.of(
            new DeptOptionDTO(DEPT, FlatTreeBuilder.ROOT_PARENT_ID, "总部"),
            new DeptOptionDTO(PRIMARY_DEPT, DEPT, "销售部"),
            new DeptOptionDTO(300L, FlatTreeBuilder.ROOT_PARENT_ID, "华东区")), service.listDeptOptions());
    }

    @Test
    void displayNamesFallBackToNicknameThenAccountAndIgnoreNullIds() {
        when(sysUserRepository.findVOMapByIds(List.of(1L, 2L, 3L))).thenReturn(Map.of(
            1L, user(1L, "张三", "san", "zhangsan"),
            2L, user(2L, " ", "小李", "lisi"),
            3L, user(3L, null, null, "wangwu")));

        Map<Long, String> names = service.mapDisplayNames(Arrays.asList(1L, null, 2L, 3L, 1L));

        assertEquals(Map.of(1L, "张三", 2L, "小李", 3L, "wangwu"), names);
    }

    @Test
    void displayNamesOfEmptyInputDoNotQuery() {
        assertEquals(Map.of(), service.mapDisplayNames(List.of()));
        assertEquals(Map.of(), service.mapDisplayNames(Collections.singletonList(null)));
        verify(sysUserRepository, never()).findVOMapByIds(anyCollection());
    }

    @Test
    void primaryPositionPrefersThePrimaryDept() {
        // 用户 1 在主部门 200 和部门 100 各有主岗位，取主部门的；用户 2 没有主部门，取部门 ID 最小的；用户 3 的岗位已删除
        when(sysUserDeptRepository.findPrimaryRowsByUserIds(any(), eq(List.of(1L, 2L, 3L))))
            .thenReturn(List.of(primaryRow()));
        when(sysUserPositionRepository.findPrimaryByUserIds(any(), eq(List.of(1L, 2L, 3L)))).thenReturn(List.of(
            SysUserPosition.of(1L, 31L, DEPT, 1),
            SysUserPosition.of(1L, 32L, PRIMARY_DEPT, 1),
            SysUserPosition.of(2L, 33L, DEPT, 1),
            SysUserPosition.of(2L, 34L, PRIMARY_DEPT, 1),
            SysUserPosition.of(3L, 35L, DEPT, 1)));
        when(sysPositionRepository.findNameMapByIds(any(), eq(Set.of(32L, 33L, 35L))))
            .thenReturn(Map.of(32L, "销售主管", 33L, "财务专员"));

        assertEquals(Map.of(1L, "销售主管", 2L, "财务专员"),
            service.mapPrimaryPositionNames(Arrays.asList(1L, null, 2L, 3L, 1L)));
    }

    @Test
    void primaryPositionOfEmptyInputDoesNotQuery() {
        assertEquals(Map.of(), service.mapPrimaryPositionNames(Collections.singletonList(null)));
        verify(sysUserPositionRepository, never()).findPrimaryByUserIds(any(), anyCollection());
    }

    @Test
    void referenceNamesFollowTheRuleTypeInTheCurrentWorkspace() {
        when(sysRoleRepository.findNameMapByIds(TENANT, List.of(10L))).thenReturn(Map.of(10L, "财务"));
        when(sysDeptRepository.findNameMapByIds(TENANT, List.of(DEPT))).thenReturn(Map.of(DEPT, "总部"));

        assertEquals(Map.of(10L, "财务"), service.mapReferenceNames(ReceiverRuleType.ROLE, List.of(10L)));
        assertEquals(Map.of(DEPT, "总部"), service.mapReferenceNames(ReceiverRuleType.DEPT, List.of(DEPT)));
        // 用户这类不按名称引用的规则和空输入不查询
        assertEquals(Map.of(), service.mapReferenceNames(ReceiverRuleType.USER, List.of(1L)));
        assertEquals(Map.of(), service.mapReferenceNames(ReceiverRuleType.ORG, List.of()));
        verifyNoInteractions(sysOrgRepository);
    }

    @Test
    void deptMustBeAnEnabledDeptOfTheEnabledOrg() {
        when(sysOrgRepository.countEnabledByIds(List.of(1L))).thenReturn(1);
        when(sysDeptRepository.existsEnabledByIdAndOrgId(DEPT, 1L)).thenReturn(true);
        when(sysDeptRepository.existsEnabledByIdAndOrgId(PRIMARY_DEPT, 1L)).thenReturn(false);

        assertDoesNotThrow(() -> service.assertDeptInOrg(1L, DEPT));
        assertEquals("system.dept.enabled.required",
            assertThrows(BizException.class, () -> service.assertDeptInOrg(1L, PRIMARY_DEPT)).getMessageKey());
        assertEquals("system.org.enabled.required",
            assertThrows(BizException.class, () -> service.assertDeptInOrg(null, DEPT)).getMessageKey());
    }

    private static SysUserVO user(Long id, String realName, String nickname, String account) {
        return SysUserVO.builder().id(id).realName(realName).nickname(nickname).account(account).build();
    }

    private static SysDeptVO dept(Long id, Long parentId, String name) {
        return SysDeptVO.builder().id(id).parentId(parentId).name(name).build();
    }

    private static SysUserDeptVO primaryRow() {
        SysUserDeptVO row = new SysUserDeptVO();
        row.setUserId(1L);
        row.setDeptId(PRIMARY_DEPT);
        row.setDeptName("销售部");
        row.setPrimaryFlag(1);
        return row;
    }
}
