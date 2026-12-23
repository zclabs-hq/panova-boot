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
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.tree.FlatTreeBuilder;
import cn.zclabs.panova.common.tree.MaterializedPath;
import cn.zclabs.panova.common.tree.MaterializedPathChange;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.scaffold.AbstractService;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.infrastructure.transaction.AfterCommitAction;
import cn.zclabs.panova.modules.system.application.assembler.SysDeptAssembler;
import cn.zclabs.panova.modules.system.application.dto.dept.SysDeptCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.dept.SysDeptQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.dept.SysDeptUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.dept.SysDeptStatusImpactVO;
import cn.zclabs.panova.modules.system.controller.vo.dept.SysDeptTreeVO;
import cn.zclabs.panova.modules.system.controller.vo.dept.SysDeptVO;
import cn.zclabs.panova.modules.system.domain.entity.SysDept;
import cn.zclabs.panova.modules.system.domain.entity.SysOrg;
import cn.zclabs.panova.modules.system.domain.repository.SysDeptRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysOrgRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserDeptRepository;
import com.google.common.collect.Sets;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.BooleanUtils;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 部门应用服务
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Service
@RequiredArgsConstructor
public class SysDeptService
    extends AbstractService<SysDept, SysDeptVO, SysDeptQueryDTO, SysDeptCreateDTO, SysDeptUpdateDTO, SysDeptRepository> {

    private final SysDeptAssembler sysDeptAssembler;

    private final OperationLogRecorder operationLog;

    private final SysDeptRepository sysDeptRepository;
    private final SysOrgRepository sysOrgRepository;
    private final SysUserDeptRepository sysUserDeptRepository;

    private final SysDeptPositionService sysDeptPositionService;

    private final UserContextCache userContextCache;

    /**
     * 删除组织前确认没有部门引用这些组织
     *
     * @param orgIds 组织 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public void assertNoDepartmentsByOrgIds(Collection<Long> orgIds) {
        if (sysDeptRepository.existsByOrgIds(orgIds)) {
            throw BizException.i18n("system.org.delete.has-dept");
        }
    }

    @Override
    protected SysDeptRepository repository() {
        return sysDeptRepository;
    }

    @Override
    protected SysDeptAssembler assembler() {
        return sysDeptAssembler;
    }

    /**
     * 查询部门树
     *
     * @param queryDTO 查询条件
     * @return {@link List} 部门树节点列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public List<SysDeptTreeVO> getTree(SysDeptQueryDTO queryDTO) {
        return sysDeptRepository.findTree(queryDTO);
    }

    /**
     * 统计停用或启用部门时可以一并处理的下级部门，即状态与目标不同的各层下级
     *
     * @param id           部门 ID
     * @param targetStatus 部门要改成的状态
     * @return {@link SysDeptStatusImpactVO} 下级部门数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public SysDeptStatusImpactVO getStatusImpact(Long id, CommonStatus targetStatus) {
        return SysDeptStatusImpactVO.builder()
            .childDeptCount(sysDeptRepository.findDescendantIdsByStatus(id, targetStatus.opposite()).size())
            .build();
    }

    /**
     * 组织停用或启用时一并改变其中部门的状态，并清理这些部门成员的上下文缓存
     *
     * @param ids    部门 ID 集合
     * @param status 目标状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public void updateStatus(Collection<Long> ids, CommonStatus status) {
        if (ObjectUtils.isEmpty(ids)) {
            return;
        }
        evictCurrentTenantUsersByDeptIds(ids);
        sysDeptRepository.updateStatus(ids, status);
    }

    /**
     * 创建部门
     *
     * @param createDTO 创建请求对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public Long create(SysDeptCreateDTO createDTO) {
        SysDept dept = toCreateEntity(createDTO);
        SysDept parent = prepareForSave(dept, null);
        // 未传状态时按数据库默认值启用处理
        if (!CommonStatus.DISABLED.matches(dept.getStatus())) {
            assertSuperiorsEnabled(dept, parent);
        }
        sysDeptRepository.save(dept);
        operationLog.create(dept.getId(), dept.getCode())
            .record("system.operation.department.create");
        return dept.getId();
    }

    /**
     * 更新部门
     *
     * @param updateDTO 更新请求对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public void update(SysDeptUpdateDTO updateDTO) {
        // 1. 加载现有部门，普通更新不允许改所属组织
        SysDept dept = toUpdateEntity(updateDTO);
        SysDept existing = Optional.ofNullable(sysDeptRepository.findById(dept.getId()))
            .orElseThrow(() -> BizException.i18n("system.dept.not-found"));
        if (!Objects.equals(existing.getOrgId(), dept.getOrgId())) {
            throw BizException.i18n("system.dept.org.immutable");
        }

        // 顶级部门提交时可能不带 parentId，先按顶级补成 0，避免与库中的 0 比较时被当成换了上级
        if (dept.isRoot()) {
            dept.setParentId(FlatTreeBuilder.ROOT_PARENT_ID);
        }
        MaterializedPathChange hierarchyChange = MaterializedPathChange.between(existing, dept);
        boolean structureChanged = hierarchyChange.parentChanged()
            || !Objects.equals(existing.getStatus(), dept.getStatus());
        List<SysDept> subtree = hierarchyChange.parentChanged()
            ? sysDeptRepository.findSelfAndDescendants(List.of(existing.getId())) : List.of();
        Set<Long> affectedDeptIdsBeforeUpdate = Set.of();
        if (structureChanged) {
            affectedDeptIdsBeforeUpdate = hierarchyChange.parentChanged()
                ? subtree.stream().map(SysDept::getId).collect(Collectors.toSet())
                : Set.copyOf(sysDeptRepository.findSelfAndDescendantIds(List.of(existing.getId())));
        }

        // 2. 状态切换时找出状态与目标不同的下级部门
        // 停用后它们不能保持启用，未确认时拒绝；启用时由调用方决定是否一并启用
        boolean enabledAfterUpdate = CommonStatus.ENABLED.matches(
            Objects.requireNonNullElse(dept.getStatus(), existing.getStatus()));
        CommonStatus targetStatus = enabledAfterUpdate ? CommonStatus.ENABLED : CommonStatus.DISABLED;
        boolean cascade = BooleanUtils.isTrue(updateDTO.getCascade());
        Set<Long> cascadeDeptIds = existing.isEnabled() != enabledAfterUpdate && (cascade || !enabledAfterUpdate)
            ? sysDeptRepository.findDescendantIdsByStatus(existing.getId(), targetStatus.opposite())
            : Set.of();
        if (!cascade && !cascadeDeptIds.isEmpty()) {
            throw BizException.i18n("system.dept.disable.enabled-descendants");
        }

        // 3. 父级变更时禁止成环，并在重算自身路径前固定旧前缀与子树快照
        List<SysDept> descendants = List.of();
        if (hierarchyChange.parentChanged()) {
            assertNoCycle(existing.getId(), dept.getParentId(), affectedDeptIdsBeforeUpdate);
            descendants = subtree.stream()
                .filter(node -> !Objects.equals(node.getId(), existing.getId()))
                .toList();
        }

        // 4. 重算当前节点路径；重新启用或移到新的上级时，所属组织和上级部门必须已启用
        SysDept parent = prepareForSave(dept, dept.getId());
        if (enabledAfterUpdate && (!existing.isEnabled() || hierarchyChange.parentChanged())) {
            assertSuperiorsEnabled(dept, parent);
        }
        if (hierarchyChange.parentChanged()) {
            hierarchyChange.rewriteDescendantPaths(descendants, dept);
            if (!sysDeptRepository.update(dept) || !sysDeptRepository.updateSubtreePaths(descendants)) {
                throw BizException.i18n("system.dept.hierarchy.concurrent-update");
            }
        } else {
            VersionChecks.assertUpdated(sysDeptRepository.update(dept));
        }

        // 5. 下级部门改成同一状态，它们的成员已包含在下一步的缓存清理范围内
        sysDeptRepository.updateStatus(cascadeDeptIds, targetStatus);

        // 6. 结构变更影响数据范围，事务内固定用户，提交后清缓存
        if (structureChanged) {
            Set<Long> affectedDeptIdsAfterUpdate =
                sysDeptRepository.findSelfAndDescendantIds(List.of(dept.getId()));
            evictCurrentTenantUsersByDeptIds(
                Sets.union(affectedDeptIdsBeforeUpdate, affectedDeptIdsAfterUpdate));
        }
        // 名称和编码也会出现在已绑定用户的上下文和岗位摘要里，结构未变时没有逐人清缓存
        Long tenantId = UserContextHolder.tenantId();
        AfterCommitAction.run(() -> userContextCache.bumpStructureVersion(tenantId));
        operationLog.update(updateDTO.getId(), existing.getCode())
            .record("system.operation.department.update");
    }

    /**
     * 批量删除部门
     *
     * @param ids 部门 ID 列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public void remove(Collection<Long> ids) {
        if (ObjectUtils.isEmpty(ids)) {
            return;
        }
        // 1. 校验删除前置条件，存在子部门或被用户引用时禁止删除
        assertRemoveAllowed(ids);

        // 2. 先级联清理部门-岗位配置关联，再删除部门主数据（先清引用再清主表）
        Set<Long> affectedDeptIds = sysDeptRepository.findSelfAndDescendantIds(ids);
        evictCurrentTenantUsersByDeptIds(affectedDeptIds);
        sysDeptPositionService.removeByDeptIds(ids);
        List<SysDept> removed = sysDeptRepository.findByIds(ids);
        sysDeptRepository.removeByIds(List.copyOf(ids));
        removed.forEach(item -> operationLog.delete(item.getId(), item.getCode())
            .record("system.operation.department.remove"));
        Long tenantId = UserContextHolder.tenantId();
        AfterCommitAction.run(() -> userContextCache.bumpStructureVersion(tenantId));
    }

    /**
     * 保存前的统一处理：校验编码唯一，并按是否顶级部门补全层级、祖先链
     *
     * @param dept       待保存的部门实体
     * @param excludedId 更新场景需排除的当前部门 ID（创建时传 null）
     * @return {@link SysDept} 上级部门；顶级部门返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private SysDept prepareForSave(SysDept dept, Long excludedId) {
        // 1. 同一组织下编码不重复
        if (sysDeptRepository.existsByOrgIdAndCode(dept.getOrgId(), dept.getCode(), excludedId)) {
            throw BizException.i18n("system.dept.code.already-exists");
        }

        // 2. 顶级固定层级和祖先链
        if (dept.isRoot()) {
            dept.setParentId(FlatTreeBuilder.ROOT_PARENT_ID);
            applyPath(dept, MaterializedPath.root());
            return null;
        }

        // 3. 非顶级部门先校验父部门和所属组织，再计算路径
        SysDept parent = Optional.ofNullable(sysDeptRepository.findById(dept.getParentId()))
            .orElseThrow(() -> BizException.i18n("system.dept.parent.invalid"));

        if (!dept.getOrgId().equals(parent.getOrgId())) {
            throw BizException.i18n("system.dept.parent.org-mismatch");
        }

        applyPath(dept, MaterializedPath.childOf(parent.getAncestors(), parent.getId(), parent.getLevel()));
        return parent;
    }

    /**
     * 启用的部门要求所属组织和上级部门都已启用，保证不会出现上级停用、下级启用
     *
     * @param dept   待保存的启用部门
     * @param parent 上级部门；顶级部门为 null
     * @throws BizException 所属组织或上级部门已停用时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private void assertSuperiorsEnabled(SysDept dept, SysDept parent) {
        SysOrg org = sysOrgRepository.findById(dept.getOrgId());
        if (org != null && !org.isEnabled()) {
            throw BizException.i18n("system.dept.org.disabled");
        }
        if (parent != null && !parent.isEnabled()) {
            throw BizException.i18n("system.dept.parent.disabled");
        }
    }

    /**
     * 校验待删除部门集合是否允许删除：任一部门存在子部门或仍被用户引用时禁止删除
     * 按集合整体校验，两次查询覆盖全部待删部门
     *
     * @param ids 待删除的部门 ID 集合
     * @throws BizException 存在子部门或用户引用时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private void assertRemoveAllowed(Collection<Long> ids) {
        if (sysDeptRepository.existsChildByParentIds(ids)) {
            throw BizException.i18n("system.dept.delete.has-children");
        }
        if (sysDeptRepository.existsUserReferenceByDeptIds(ids)) {
            throw BizException.i18n("system.dept.delete.has-user");
        }
    }

    /**
     * 禁止将部门挂到自身或其下级下，避免树成环
     *
     * @param subtreeIds 移动前的子树 ID
     * @param currentId  当前部门 ID
     * @param parentId   目标父级部门 ID；0 或 null 表示同组织顶级，不校验成环
     * @throws BizException 目标父级非法时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private static void assertNoCycle(Long currentId, Long parentId, Set<Long> subtreeIds) {
        if (parentId == null || Objects.equals(parentId, FlatTreeBuilder.ROOT_PARENT_ID)) {
            return;
        }
        if (Objects.equals(currentId, parentId)) {
            throw BizException.i18n("system.dept.parent.self-forbidden");
        }
        if (subtreeIds.contains(parentId)) {
            throw BizException.i18n("system.dept.parent.descendant-forbidden");
        }
    }

    /**
     * 把算好的物化路径写回部门节点
     *
     * @param dept 待保存部门
     * @param path 祖先链与层级
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private static void applyPath(SysDept dept, MaterializedPath path) {
        dept.setAncestors(path.ancestors());
        dept.setLevel(path.level());
    }

    /**
     * 部门停用或删除后，事务内先查受影响用户，提交后再清当前租户上下文缓存
     *
     * @param deptIds 部门 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private void evictCurrentTenantUsersByDeptIds(Collection<Long> deptIds) {
        Set<Long> userIds = Set.copyOf(sysUserDeptRepository.findUserIdsByDeptIds(deptIds));
        Long tenantId = UserContextHolder.tenantId();
        AfterCommitAction.run(() -> userContextCache.evict(userIds, tenantId));
    }
}
