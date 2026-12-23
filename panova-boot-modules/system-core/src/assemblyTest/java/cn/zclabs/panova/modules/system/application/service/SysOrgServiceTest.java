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
import cn.zclabs.panova.modules.system.application.assembler.SysOrgAssembler;
import cn.zclabs.panova.modules.system.application.dto.org.SysOrgCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.org.SysOrgUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.org.SysOrgStatusImpactVO;
import cn.zclabs.panova.modules.system.domain.entity.SysOrg;
import cn.zclabs.panova.modules.system.api.enums.OrgType;
import cn.zclabs.panova.modules.system.domain.repository.SysDeptRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysOrgRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserOrgRepository;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 组织结构变更覆盖状态修改、子树移动和循环引用拒绝，事务回滚时不清除缓存
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@ExtendWith(MockitoExtension.class)
class SysOrgServiceTest {
    @Mock(answer = Answers.RETURNS_MOCKS)
    private OperationLogRecorder operationLogRecorder;

    @Mock
    private SysOrgAssembler sysOrgAssembler;

    @Mock
    private SysOrgRepository sysOrgRepository;

    @Mock
    private SysDeptRepository sysDeptRepository;

    @Mock
    private SysDeptService sysDeptService;

    @Mock
    private SysUserOrgRepository sysUserOrgRepository;

    @Mock
    private UserContextCache userContextCache;

    @InjectMocks
    private SysOrgService sysOrgService;

    @BeforeEach
    void allowSuccessfulUpdatesByDefault() {
        lenient().when(sysOrgRepository.update(any(SysOrg.class))).thenReturn(true);
        lenient().when(sysOrgRepository.updateSubtreePaths(anyCollection())).thenReturn(true);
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
    void parentChangeQueriesUsersInTxAndEvictsOnlyAfterCommit() {
        beginActiveTransaction();
        SysOrg existing = org(10L, 1L, "0,1", 1, 2, OrgType.SUBSIDIARY.getCode());
        SysOrg child = org(11L, 10L, "0,1,10", 1, 3, OrgType.BRANCH.getCode());
        SysOrg incoming = org(10L, 5L, null, 1, null, OrgType.SUBSIDIARY.getCode());
        incoming.setCode("o10");
        SysOrgUpdateDTO dto = updateDto(10L, 5L, 1, "o10", OrgType.SUBSIDIARY.getCode());

        when(sysOrgAssembler.toUpdateEntity(dto)).thenReturn(incoming);
        when(sysOrgRepository.findById(10L)).thenReturn(existing);
        when(sysOrgRepository.existsByCode("o10", 10L)).thenReturn(false);
        when(sysOrgRepository.findById(5L)).thenReturn(org(5L, 0L, "0", 1, 1, OrgType.GROUP.getCode()));
        when(sysOrgRepository.findSelfAndDescendantIds(List.of(10L))).thenReturn(Set.of(10L, 11L));
        when(sysOrgRepository.findSelfAndDescendants(List.of(10L))).thenReturn(List.of(existing, child));
        when(sysUserOrgRepository.findUserIdsByOrgIds(anyCollection())).thenReturn(List.of(42L));

        sysOrgService.update(dto);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<SysOrg>> subtreeCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(sysOrgRepository).updateSubtreePaths(subtreeCaptor.capture());
        SysOrg rewrittenChild = subtreeCaptor.getValue().iterator().next();
        assertEquals("0,5,10", rewrittenChild.getAncestors());
        assertEquals(3, rewrittenChild.getLevel());

        verify(sysUserOrgRepository).findUserIdsByOrgIds(anyCollection());
        verify(userContextCache, never()).evict(anyCollection(), any());
        verify(sysOrgRepository).findSelfAndDescendants(List.of(10L));
        verify(sysOrgRepository).findSelfAndDescendantIds(List.of(10L));
        fireAfterCommit();
        verify(userContextCache).evict(Set.of(42L), null);
    }

    @Test
    void rejectsSelfAsParent() {
        SysOrg existing = org(10L, 1L, "0,1", 1, 2, OrgType.SUBSIDIARY.getCode());
        SysOrg incoming = org(10L, 10L, null, 1, null, OrgType.SUBSIDIARY.getCode());
        incoming.setCode("o10");
        SysOrgUpdateDTO dto = updateDto(10L, 10L, 1, "o10", OrgType.SUBSIDIARY.getCode());

        when(sysOrgAssembler.toUpdateEntity(dto)).thenReturn(incoming);
        when(sysOrgRepository.findById(10L)).thenReturn(existing);
        when(sysOrgRepository.findSelfAndDescendants(List.of(10L))).thenReturn(List.of(existing,
            org(11L, 10L, "0,1,10", 1, 3, OrgType.BRANCH.getCode())));

        BizException ex = assertThrows(BizException.class, () -> sysOrgService.update(dto));
        assertEquals("system.org.parent.self-forbidden", ex.getMessageKey());
        verify(sysOrgRepository, never()).update(any());
        verify(userContextCache, never()).evict(anyCollection(), any());
    }

    @Test
    void rejectsParentThatIsDescendant() {
        SysOrg existing = org(10L, 1L, "0,1", 1, 2, OrgType.SUBSIDIARY.getCode());
        SysOrg incoming = org(10L, 11L, null, 1, null, OrgType.SUBSIDIARY.getCode());
        incoming.setCode("o10");
        SysOrgUpdateDTO dto = updateDto(10L, 11L, 1, "o10", OrgType.SUBSIDIARY.getCode());

        when(sysOrgAssembler.toUpdateEntity(dto)).thenReturn(incoming);
        when(sysOrgRepository.findById(10L)).thenReturn(existing);
        when(sysOrgRepository.findSelfAndDescendants(List.of(10L))).thenReturn(List.of(existing,
            org(11L, 10L, "0,1,10", 1, 3, OrgType.BRANCH.getCode())));

        BizException ex = assertThrows(BizException.class, () -> sysOrgService.update(dto));
        assertEquals("system.org.parent.descendant-forbidden", ex.getMessageKey());
        verify(sysOrgRepository, never()).update(any());
        verify(userContextCache, never()).evict(anyCollection(), any());
    }

    @Test
    void statusChangeEvictsAfterCommit() {
        beginActiveTransaction();
        SysOrg existing = org(10L, 1L, "0,1", 1, 2, OrgType.SUBSIDIARY.getCode());
        SysOrg incoming = org(10L, 1L, "0,1", 0, 2, OrgType.SUBSIDIARY.getCode());
        incoming.setCode("o10");
        SysOrgUpdateDTO dto = updateDto(10L, 1L, 0, "o10", OrgType.SUBSIDIARY.getCode());

        when(sysOrgAssembler.toUpdateEntity(dto)).thenReturn(incoming);
        when(sysOrgRepository.findById(10L)).thenReturn(existing);
        when(sysOrgRepository.existsByCode("o10", 10L)).thenReturn(false);
        when(sysOrgRepository.findById(1L)).thenReturn(org(1L, 0L, "0", 1, 1, OrgType.GROUP.getCode()));
        when(sysOrgRepository.findSelfAndDescendantIds(List.of(10L))).thenReturn(Set.of(10L));
        when(sysUserOrgRepository.findUserIdsByOrgIds(anyCollection())).thenReturn(List.of(7L));

        sysOrgService.update(dto);
        verify(sysOrgRepository, never()).updateSubtreePaths(any());
        verify(userContextCache, never()).evict(anyCollection(), any());
        fireAfterCommit();
        verify(userContextCache).evict(Set.of(7L), null);
    }

    @Test
    void rootUpdateWithoutParentIdIsNotTreatedAsMove() {
        beginActiveTransaction();
        SysOrg existing = org(1L, 0L, "0", 1, 1, OrgType.GROUP.getCode());
        SysOrg incoming = org(1L, null, null, 1, null, OrgType.GROUP.getCode());
        incoming.setCode("o1");
        SysOrgUpdateDTO dto = updateDto(1L, null, 1, "o1", OrgType.GROUP.getCode());

        when(sysOrgAssembler.toUpdateEntity(dto)).thenReturn(incoming);
        when(sysOrgRepository.findById(1L)).thenReturn(existing);
        when(sysOrgRepository.existsByCode("o1", 1L)).thenReturn(false);

        sysOrgService.update(dto);
        fireAfterCommit();

        assertEquals(0L, incoming.getParentId());
        verify(sysOrgRepository).update(incoming);
        verify(sysOrgRepository, never()).findSelfAndDescendants(any());
        verify(sysOrgRepository, never()).updateSubtreePaths(any());
        verify(sysUserOrgRepository, never()).findUserIdsByOrgIds(anyCollection());
        verify(userContextCache, never()).evict(anyCollection(), any());
    }

    @Test
    void rollbackDoesNotEvict() {
        beginActiveTransaction();
        SysOrg existing = org(10L, 1L, "0,1", 1, 2, OrgType.SUBSIDIARY.getCode());
        SysOrg incoming = org(10L, 5L, null, 1, null, OrgType.SUBSIDIARY.getCode());
        incoming.setCode("o10");
        SysOrgUpdateDTO dto = updateDto(10L, 5L, 1, "o10", OrgType.SUBSIDIARY.getCode());

        when(sysOrgAssembler.toUpdateEntity(dto)).thenReturn(incoming);
        when(sysOrgRepository.findById(10L)).thenReturn(existing);
        when(sysOrgRepository.existsByCode("o10", 10L)).thenReturn(false);
        when(sysOrgRepository.findById(5L)).thenReturn(org(5L, 0L, "0", 1, 1, OrgType.GROUP.getCode()));
        when(sysOrgRepository.findSelfAndDescendantIds(List.of(10L))).thenReturn(Set.of(10L));
        when(sysOrgRepository.findSelfAndDescendants(List.of(10L))).thenReturn(List.of(existing));
        when(sysUserOrgRepository.findUserIdsByOrgIds(anyCollection())).thenReturn(List.of(42L));

        sysOrgService.update(dto);
        fireRollback();
        verify(userContextCache, never()).evict(anyCollection(), any());
    }

    @Test
    void rootOptimisticLockConflictStopsBeforeUpdatingDescendants() {
        SysOrg existing = org(10L, 1L, "0,1", 1, 2, OrgType.SUBSIDIARY.getCode());
        SysOrg child = org(11L, 10L, "0,1,10", 1, 3, OrgType.BRANCH.getCode());
        SysOrg incoming = org(10L, 5L, null, 1, null, OrgType.SUBSIDIARY.getCode());
        incoming.setCode("o10");
        SysOrgUpdateDTO dto = updateDto(10L, 5L, 1, "o10", OrgType.SUBSIDIARY.getCode());

        when(sysOrgAssembler.toUpdateEntity(dto)).thenReturn(incoming);
        when(sysOrgRepository.findById(10L)).thenReturn(existing);
        when(sysOrgRepository.existsByCode("o10", 10L)).thenReturn(false);
        when(sysOrgRepository.findById(5L)).thenReturn(org(5L, 0L, "0", 1, 1, OrgType.GROUP.getCode()));
        when(sysOrgRepository.findSelfAndDescendants(List.of(10L))).thenReturn(List.of(existing, child));
        when(sysOrgRepository.update(any(SysOrg.class))).thenReturn(false);

        assertThrows(BizException.class, () -> sysOrgService.update(dto));

        verify(sysOrgRepository, never()).updateSubtreePaths(anyCollection());
        verify(sysUserOrgRepository, never()).findUserIdsByOrgIds(anyCollection());
    }

    @Test
    void descendantOptimisticLockConflictDoesNotRegisterCacheEviction() {
        SysOrg existing = org(10L, 1L, "0,1", 1, 2, OrgType.SUBSIDIARY.getCode());
        SysOrg child = org(11L, 10L, "0,1,10", 1, 3, OrgType.BRANCH.getCode());
        SysOrg incoming = org(10L, 5L, null, 1, null, OrgType.SUBSIDIARY.getCode());
        incoming.setCode("o10");
        SysOrgUpdateDTO dto = updateDto(10L, 5L, 1, "o10", OrgType.SUBSIDIARY.getCode());

        when(sysOrgAssembler.toUpdateEntity(dto)).thenReturn(incoming);
        when(sysOrgRepository.findById(10L)).thenReturn(existing);
        when(sysOrgRepository.existsByCode("o10", 10L)).thenReturn(false);
        when(sysOrgRepository.findById(5L)).thenReturn(org(5L, 0L, "0", 1, 1, OrgType.GROUP.getCode()));
        when(sysOrgRepository.findSelfAndDescendants(List.of(10L))).thenReturn(List.of(existing, child));
        when(sysOrgRepository.updateSubtreePaths(anyCollection())).thenReturn(false);

        assertThrows(BizException.class, () -> sysOrgService.update(dto));

        verify(sysUserOrgRepository, never()).findUserIdsByOrgIds(anyCollection());
        verify(userContextCache, never()).evict(anyCollection(), any());
    }

    @Test
    void disablingWithEnabledDescendantsIsRejectedUntilConfirmed() {
        SysOrgUpdateDTO dto = stubDisableOrgWithEnabledDescendants();

        BizException ex = assertThrows(BizException.class, () -> sysOrgService.update(dto));

        assertEquals("system.org.disable.enabled-descendants", ex.getMessageKey());
        verify(sysOrgRepository, never()).update(any(SysOrg.class));
        verify(sysOrgRepository, never()).updateStatus(anyCollection(), any());
        verify(sysDeptService, never()).updateStatus(anyCollection(), any());
    }

    @Test
    void confirmedDisableCascadesToChildOrganizationsAndTheirDepartments() {
        SysOrgUpdateDTO dto = stubDisableOrgWithEnabledDescendants();
        dto.setCascade(true);
        when(sysOrgRepository.existsByCode("o10", 10L)).thenReturn(false);
        when(sysOrgRepository.findById(1L)).thenReturn(org(1L, 0L, "0", 1, 1, OrgType.GROUP.getCode()));

        sysOrgService.update(dto);

        verify(sysOrgRepository).update(any(SysOrg.class));
        verify(sysOrgRepository).updateStatus(Set.of(11L), CommonStatus.DISABLED);
        verify(sysDeptService).updateStatus(Set.of(21L), CommonStatus.DISABLED);
    }

    @Test
    void enablingWithoutCascadeKeepsDisabledDescendants() {
        SysOrgUpdateDTO dto = stubEnableOrg();

        sysOrgService.update(dto);

        verify(sysOrgRepository).update(any(SysOrg.class));
        verify(sysOrgRepository, never()).findDescendantIdsByStatus(any(), any());
        verify(sysDeptRepository, never()).findIdsByOrgIds(anyCollection(), any());
    }

    @Test
    void cascadeEnableAlsoEnablesDisabledChildOrganizationsAndTheirDepartments() {
        SysOrgUpdateDTO dto = stubEnableOrg();
        dto.setCascade(true);
        when(sysOrgRepository.findDescendantIdsByStatus(10L, CommonStatus.DISABLED)).thenReturn(Set.of(11L));
        when(sysDeptRepository.findIdsByOrgIds(Set.of(10L, 11L), CommonStatus.DISABLED)).thenReturn(Set.of(21L));

        sysOrgService.update(dto);

        verify(sysOrgRepository).update(any(SysOrg.class));
        verify(sysOrgRepository).updateStatus(Set.of(11L), CommonStatus.ENABLED);
        verify(sysDeptService).updateStatus(Set.of(21L), CommonStatus.ENABLED);
    }

    @Test
    void enablingUnderDisabledParentIsRejected() {
        SysOrg existing = org(10L, 1L, "0,1", 0, 2, OrgType.SUBSIDIARY.getCode());
        SysOrg incoming = org(10L, 1L, "0,1", 1, 2, OrgType.SUBSIDIARY.getCode());
        incoming.setCode("o10");
        SysOrgUpdateDTO dto = updateDto(10L, 1L, 1, "o10", OrgType.SUBSIDIARY.getCode());

        when(sysOrgAssembler.toUpdateEntity(dto)).thenReturn(incoming);
        when(sysOrgRepository.findById(10L)).thenReturn(existing);
        when(sysOrgRepository.findSelfAndDescendantIds(List.of(10L))).thenReturn(Set.of(10L));
        when(sysOrgRepository.existsByCode("o10", 10L)).thenReturn(false);
        when(sysOrgRepository.findById(1L)).thenReturn(org(1L, 0L, "0", 0, 1, OrgType.GROUP.getCode()));

        BizException ex = assertThrows(BizException.class, () -> sysOrgService.update(dto));

        assertEquals("system.org.parent.disabled", ex.getMessageKey());
        verify(sysOrgRepository, never()).update(any(SysOrg.class));
    }

    @Test
    void creatingEnabledOrgUnderDisabledParentIsRejected() {
        SysOrgCreateDTO dto = new SysOrgCreateDTO();
        SysOrg incoming = org(null, 1L, null, 1, null, OrgType.SUBSIDIARY.getCode());
        incoming.setCode("o20");

        when(sysOrgAssembler.toCreateEntity(dto)).thenReturn(incoming);
        when(sysOrgRepository.existsByCode("o20", null)).thenReturn(false);
        when(sysOrgRepository.findById(1L)).thenReturn(org(1L, 0L, "0", 0, 1, OrgType.GROUP.getCode()));

        BizException ex = assertThrows(BizException.class, () -> sysOrgService.create(dto));

        assertEquals("system.org.parent.disabled", ex.getMessageKey());
        verify(sysOrgRepository, never()).save(any(SysOrg.class));
    }

    @Test
    void statusImpactCountsDescendantsThatDifferFromTarget() {
        when(sysOrgRepository.findSelfAndDescendantIds(List.of(10L))).thenReturn(Set.of(10L, 11L, 12L));
        when(sysOrgRepository.findDescendantIdsByStatus(10L, CommonStatus.ENABLED)).thenReturn(Set.of(11L));
        when(sysDeptRepository.findIdsByOrgIds(Set.of(10L, 11L, 12L), CommonStatus.ENABLED))
            .thenReturn(Set.of(21L, 22L));
        when(sysOrgRepository.findDescendantIdsByStatus(10L, CommonStatus.DISABLED)).thenReturn(Set.of(12L));
        when(sysDeptRepository.findIdsByOrgIds(Set.of(10L, 11L, 12L), CommonStatus.DISABLED)).thenReturn(Set.of());

        assertEquals(new SysOrgStatusImpactVO(1, 2), sysOrgService.getStatusImpact(10L, CommonStatus.DISABLED));
        assertEquals(new SysOrgStatusImpactVO(1, 0), sysOrgService.getStatusImpact(10L, CommonStatus.ENABLED));
    }

    /**
     * 组织 10 从启用改为停用，下级组织 11 和部门 21 仍启用
     *
     * @return {@link SysOrgUpdateDTO} 未确认一并停用的更新请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private SysOrgUpdateDTO stubDisableOrgWithEnabledDescendants() {
        SysOrg existing = org(10L, 1L, "0,1", 1, 2, OrgType.SUBSIDIARY.getCode());
        SysOrg incoming = org(10L, 1L, "0,1", 0, 2, OrgType.SUBSIDIARY.getCode());
        incoming.setCode("o10");
        SysOrgUpdateDTO dto = updateDto(10L, 1L, 0, "o10", OrgType.SUBSIDIARY.getCode());

        when(sysOrgAssembler.toUpdateEntity(dto)).thenReturn(incoming);
        when(sysOrgRepository.findById(10L)).thenReturn(existing);
        when(sysOrgRepository.findSelfAndDescendantIds(List.of(10L))).thenReturn(Set.of(10L, 11L));
        when(sysOrgRepository.findDescendantIdsByStatus(10L, CommonStatus.ENABLED)).thenReturn(Set.of(11L));
        when(sysDeptRepository.findIdsByOrgIds(Set.of(10L, 11L), CommonStatus.ENABLED)).thenReturn(Set.of(21L));
        return dto;
    }

    /**
     * 组织 10 从停用改为启用，上级组织 1 已启用，下级组织 11 仍停用
     *
     * @return {@link SysOrgUpdateDTO} 未要求一并启用的更新请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private SysOrgUpdateDTO stubEnableOrg() {
        SysOrg existing = org(10L, 1L, "0,1", 0, 2, OrgType.SUBSIDIARY.getCode());
        SysOrg incoming = org(10L, 1L, "0,1", 1, 2, OrgType.SUBSIDIARY.getCode());
        incoming.setCode("o10");
        SysOrgUpdateDTO dto = updateDto(10L, 1L, 1, "o10", OrgType.SUBSIDIARY.getCode());

        when(sysOrgAssembler.toUpdateEntity(dto)).thenReturn(incoming);
        when(sysOrgRepository.findById(10L)).thenReturn(existing);
        when(sysOrgRepository.findSelfAndDescendantIds(List.of(10L))).thenReturn(Set.of(10L, 11L));
        when(sysOrgRepository.existsByCode("o10", 10L)).thenReturn(false);
        when(sysOrgRepository.findById(1L)).thenReturn(org(1L, 0L, "0", 1, 1, OrgType.GROUP.getCode()));
        return dto;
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

    private static SysOrgUpdateDTO updateDto(Long id, Long parentId, Integer status, String code, Integer orgType) {
        SysOrgUpdateDTO dto = new SysOrgUpdateDTO();
        dto.setId(id);
        dto.setParentId(parentId);
        dto.setStatus(status);
        dto.setCode(code);
        dto.setOrgType(orgType);
        return dto;
    }

    private static SysOrg org(Long id, Long parentId, String ancestors, Integer status, Integer level, Integer orgType) {
        SysOrg org = new SysOrg();
        org.setId(id);
        org.setParentId(parentId);
        org.setAncestors(ancestors);
        org.setStatus(status);
        org.setLevel(level);
        org.setOrgType(orgType);
        return org;
    }
}
