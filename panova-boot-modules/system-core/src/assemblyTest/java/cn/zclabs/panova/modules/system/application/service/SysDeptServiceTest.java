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

import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.modules.system.application.assembler.SysDeptAssembler;
import cn.zclabs.panova.modules.system.application.dto.dept.SysDeptUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.dept.SysDeptStatusImpactVO;
import cn.zclabs.panova.modules.system.domain.entity.SysDept;
import cn.zclabs.panova.modules.system.domain.entity.SysOrg;
import cn.zclabs.panova.modules.system.domain.repository.SysDeptRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysOrgRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserDeptRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Collection;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 部门结构变更覆盖状态修改、子树移动、循环引用和跨组织移动拒绝，事务回滚时不清除缓存
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@ExtendWith(MockitoExtension.class)
class SysDeptServiceTest {
    @Mock(answer = Answers.RETURNS_MOCKS)
    private OperationLogRecorder operationLogRecorder;

    @Mock
    private SysDeptAssembler sysDeptAssembler;

    @Mock
    private SysDeptRepository sysDeptRepository;

    @Mock
    private SysOrgRepository sysOrgRepository;

    @Mock
    private SysDeptPositionService sysDeptPositionService;

    @Mock
    private SysUserDeptRepository sysUserDeptRepository;

    @Mock
    private UserContextCache userContextCache;

    @InjectMocks
    private SysDeptService sysDeptService;

    @BeforeEach
    void allowSuccessfulUpdatesByDefault() {
        lenient().when(sysDeptRepository.update(any(SysDept.class))).thenReturn(true);
        lenient().when(sysDeptRepository.updateSubtreePaths(anyCollection())).thenReturn(true);
    }

    @AfterEach
    void clearTx() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.setActualTransactionActive(false);
        }
    }

    @Test
    void orgIdChangeIsRejectedWithoutEvict() {
        SysDept existing = dept(10L, 100L, 1L, "0,1", 1, 2);
        SysDept incoming = dept(10L, 200L, 1L, "0,1", 1, 2);
        incoming.setCode("d10");
        SysDeptUpdateDTO updateDTO = baseUpdate(10L, 200L, 1L, 1, "d10");

        when(sysDeptAssembler.toUpdateEntity(updateDTO)).thenReturn(incoming);
        when(sysDeptRepository.findById(10L)).thenReturn(existing);

        BizException ex = assertThrows(BizException.class, () -> sysDeptService.update(updateDTO));
        assertEquals("system.dept.org.immutable", ex.getMessageKey());
        verify(sysUserDeptRepository, never()).findUserIdsByDeptIds(anyCollection());
        verify(userContextCache, never()).evict(anyCollection(), any());
        verify(sysDeptRepository, never()).update(any());
    }

    @Test
    void crossOrgParentIsRejectedWithoutEvict() {
        SysDept existing = dept(10L, 100L, 1L, "0,1", 1, 2);
        SysDept incoming = dept(10L, 100L, 2L, null, 1, null);
        incoming.setCode("d10");
        SysDeptUpdateDTO updateDTO = baseUpdate(10L, 100L, 2L, 1, "d10");

        when(sysDeptAssembler.toUpdateEntity(updateDTO)).thenReturn(incoming);
        when(sysDeptRepository.findById(10L)).thenReturn(existing);
        when(sysDeptRepository.findSelfAndDescendants(List.of(10L))).thenReturn(List.of(existing));
        when(sysDeptRepository.existsByOrgIdAndCode(100L, "d10", 10L)).thenReturn(false);
        when(sysDeptRepository.findById(2L)).thenReturn(dept(2L, 200L, 0L, "0", 1, 1));

        assertThrows(BizException.class, () -> sysDeptService.update(updateDTO));

        verify(sysUserDeptRepository, never()).findUserIdsByDeptIds(anyCollection());
        verify(userContextCache, never()).evict(anyCollection(), any());
    }

    @Test
    void rejectsSelfAsParent() {
        SysDept existing = dept(10L, 100L, 1L, "0,1", 1, 2);
        SysDept incoming = dept(10L, 100L, 10L, null, 1, null);
        incoming.setCode("d10");
        SysDeptUpdateDTO updateDTO = baseUpdate(10L, 100L, 10L, 1, "d10");

        when(sysDeptAssembler.toUpdateEntity(updateDTO)).thenReturn(incoming);
        when(sysDeptRepository.findById(10L)).thenReturn(existing);
        when(sysDeptRepository.findSelfAndDescendants(List.of(10L))).thenReturn(List.of(existing,
            dept(11L, 100L, 10L, "0,1,10", 1, 3)));

        BizException ex = assertThrows(BizException.class, () -> sysDeptService.update(updateDTO));
        assertEquals("system.dept.parent.self-forbidden", ex.getMessageKey());
        verify(sysDeptRepository, never()).update(any());
    }

    @Test
    void rejectsParentThatIsDescendant() {
        SysDept existing = dept(10L, 100L, 1L, "0,1", 1, 2);
        SysDept incoming = dept(10L, 100L, 11L, null, 1, null);
        incoming.setCode("d10");
        SysDeptUpdateDTO updateDTO = baseUpdate(10L, 100L, 11L, 1, "d10");

        when(sysDeptAssembler.toUpdateEntity(updateDTO)).thenReturn(incoming);
        when(sysDeptRepository.findById(10L)).thenReturn(existing);
        when(sysDeptRepository.findSelfAndDescendants(List.of(10L))).thenReturn(List.of(existing,
            dept(11L, 100L, 10L, "0,1,10", 1, 3)));

        BizException ex = assertThrows(BizException.class, () -> sysDeptService.update(updateDTO));
        assertEquals("system.dept.parent.descendant-forbidden", ex.getMessageKey());
        verify(sysDeptRepository, never()).update(any());
    }

    @Test
    void parentChangeQueriesUsersInTxAndEvictsOnlyAfterCommit() {
        beginActiveTransaction();
        SysDept existing = dept(10L, 100L, 1L, "0,1", 1, 2);
        SysDept child = dept(11L, 100L, 10L, "0,1,10", 1, 3);
        SysDept incoming = dept(10L, 100L, 5L, null, 1, null);
        incoming.setCode("d10");
        SysDeptUpdateDTO updateDTO = baseUpdate(10L, 100L, 5L, 1, "d10");

        when(sysDeptAssembler.toUpdateEntity(updateDTO)).thenReturn(incoming);
        when(sysDeptRepository.findById(10L)).thenReturn(existing);
        when(sysDeptRepository.existsByOrgIdAndCode(100L, "d10", 10L)).thenReturn(false);
        when(sysDeptRepository.findById(5L)).thenReturn(dept(5L, 100L, 1L, "0", 1, 1));
        when(sysDeptRepository.findSelfAndDescendantIds(List.of(10L))).thenReturn(Set.of(10L, 11L));
        when(sysDeptRepository.findSelfAndDescendants(List.of(10L))).thenReturn(List.of(existing, child));
        when(sysUserDeptRepository.findUserIdsByDeptIds(anyCollection())).thenReturn(List.of(42L));

        sysDeptService.update(updateDTO);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<SysDept>> subtreeCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(sysDeptRepository).updateSubtreePaths(subtreeCaptor.capture());
        SysDept rewrittenChild = subtreeCaptor.getValue().iterator().next();
        assertEquals("0,5,10", rewrittenChild.getAncestors());
        assertEquals(3, rewrittenChild.getLevel());

        verify(sysUserDeptRepository).findUserIdsByDeptIds(anyCollection());
        verify(userContextCache, never()).evict(anyCollection(), any());
        verify(sysDeptRepository).findSelfAndDescendants(List.of(10L));
        verify(sysDeptRepository).findSelfAndDescendantIds(List.of(10L));
        fireAfterCommit();
        verify(userContextCache).evict(Set.of(42L), null);
    }

    @Test
    void statusChangeEvictsAfterCommit() {
        beginActiveTransaction();
        SysDept existing = dept(10L, 100L, 1L, "0,1", 1, 2);
        SysDept incoming = dept(10L, 100L, 1L, "0,1", 0, 2);
        incoming.setCode("d10");
        SysDeptUpdateDTO updateDTO = baseUpdate(10L, 100L, 1L, 0, "d10");

        when(sysDeptAssembler.toUpdateEntity(updateDTO)).thenReturn(incoming);
        when(sysDeptRepository.findById(10L)).thenReturn(existing);
        when(sysDeptRepository.existsByOrgIdAndCode(100L, "d10", 10L)).thenReturn(false);
        when(sysDeptRepository.findById(1L)).thenReturn(dept(1L, 100L, 0L, "0", 1, 1));
        when(sysDeptRepository.findSelfAndDescendantIds(List.of(10L))).thenReturn(Set.of(10L));
        when(sysUserDeptRepository.findUserIdsByDeptIds(anyCollection())).thenReturn(List.of(7L));

        sysDeptService.update(updateDTO);
        verify(sysDeptRepository, never()).updateSubtreePaths(any());
        verify(userContextCache, never()).evict(anyCollection(), any());
        fireAfterCommit();
        verify(userContextCache).evict(Set.of(7L), null);
    }

    @Test
    void rootUpdateWithoutParentIdIsNotTreatedAsMove() {
        beginActiveTransaction();
        SysDept existing = dept(10L, 100L, 0L, "0", 1, 1);
        SysDept incoming = dept(10L, 100L, null, null, 1, null);
        incoming.setCode("d10");
        SysDeptUpdateDTO updateDTO = baseUpdate(10L, 100L, null, 1, "d10");

        when(sysDeptAssembler.toUpdateEntity(updateDTO)).thenReturn(incoming);
        when(sysDeptRepository.findById(10L)).thenReturn(existing);
        when(sysDeptRepository.existsByOrgIdAndCode(100L, "d10", 10L)).thenReturn(false);

        sysDeptService.update(updateDTO);
        fireAfterCommit();

        assertEquals(0L, incoming.getParentId());
        verify(sysDeptRepository).update(incoming);
        verify(sysDeptRepository, never()).findSelfAndDescendants(any());
        verify(sysDeptRepository, never()).updateSubtreePaths(any());
        verify(sysUserDeptRepository, never()).findUserIdsByDeptIds(anyCollection());
        verify(userContextCache, never()).evict(anyCollection(), any());
    }

    @Test
    void rollbackDoesNotEvict() {
        beginActiveTransaction();
        SysDept existing = dept(10L, 100L, 1L, "0,1", 1, 2);
        SysDept incoming = dept(10L, 100L, 5L, null, 1, null);
        incoming.setCode("d10");
        SysDeptUpdateDTO updateDTO = baseUpdate(10L, 100L, 5L, 1, "d10");

        when(sysDeptAssembler.toUpdateEntity(updateDTO)).thenReturn(incoming);
        when(sysDeptRepository.findById(10L)).thenReturn(existing);
        when(sysDeptRepository.existsByOrgIdAndCode(100L, "d10", 10L)).thenReturn(false);
        when(sysDeptRepository.findById(5L)).thenReturn(dept(5L, 100L, 1L, "0", 1, 1));
        when(sysDeptRepository.findSelfAndDescendantIds(List.of(10L))).thenReturn(Set.of(10L));
        when(sysDeptRepository.findSelfAndDescendants(List.of(10L))).thenReturn(List.of(existing));
        when(sysUserDeptRepository.findUserIdsByDeptIds(anyCollection())).thenReturn(List.of(42L));

        sysDeptService.update(updateDTO);
        fireRollback();
        verify(userContextCache, never()).evict(anyCollection(), any());
        verify(sysUserDeptRepository, times(1)).findUserIdsByDeptIds(anyCollection());
    }

    @Test
    void rootOptimisticLockConflictStopsBeforeUpdatingDescendants() {
        SysDept existing = dept(10L, 100L, 1L, "0,1", 1, 2);
        SysDept child = dept(11L, 100L, 10L, "0,1,10", 1, 3);
        SysDept incoming = dept(10L, 100L, 5L, null, 1, null);
        incoming.setCode("d10");
        SysDeptUpdateDTO updateDTO = baseUpdate(10L, 100L, 5L, 1, "d10");

        when(sysDeptAssembler.toUpdateEntity(updateDTO)).thenReturn(incoming);
        when(sysDeptRepository.findById(10L)).thenReturn(existing);
        when(sysDeptRepository.existsByOrgIdAndCode(100L, "d10", 10L)).thenReturn(false);
        when(sysDeptRepository.findById(5L)).thenReturn(dept(5L, 100L, 0L, "0", 1, 1));
        when(sysDeptRepository.findSelfAndDescendants(List.of(10L))).thenReturn(List.of(existing, child));
        when(sysDeptRepository.update(any(SysDept.class))).thenReturn(false);

        assertThrows(BizException.class, () -> sysDeptService.update(updateDTO));

        verify(sysDeptRepository, never()).updateSubtreePaths(anyCollection());
        verify(sysUserDeptRepository, never()).findUserIdsByDeptIds(anyCollection());
    }

    @Test
    void descendantOptimisticLockConflictDoesNotRegisterCacheEviction() {
        SysDept existing = dept(10L, 100L, 1L, "0,1", 1, 2);
        SysDept child = dept(11L, 100L, 10L, "0,1,10", 1, 3);
        SysDept incoming = dept(10L, 100L, 5L, null, 1, null);
        incoming.setCode("d10");
        SysDeptUpdateDTO updateDTO = baseUpdate(10L, 100L, 5L, 1, "d10");

        when(sysDeptAssembler.toUpdateEntity(updateDTO)).thenReturn(incoming);
        when(sysDeptRepository.findById(10L)).thenReturn(existing);
        when(sysDeptRepository.existsByOrgIdAndCode(100L, "d10", 10L)).thenReturn(false);
        when(sysDeptRepository.findById(5L)).thenReturn(dept(5L, 100L, 0L, "0", 1, 1));
        when(sysDeptRepository.findSelfAndDescendants(List.of(10L))).thenReturn(List.of(existing, child));
        when(sysDeptRepository.updateSubtreePaths(anyCollection())).thenReturn(false);

        assertThrows(BizException.class, () -> sysDeptService.update(updateDTO));

        verify(sysUserDeptRepository, never()).findUserIdsByDeptIds(anyCollection());
        verify(userContextCache, never()).evict(anyCollection(), any());
    }

    @Test
    void disablingWithEnabledChildDepartmentsIsRejectedUntilConfirmed() {
        SysDeptUpdateDTO updateDTO = stubDisableDeptWithEnabledChildren();

        BizException ex = assertThrows(BizException.class, () -> sysDeptService.update(updateDTO));

        assertEquals("system.dept.disable.enabled-descendants", ex.getMessageKey());
        verify(sysDeptRepository, never()).update(any());
        verify(sysDeptRepository, never()).updateStatus(anyCollection(), any());
    }

    @Test
    void confirmedDisableCascadesToChildDepartments() {
        SysDeptUpdateDTO updateDTO = stubDisableDeptWithEnabledChildren();
        updateDTO.setCascade(true);
        when(sysDeptRepository.existsByOrgIdAndCode(100L, "d10", 10L)).thenReturn(false);

        sysDeptService.update(updateDTO);

        verify(sysDeptRepository).update(any());
        verify(sysDeptRepository).updateStatus(Set.of(11L), CommonStatus.DISABLED);
    }

    @Test
    void enablingWithoutCascadeKeepsDisabledChildDepartments() {
        SysDeptUpdateDTO updateDTO = stubEnableDept(0L);
        when(sysOrgRepository.findById(100L)).thenReturn(enabledOrg());

        sysDeptService.update(updateDTO);

        verify(sysDeptRepository).update(any());
        verify(sysDeptRepository, never()).findDescendantIdsByStatus(any(), any());
    }

    @Test
    void cascadeEnableAlsoEnablesDisabledChildDepartments() {
        SysDeptUpdateDTO updateDTO = stubEnableDept(0L);
        updateDTO.setCascade(true);
        when(sysOrgRepository.findById(100L)).thenReturn(enabledOrg());
        when(sysDeptRepository.findDescendantIdsByStatus(10L, CommonStatus.DISABLED)).thenReturn(Set.of(11L, 12L));

        sysDeptService.update(updateDTO);

        verify(sysDeptRepository).update(any());
        verify(sysDeptRepository).updateStatus(Set.of(11L, 12L), CommonStatus.ENABLED);
    }

    @Test
    void enablingUnderDisabledOrgIsRejected() {
        SysDeptUpdateDTO updateDTO = stubEnableDept(0L);
        SysOrg org = new SysOrg();
        org.setStatus(0);
        when(sysOrgRepository.findById(100L)).thenReturn(org);

        BizException ex = assertThrows(BizException.class, () -> sysDeptService.update(updateDTO));

        assertEquals("system.dept.org.disabled", ex.getMessageKey());
        verify(sysDeptRepository, never()).update(any());
    }

    @Test
    void enablingUnderDisabledParentDeptIsRejected() {
        SysDeptUpdateDTO updateDTO = stubEnableDept(1L);
        when(sysDeptRepository.findById(1L)).thenReturn(dept(1L, 100L, 0L, "0", 0, 1));

        BizException ex = assertThrows(BizException.class, () -> sysDeptService.update(updateDTO));

        assertEquals("system.dept.parent.disabled", ex.getMessageKey());
        verify(sysDeptRepository, never()).update(any());
    }

    @Test
    void statusImpactCountsChildDepartmentsThatDifferFromTarget() {
        when(sysDeptRepository.findDescendantIdsByStatus(10L, CommonStatus.ENABLED)).thenReturn(Set.of(11L, 12L));
        when(sysDeptRepository.findDescendantIdsByStatus(10L, CommonStatus.DISABLED)).thenReturn(Set.of(13L));

        assertEquals(new SysDeptStatusImpactVO(2), sysDeptService.getStatusImpact(10L, CommonStatus.DISABLED));
        assertEquals(new SysDeptStatusImpactVO(1), sysDeptService.getStatusImpact(10L, CommonStatus.ENABLED));
    }

    /**
     * 顶级部门 10 从启用改为停用，下级部门 11 仍启用
     *
     * @return {@link SysDeptUpdateDTO} 未确认一并停用的更新请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private SysDeptUpdateDTO stubDisableDeptWithEnabledChildren() {
        SysDept existing = dept(10L, 100L, 0L, "0", 1, 1);
        SysDept incoming = dept(10L, 100L, 0L, "0", 0, 1);
        incoming.setCode("d10");
        SysDeptUpdateDTO updateDTO = baseUpdate(10L, 100L, 0L, 0, "d10");

        when(sysDeptAssembler.toUpdateEntity(updateDTO)).thenReturn(incoming);
        when(sysDeptRepository.findById(10L)).thenReturn(existing);
        when(sysDeptRepository.findSelfAndDescendantIds(List.of(10L))).thenReturn(Set.of(10L, 11L));
        when(sysDeptRepository.findDescendantIdsByStatus(10L, CommonStatus.ENABLED)).thenReturn(Set.of(11L));
        return updateDTO;
    }

    /**
     * 构造已启用的组织 100
     *
     * @return {@link SysOrg} 启用的组织
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private static SysOrg enabledOrg() {
        SysOrg org = new SysOrg();
        org.setId(100L);
        org.setStatus(1);
        return org;
    }

    /**
     * 部门 10 从停用改为启用，上级部门和所属组织的状态由各用例自行准备
     *
     * @param parentId 上级部门 ID，0 表示顶级部门
     * @return {@link SysDeptUpdateDTO} 启用部门的更新请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private SysDeptUpdateDTO stubEnableDept(Long parentId) {
        SysDept existing = dept(10L, 100L, parentId, "0", 0, 1);
        SysDept incoming = dept(10L, 100L, parentId, "0", 1, 1);
        incoming.setCode("d10");
        SysDeptUpdateDTO updateDTO = baseUpdate(10L, 100L, parentId, 1, "d10");

        when(sysDeptAssembler.toUpdateEntity(updateDTO)).thenReturn(incoming);
        when(sysDeptRepository.findById(10L)).thenReturn(existing);
        when(sysDeptRepository.findSelfAndDescendantIds(List.of(10L))).thenReturn(Set.of(10L));
        when(sysDeptRepository.existsByOrgIdAndCode(100L, "d10", 10L)).thenReturn(false);
        return updateDTO;
    }

    private static void beginActiveTransaction() {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();
    }

    private static void fireAfterCommit() {
        for (TransactionSynchronization sync : List.copyOf(TransactionSynchronizationManager.getSynchronizations())) {
            sync.afterCommit();
        }
    }

    private static void fireRollback() {
        for (TransactionSynchronization sync : List.copyOf(TransactionSynchronizationManager.getSynchronizations())) {
            sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
        }
    }

    private static SysDeptUpdateDTO baseUpdate(Long id, Long orgId, Long parentId, Integer status, String code) {
        SysDeptUpdateDTO updateDTO = new SysDeptUpdateDTO();
        updateDTO.setId(id);
        updateDTO.setOrgId(orgId);
        updateDTO.setParentId(parentId);
        updateDTO.setStatus(status);
        updateDTO.setCode(code);
        return updateDTO;
    }

    private static SysDept dept(Long id, Long orgId, Long parentId, String ancestors, Integer status, Integer level) {
        SysDept dept = new SysDept();
        dept.setId(id);
        dept.setOrgId(orgId);
        dept.setParentId(parentId);
        dept.setAncestors(ancestors);
        dept.setStatus(status);
        dept.setLevel(level);
        return dept;
    }
}
