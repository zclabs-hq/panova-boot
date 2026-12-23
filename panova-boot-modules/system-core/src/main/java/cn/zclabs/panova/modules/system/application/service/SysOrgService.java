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
import cn.zclabs.panova.modules.system.api.enums.OrgType;
import cn.zclabs.panova.modules.system.application.assembler.SysOrgAssembler;
import cn.zclabs.panova.modules.system.application.dto.org.SysOrgCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.org.SysOrgQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.org.SysOrgUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.org.SysOrgStatusImpactVO;
import cn.zclabs.panova.modules.system.controller.vo.org.SysOrgTreeVO;
import cn.zclabs.panova.modules.system.controller.vo.org.SysOrgVO;
import cn.zclabs.panova.modules.system.domain.entity.SysOrg;
import cn.zclabs.panova.modules.system.domain.repository.SysDeptRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysOrgRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserOrgRepository;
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
 * 组织应用服务
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Service
@RequiredArgsConstructor
public class SysOrgService
    extends AbstractService<SysOrg, SysOrgVO, SysOrgQueryDTO, SysOrgCreateDTO, SysOrgUpdateDTO, SysOrgRepository> {

    private final SysOrgAssembler sysOrgAssembler;

    private final OperationLogRecorder operationLog;

    private final SysDeptRepository sysDeptRepository;
    private final SysOrgRepository sysOrgRepository;
    private final SysUserOrgRepository sysUserOrgRepository;

    private final SysDeptService sysDeptService;

    private final UserContextCache userContextCache;

    @Override
    protected SysOrgRepository repository() {
        return sysOrgRepository;
    }

    @Override
    protected SysOrgAssembler assembler() {
        return sysOrgAssembler;
    }

    /**
     * 查询组织树
     *
     * @param queryDTO 查询条件
     * @return {@link List} 组织树节点列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public List<SysOrgTreeVO> getTree(SysOrgQueryDTO queryDTO) {
        return sysOrgRepository.findTree(queryDTO);
    }

    /**
     * 统计停用或启用组织时可以一并处理的下级，即状态与目标不同的下级组织，以及本组织和下级组织中状态与目标不同的部门
     *
     * @param id           组织 ID
     * @param targetStatus 组织要改成的状态
     * @return {@link SysOrgStatusImpactVO} 下级组织数和部门数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public SysOrgStatusImpactVO getStatusImpact(Long id, CommonStatus targetStatus) {
        Set<Long> subtreeOrgIds = sysOrgRepository.findSelfAndDescendantIds(List.of(id));
        int childOrgCount = sysOrgRepository.findDescendantIdsByStatus(id, targetStatus.opposite()).size();
        int deptCount = sysDeptRepository.findIdsByOrgIds(subtreeOrgIds, targetStatus.opposite()).size();
        return SysOrgStatusImpactVO.builder().childOrgCount(childOrgCount).deptCount(deptCount).build();
    }

    /**
     * 创建组织
     *
     * @param createDTO 创建请求对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public Long create(SysOrgCreateDTO createDTO) {
        SysOrg org = toCreateEntity(createDTO);
        SysOrg parent = prepareForSave(org, null);
        // 未传状态时按数据库默认值启用处理
        if (!CommonStatus.DISABLED.matches(org.getStatus())) {
            assertParentEnabled(parent);
        }
        sysOrgRepository.save(org);
        operationLog.create(org.getId(), org.getCode())
            .record("system.operation.org.create");
        return org.getId();
    }

    /**
     * 更新组织
     *
     * @param updateDTO 更新请求对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public void update(SysOrgUpdateDTO updateDTO) {
        // 1. 加载现有组织并判断是否发生结构变更（状态 / 父级）
        SysOrg org = toUpdateEntity(updateDTO);
        SysOrg existing = Optional.ofNullable(sysOrgRepository.findById(org.getId()))
            .orElseThrow(() -> BizException.i18n("system.org.not-found"));

        // 顶级组织提交时可能不带 parentId，先按顶级补成 0，避免与库中的 0 比较时被当成换了上级
        if (org.isRoot()) {
            org.setParentId(FlatTreeBuilder.ROOT_PARENT_ID);
        }
        MaterializedPathChange hierarchyChange = MaterializedPathChange.between(existing, org);
        boolean structureChanged = hierarchyChange.parentChanged()
            || !Objects.equals(existing.getStatus(), org.getStatus());
        List<SysOrg> subtree = hierarchyChange.parentChanged()
            ? sysOrgRepository.findSelfAndDescendants(List.of(existing.getId())) : List.of();
        Set<Long> affectedOrgIdsBeforeUpdate = Set.of();
        if (structureChanged) {
            affectedOrgIdsBeforeUpdate = hierarchyChange.parentChanged()
                ? subtree.stream().map(SysOrg::getId).collect(Collectors.toSet())
                : Set.copyOf(sysOrgRepository.findSelfAndDescendantIds(List.of(existing.getId())));
        }

        // 2. 状态切换时找出状态与目标不同的下级组织和其中的部门
        // 停用后它们不能保持启用，未确认时拒绝；启用时由调用方决定是否一并启用
        boolean enabledAfterUpdate = CommonStatus.ENABLED.matches(
            Objects.requireNonNullElse(org.getStatus(), existing.getStatus()));
        CommonStatus targetStatus = enabledAfterUpdate ? CommonStatus.ENABLED : CommonStatus.DISABLED;
        boolean cascade = BooleanUtils.isTrue(updateDTO.getCascade());
        boolean collectDescendants = existing.isEnabled() != enabledAfterUpdate && (cascade || !enabledAfterUpdate);
        Set<Long> cascadeOrgIds = collectDescendants
            ? sysOrgRepository.findDescendantIdsByStatus(existing.getId(), targetStatus.opposite())
            : Set.of();
        Set<Long> cascadeDeptIds = collectDescendants
            ? sysDeptRepository.findIdsByOrgIds(affectedOrgIdsBeforeUpdate, targetStatus.opposite())
            : Set.of();
        if (!cascade && (!cascadeOrgIds.isEmpty() || !cascadeDeptIds.isEmpty())) {
            throw BizException.i18n("system.org.disable.enabled-descendants");
        }

        // 3. 父级变更时禁止成环，并在重算自身路径前固定旧前缀与子树快照
        List<SysOrg> descendants = List.of();
        if (hierarchyChange.parentChanged()) {
            assertNoCycle(existing.getId(), org.getParentId(), affectedOrgIdsBeforeUpdate);
            descendants = subtree.stream()
                .filter(node -> !Objects.equals(node.getId(), existing.getId()))
                .toList();
        }

        // 4. 重算当前节点路径，父级变更时同步改写全部下级的 ancestors/level 后批量保存
        // 重新启用或移到新的上级时，上级组织必须已启用
        SysOrg parent = prepareForSave(org, existing.getId());
        if (enabledAfterUpdate && (!existing.isEnabled() || hierarchyChange.parentChanged())) {
            assertParentEnabled(parent);
        }
        if (hierarchyChange.parentChanged()) {
            hierarchyChange.rewriteDescendantPaths(descendants, org);
            if (!sysOrgRepository.update(org) || !sysOrgRepository.updateSubtreePaths(descendants)) {
                throw BizException.i18n("system.org.hierarchy.concurrent-update");
            }
        } else {
            VersionChecks.assertUpdated(sysOrgRepository.update(org));
        }

        // 5. 下级组织和其中的部门改成同一状态；组织成员在下一步清缓存，部门成员由部门服务清理
        sysOrgRepository.updateStatus(cascadeOrgIds, targetStatus);
        sysDeptService.updateStatus(cascadeDeptIds, targetStatus);

        // 6. 结构变更影响数据范围，事务内固定用户，提交后清缓存
        if (structureChanged) {
            Set<Long> affectedOrgIdsAfterUpdate =
                sysOrgRepository.findSelfAndDescendantIds(List.of(org.getId()));
            evictCurrentTenantUsersByOrgIds(
                Sets.union(affectedOrgIdsBeforeUpdate, affectedOrgIdsAfterUpdate));
        }
        // 名称和编码也会出现在已绑定用户的上下文里，结构未变时没有逐人清缓存
        Long tenantId = UserContextHolder.tenantId();
        AfterCommitAction.run(() -> userContextCache.bumpStructureVersion(tenantId));
        operationLog.update(updateDTO.getId(), existing.getCode())
            .record("system.operation.org.update");
    }

    /**
     * 批量删除组织
     *
     * @param ids 组织 ID 列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public void remove(Collection<Long> ids) {
        if (ObjectUtils.isEmpty(ids)) {
            return;
        }

        // 1. 整批检查引用关系，删除前读取受影响用户并登记提交后的缓存清理
        assertRemoveAllowed(ids);
        Set<Long> affectedOrgIds = sysOrgRepository.findSelfAndDescendantIds(ids);
        evictCurrentTenantUsersByOrgIds(affectedOrgIds);

        // 2. 保存删除日志需要的组织信息，再删除并逐条记录操作
        List<SysOrg> removed = sysOrgRepository.findByIds(ids);
        sysOrgRepository.removeByIds(List.copyOf(ids));
        removed.forEach(item -> operationLog.delete(item.getId(), item.getCode())
            .record("system.operation.org.remove"));

        // 3. 提交后递增结构版本，使其他用户上下文按新组织结构重建
        Long tenantId = UserContextHolder.tenantId();
        AfterCommitAction.run(() -> userContextCache.bumpStructureVersion(tenantId));
    }

    /**
     * 保存前的统一处理：校验编码唯一，按是否顶级组织补全层级与祖先链，并校验组织类型层级规则
     *
     * @param org        待保存的组织实体
     * @param excludedId 更新场景需排除的当前组织 ID（创建时传 null）
     * @return {@link SysOrg} 上级组织；顶级组织返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private SysOrg prepareForSave(SysOrg org, Long excludedId) {
        // 校验组织编码全局不重复
        if (sysOrgRepository.existsByCode(org.getCode(), excludedId)) {
            throw BizException.i18n("system.org.code.already-exists", org.getCode());
        }

        SysOrg parent = null;

        // 顶级组织，固定层级为 1、祖先链为 "0"
        if (org.isRoot()) {
            org.setParentId(FlatTreeBuilder.ROOT_PARENT_ID);
            applyPath(org, MaterializedPath.root());
        } else {
            // 非顶级组织，按父节点计算层级与祖先链
            parent = Optional.ofNullable(sysOrgRepository.findById(org.getParentId()))
                .orElseThrow(() -> BizException.i18n("system.org.parent.invalid"));
            applyPath(org, MaterializedPath.childOf(parent.getAncestors(), parent.getId(), parent.getLevel()));
        }

        // 校验组织类型是否符合层级约束
        assertOrgTypeAllowed(parent, org.getOrgType());
        return parent;
    }

    /**
     * 启用的组织要求上级组织已启用，保证不会出现上级停用、下级启用
     *
     * @param parent 上级组织；顶级组织为 null
     * @throws BizException 上级组织已停用时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private static void assertParentEnabled(SysOrg parent) {
        if (parent != null && !parent.isEnabled()) {
            throw BizException.i18n("system.org.parent.disabled");
        }
    }

    /**
     * 校验组织类型是否符合层级约束：顶级组织必须为集团/母公司，分公司下不允许再建下级，其余按父子类型规则校验
     *
     * @param parent  父级组织；为 null 表示顶级组织
     * @param orgType 当前组织类型
     * @throws BizException 类型不符合层级约束时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private void assertOrgTypeAllowed(SysOrg parent, Integer orgType) {
        if (parent == null) {
            if (!OrgType.GROUP.matches(orgType)) {
                throw BizException.i18n("system.org.type.top-level-required");
            }
            return;
        }
        if (OrgType.BRANCH.matches(parent.getOrgType())) {
            throw BizException.i18n("system.org.branch.child-forbidden");
        }
        if (Optional.ofNullable(OrgType.of(parent.getOrgType()))
            .filter(type -> type.isValidParentFor(orgType))
            .isEmpty()) {
            throw BizException.i18n("system.org.type.hierarchy-invalid");
        }
    }

    /**
     * 校验待删除组织集合是否允许删除：任一组织存在下级组织、下属部门或被用户引用时禁止删除
     * 按集合整体校验，部门引用只判断存在性不加载明细
     *
     * @param ids 待删除的组织 ID 集合
     * @throws BizException 存在下级组织、部门或用户引用时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private void assertRemoveAllowed(Collection<Long> ids) {
        if (sysOrgRepository.existsChildByParentIds(ids)) {
            throw BizException.i18n("system.org.delete.has-children");
        }
        sysDeptService.assertNoDepartmentsByOrgIds(ids);
        if (sysOrgRepository.existsUserReferenceByOrgIds(ids)) {
            throw BizException.i18n("system.org.delete.has-user");
        }
    }

    /**
     * 禁止将组织挂到自身或其下级下，避免树成环
     *
     * @param subtreeIds 移动前的子树 ID
     * @param currentId  当前组织 ID
     * @param parentId   目标父级组织 ID；0 或 null 表示顶级，不校验成环
     * @throws BizException 目标父级非法时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private static void assertNoCycle(Long currentId, Long parentId, Set<Long> subtreeIds) {
        if (parentId == null || Objects.equals(parentId, FlatTreeBuilder.ROOT_PARENT_ID)) {
            return;
        }
        if (Objects.equals(currentId, parentId)) {
            throw BizException.i18n("system.org.parent.self-forbidden");
        }
        if (subtreeIds.contains(parentId)) {
            throw BizException.i18n("system.org.parent.descendant-forbidden");
        }
    }

    /**
     * 把算好的物化路径写回组织节点
     *
     * @param org  待保存组织
     * @param path 祖先链与层级
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private static void applyPath(SysOrg org, MaterializedPath path) {
        org.setAncestors(path.ancestors());
        org.setLevel(path.level());
    }

    /**
     * 组织停用或删除后，事务内先查受影响用户，提交后再清当前租户上下文缓存
     *
     * @param orgIds 组织 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private void evictCurrentTenantUsersByOrgIds(Collection<Long> orgIds) {
        Set<Long> userIds = Set.copyOf(sysUserOrgRepository.findUserIdsByOrgIds(orgIds));
        Long tenantId = UserContextHolder.tenantId();
        AfterCommitAction.run(() -> userContextCache.evict(userIds, tenantId));
    }
}
