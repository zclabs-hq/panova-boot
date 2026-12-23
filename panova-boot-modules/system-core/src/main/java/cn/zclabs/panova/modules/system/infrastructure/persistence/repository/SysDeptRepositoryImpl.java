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

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.tree.FlatTreeBuilder;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.infrastructure.persistence.mybatis.UpdateConditions;
import cn.zclabs.panova.infrastructure.persistence.repository.AbstractRepositoryImpl;
import cn.zclabs.panova.infrastructure.persistence.tree.MaterializedPathSubtreeFilter;
import cn.zclabs.panova.modules.system.application.assembler.SysDeptAssembler;
import cn.zclabs.panova.modules.system.application.dto.dept.SysDeptQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.dept.SysDeptTreeVO;
import cn.zclabs.panova.modules.system.controller.vo.dept.SysDeptVO;
import cn.zclabs.panova.modules.system.domain.entity.SysDept;
import cn.zclabs.panova.modules.system.domain.repository.SysDeptRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysDeptDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysUserDeptDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysDeptMapper;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysUserDeptMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Repository;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 部门仓储实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Repository
@RequiredArgsConstructor
public class SysDeptRepositoryImpl
    extends AbstractRepositoryImpl<SysDept, SysDeptVO, SysDeptQueryDTO, SysDeptDO, SysDeptMapper> implements SysDeptRepository {

    private final SysDeptMapper sysDeptMapper;
    private final SysUserDeptMapper sysUserDeptMapper;

    private final SysDeptAssembler sysDeptAssembler;

    @Override
    protected SysDeptMapper mapper() {
        return sysDeptMapper;
    }

    @Override
    protected SysDeptAssembler assembler() {
        return sysDeptAssembler;
    }

    @Override
    public List<SysDeptTreeVO> findTree(SysDeptQueryDTO queryDTO) {
        LambdaQueryWrapper<SysDeptDO> wrapper = byQuery(queryDTO)
            .orderByAsc(SysDeptDO::getSort).orderByAsc(SysDeptDO::getCreatedAt).build();
        return buildTree(sysDeptMapper.selectList(wrapper));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public List<SysDeptVO> findList(SysDeptQueryDTO queryDTO) {
        LambdaQueryWrapper<SysDeptDO> wrapper = byQuery(queryDTO)
            .orderByAsc(SysDeptDO::getSort).orderByAsc(SysDeptDO::getCreatedAt).build();
        return sysDeptAssembler.toVOList(sysDeptMapper.selectList(wrapper));
    }

    @Override
    public boolean existsByOrgIdAndCode(Long orgId, String code, Long excludedId) {
        LambdaQueryWrapper<SysDeptDO> wrapper = QueryConditions.lambda(SysDeptDO.class)
            .eqAlways(SysDeptDO::getOrgId, orgId).eqAlways(SysDeptDO::getCode, code).ne(SysDeptDO::getId, excludedId)
            .build();
        return sysDeptMapper.exists(wrapper);
    }

    @Override
    public boolean existsChildByParentIds(Collection<Long> parentIds) {
        if (ObjectUtils.isEmpty(parentIds)) {
            return false;
        }
        LambdaQueryWrapper<SysDeptDO> wrapper = QueryConditions.lambda(SysDeptDO.class)
            .inAlways(SysDeptDO::getParentId, parentIds).build();
        return sysDeptMapper.exists(wrapper);
    }

    @Override
    public boolean existsUserReferenceByDeptIds(Collection<Long> deptIds) {
        if (ObjectUtils.isEmpty(deptIds)) {
            return false;
        }
        LambdaQueryWrapper<SysUserDeptDO> wrapper = QueryConditions.lambda(SysUserDeptDO.class)
            .inAlways(SysUserDeptDO::getDeptId, deptIds).build();
        return sysUserDeptMapper.exists(wrapper);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public Set<Long> findEnabledSubtreeIds(Collection<Long> rootIds, boolean includeSelf, boolean includeChildren) {
        Set<Long> normalizedRootIds = MaterializedPathSubtreeFilter.normalizeRootIds(rootIds);
        if (normalizedRootIds.isEmpty() || (!includeSelf && !includeChildren)) {
            return Set.of();
        }
        QueryConditions<SysDeptDO> query = includeChildren
            ? bySubtree(normalizedRootIds).select(SysDeptDO::getId, SysDeptDO::getAncestors)
            : QueryConditions.lambda(SysDeptDO.class).select(SysDeptDO::getId)
            .inAlways(SysDeptDO::getId, normalizedRootIds);
        LambdaQueryWrapper<SysDeptDO> wrapper = query
            .eqAlways(SysDeptDO::getStatus, CommonStatus.ENABLED.getCode()).build();
        return MaterializedPathSubtreeFilter.filterIds(sysDeptMapper.selectList(wrapper), normalizedRootIds, includeSelf,
            includeChildren, SysDeptDO::getId, SysDeptDO::getAncestors);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public Set<Long> findDescendantIdsByStatus(Long rootId, CommonStatus status) {
        Set<Long> rootIds = MaterializedPathSubtreeFilter.normalizeRootIds(Set.of(rootId));
        if (rootIds.isEmpty()) {
            return Set.of();
        }
        QueryConditions<SysDeptDO> query = bySubtree(rootIds).select(SysDeptDO::getId, SysDeptDO::getAncestors);
        if (status != null) {
            query.eqAlways(SysDeptDO::getStatus, status.getCode());
        }
        LambdaQueryWrapper<SysDeptDO> wrapper = query.build();
        return MaterializedPathSubtreeFilter.filterIds(sysDeptMapper.selectList(wrapper), rootIds, false, true,
            SysDeptDO::getId, SysDeptDO::getAncestors);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public Set<Long> findSelfAndDescendantIds(Collection<Long> rootIds) {
        Set<Long> normalizedRootIds = MaterializedPathSubtreeFilter.normalizeRootIds(rootIds);
        if (normalizedRootIds.isEmpty()) {
            return Set.of();
        }
        LambdaQueryWrapper<SysDeptDO> wrapper = bySubtree(normalizedRootIds)
            .select(SysDeptDO::getId, SysDeptDO::getAncestors).build();
        return MaterializedPathSubtreeFilter.filterIds(sysDeptMapper.selectList(wrapper),
            normalizedRootIds, true, true, SysDeptDO::getId, SysDeptDO::getAncestors);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public List<SysDept> findSelfAndDescendants(Collection<Long> rootIds) {
        Set<Long> normalizedRootIds = MaterializedPathSubtreeFilter.normalizeRootIds(rootIds);
        if (normalizedRootIds.isEmpty()) {
            return List.of();
        }
        List<SysDeptDO> rows = sysDeptMapper.selectList(
            bySubtree(normalizedRootIds).build());
        Set<Long> matchedIds = MaterializedPathSubtreeFilter.filterIds(rows, normalizedRootIds, true, true,
            SysDeptDO::getId, SysDeptDO::getAncestors);
        return rows.stream().filter(row -> matchedIds.contains(row.getId())).map(sysDeptAssembler::toEntity).toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public boolean updateSubtreePaths(Collection<SysDept> nodes) {
        return updateBatch(nodes);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public int countEnabledByIds(Collection<Long> ids) {
        if (ObjectUtils.isEmpty(ids)) {
            return 0;
        }
        LambdaQueryWrapper<SysDeptDO> wrapper = QueryConditions.lambda(SysDeptDO.class)
            .inAlways(SysDeptDO::getId, ids)
            .eqAlways(SysDeptDO::getStatus, CommonStatus.ENABLED.getCode())
            .build();
        return Math.toIntExact(sysDeptMapper.selectCount(wrapper));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public Set<Long> findIdsByOrgIds(Collection<Long> orgIds, CommonStatus status) {
        if (ObjectUtils.isEmpty(orgIds)) {
            return Set.of();
        }
        LambdaQueryWrapper<SysDeptDO> wrapper = QueryConditions.lambda(SysDeptDO.class)
            .select(SysDeptDO::getId)
            .inAlways(SysDeptDO::getOrgId, orgIds)
            .eqAlways(SysDeptDO::getStatus, status.getCode())
            .build();
        return sysDeptMapper.selectList(wrapper).stream().map(SysDeptDO::getId).collect(Collectors.toSet());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public int updateStatus(Collection<Long> ids, CommonStatus status) {
        if (ObjectUtils.isEmpty(ids)) {
            return 0;
        }
        LambdaUpdateWrapper<SysDeptDO> wrapper = UpdateConditions.lambda(SysDeptDO.class)
            .in(SysDeptDO::getId, ids)
            .ne(SysDeptDO::getStatus, status.getCode())
            .set(SysDeptDO::getStatus, status.getCode())
            .setSql("version = version + 1")
            .build();
        return sysDeptMapper.update(null, wrapper);
    }

    @Override
    public boolean existsByOrgIds(Collection<Long> orgIds) {
        if (ObjectUtils.isEmpty(orgIds)) {
            return false;
        }
        LambdaQueryWrapper<SysDeptDO> wrapper = QueryConditions.lambda(SysDeptDO.class)
            .inAlways(SysDeptDO::getOrgId, orgIds).build();
        return sysDeptMapper.exists(wrapper);
    }

    @Override
    public RPage<SysDeptVO> findPage(SysDeptQueryDTO queryDTO) {
        LambdaQueryWrapper<SysDeptDO> wrapper = byQuery(queryDTO).orderByAsc(SysDeptDO::getSort).build();
        return findPage(queryDTO, wrapper);
    }

    /**
     * 按根节点限定子树，查询列与状态条件由调用方追加
     *
     * @param rootIds 已规范化的根节点 ID
     * @return {@link QueryConditions} 子树查询条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private QueryConditions<SysDeptDO> bySubtree(Collection<Long> rootIds) {
        return QueryConditions.lambda(SysDeptDO.class)
            .subtree(SysDeptDO::getId, SysDeptDO::getAncestors, rootIds);
    }

    /**
     * 组装部门列表与树共用的筛选条件，排序由调用方追加
     *
     * @param queryDTO 部门查询条件
     * @return {@link QueryConditions} 尚未排序的条件构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private QueryConditions<SysDeptDO> byQuery(SysDeptQueryDTO queryDTO) {
        return QueryConditions.lambda(SysDeptDO.class)
            // 平台身份下租户拦截器不追加条件，部门列表、树和选项都要显式限定当前工作区
            .workspace(SysDeptDO::getTenantId, UserContextHolder.tenantId())
            .eq(SysDeptDO::getOrgId, queryDTO.getOrgId())
            .like(SysDeptDO::getName, queryDTO.getName())
            .like(SysDeptDO::getCode, queryDTO.getCode())
            .eq(SysDeptDO::getStatus, queryDTO.getStatus());
    }

    /**
     * 将部门平铺数据组装为树，缺少父节点的记录按根节点处理
     *
     * @param dataObjects 部门数据
     * @return {@link List} 部门树根节点
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private List<SysDeptTreeVO> buildTree(List<SysDeptDO> dataObjects) {
        List<SysDeptTreeVO> nodes = dataObjects.stream().map(sysDeptAssembler::toTreeVO).toList();
        return FlatTreeBuilder.build(nodes, FlatTreeBuilder.ROOT_PARENT_ID,
            SysDeptTreeVO::getId, SysDeptTreeVO::getParentId, SysDeptTreeVO::getChildren);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public List<Long> findEnabledIdsByWorkspace(Long tenantId, Collection<Long> ids) {
        if (ObjectUtils.isEmpty(ids)) {
            return List.of();
        }
        QueryConditions<SysDeptDO> conditions = QueryConditions.lambda(SysDeptDO.class)
            .select(SysDeptDO::getId)
            .inAlways(SysDeptDO::getId, ids)
            .eqAlways(SysDeptDO::getStatus, CommonStatus.ENABLED.getCode());
        if (tenantId == null) {
            conditions.isNull(SysDeptDO::getTenantId);
        } else {
            conditions.eqAlways(SysDeptDO::getTenantId, tenantId);
        }
        return sysDeptMapper.selectList(conditions.build()).stream().map(SysDeptDO::getId).toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public Map<Long, Long> findOrgIdMapByIds(Collection<Long> ids) {
        if (ObjectUtils.isEmpty(ids)) {
            return Map.of();
        }
        LambdaQueryWrapper<SysDeptDO> wrapper = QueryConditions.lambda(SysDeptDO.class)
            .select(SysDeptDO::getId, SysDeptDO::getOrgId)
            .inAlways(SysDeptDO::getId, ids)
            .build();
        return sysDeptMapper.selectList(wrapper).stream()
            .collect(Collectors.toMap(SysDeptDO::getId, SysDeptDO::getOrgId, (existing, _) -> existing));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public boolean existsEnabledByIdAndOrgId(Long id, Long orgId) {
        if (id == null || orgId == null) {
            return false;
        }
        LambdaQueryWrapper<SysDeptDO> wrapper = QueryConditions.lambda(SysDeptDO.class)
            .eqAlways(SysDeptDO::getId, id)
            .eqAlways(SysDeptDO::getOrgId, orgId)
            .eqAlways(SysDeptDO::getStatus, CommonStatus.ENABLED.getCode())
            .build();
        return sysDeptMapper.exists(wrapper);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public Map<Long, String> findNameMapByIds(Long tenantId, Collection<Long> ids) {
        if (ObjectUtils.isEmpty(ids)) {
            return Map.of();
        }
        LambdaQueryWrapper<SysDeptDO> wrapper = QueryConditions.lambda(SysDeptDO.class)
            .select(SysDeptDO::getId, SysDeptDO::getName)
            .inAlways(SysDeptDO::getId, ids)
            .workspace(SysDeptDO::getTenantId, tenantId)
            .build();
        return sysDeptMapper.selectList(wrapper).stream()
            .collect(Collectors.toMap(SysDeptDO::getId, SysDeptDO::getName, (existing, _) -> existing));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public String findCodeById(Long id) {
        if (id == null) {
            return null;
        }
        LambdaQueryWrapper<SysDeptDO> wrapper = QueryConditions.lambda(SysDeptDO.class)
            .select(SysDeptDO::getCode)
            .eqAlways(SysDeptDO::getId, id)
            .build();
        SysDeptDO row = sysDeptMapper.selectOne(wrapper);
        return row == null ? null : row.getCode();
    }

    @Override
    public boolean incrementVersion(Long deptId, Long tenantId, Integer expectedVersion) {
        if (deptId == null || expectedVersion == null) {
            return false;
        }
        var wrapper = UpdateConditions.lambda(SysDeptDO.class)
            .eq(SysDeptDO::getId, deptId)
            .workspace(SysDeptDO::getTenantId, tenantId)
            .eq(SysDeptDO::getVersion, expectedVersion)
            .setSql("version = version + 1")
            .setUpdateAudit()
            .build();
        return sysDeptMapper.update(null, wrapper) == 1;
    }

    @Override
    public boolean incrementVersions(Collection<Long> deptIds, Long tenantId) {
        if (ObjectUtils.isEmpty(deptIds)) {
            return true;
        }
        List<Long> sortedIds = deptIds.stream().filter(Objects::nonNull).distinct().sorted().toList();
        for (Long deptId : sortedIds) {
            var wrapper = UpdateConditions.lambda(SysDeptDO.class)
                .eq(SysDeptDO::getId, deptId)
                .workspace(SysDeptDO::getTenantId, tenantId)
                .setSql("version = version + 1")
                .setUpdateAudit()
                .build();
            if (sysDeptMapper.update(null, wrapper) != 1) {
                return false;
            }
        }
        return true;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public Map<Long, Long> findParentIdMapByIds(Collection<Long> ids) {
        if (ObjectUtils.isEmpty(ids)) {
            return Map.of();
        }
        LambdaQueryWrapper<SysDeptDO> wrapper = QueryConditions.lambda(SysDeptDO.class)
            .select(SysDeptDO::getId, SysDeptDO::getParentId)
            .inAlways(SysDeptDO::getId, ids)
            .gt(SysDeptDO::getParentId, FlatTreeBuilder.ROOT_PARENT_ID)
            .build();
        return sysDeptMapper.selectList(wrapper).stream()
            .collect(Collectors.toMap(SysDeptDO::getId, SysDeptDO::getParentId, (existing, _) -> existing));
    }
}
