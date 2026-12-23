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
import cn.zclabs.panova.modules.system.application.assembler.SysOrgAssembler;
import cn.zclabs.panova.modules.system.application.dto.org.SysOrgQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.org.SysOrgTreeVO;
import cn.zclabs.panova.modules.system.controller.vo.org.SysOrgVO;
import cn.zclabs.panova.modules.system.domain.entity.SysOrg;
import cn.zclabs.panova.modules.system.domain.repository.SysOrgRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysOrgDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysUserOrgDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysOrgMapper;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysUserOrgMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 组织仓储实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Repository
@RequiredArgsConstructor
public class SysOrgRepositoryImpl
    extends AbstractRepositoryImpl<SysOrg, SysOrgVO, SysOrgQueryDTO, SysOrgDO, SysOrgMapper> implements SysOrgRepository {

    private final SysOrgMapper sysOrgMapper;
    private final SysUserOrgMapper sysUserOrgMapper;

    private final SysOrgAssembler sysOrgAssembler;

    @Override
    protected SysOrgMapper mapper() {
        return sysOrgMapper;
    }

    @Override
    protected SysOrgAssembler assembler() {
        return sysOrgAssembler;
    }

    @Override
    public List<SysOrgTreeVO> findTree(SysOrgQueryDTO queryDTO) {
        LambdaQueryWrapper<SysOrgDO> wrapper = byQuery(queryDTO)
            .orderByAsc(SysOrgDO::getSort).orderByAsc(SysOrgDO::getCreatedAt).build();
        return buildTree(sysOrgMapper.selectList(wrapper));
    }

    @Override
    public boolean existsByCode(String code, Long excludedId) {
        LambdaQueryWrapper<SysOrgDO> wrapper = QueryConditions.lambda(SysOrgDO.class).eqAlways(SysOrgDO::getCode, code)
            .ne(SysOrgDO::getId, excludedId).build();
        return sysOrgMapper.exists(wrapper);
    }

    @Override
    public boolean existsChildByParentIds(Collection<Long> parentIds) {
        if (ObjectUtils.isEmpty(parentIds)) {
            return false;
        }
        LambdaQueryWrapper<SysOrgDO> wrapper = QueryConditions.lambda(SysOrgDO.class)
            .inAlways(SysOrgDO::getParentId, parentIds).build();
        return sysOrgMapper.exists(wrapper);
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
        QueryConditions<SysOrgDO> query = includeChildren
            ? bySubtree(normalizedRootIds).select(SysOrgDO::getId, SysOrgDO::getAncestors)
            : QueryConditions.lambda(SysOrgDO.class).select(SysOrgDO::getId)
            .inAlways(SysOrgDO::getId, normalizedRootIds);
        LambdaQueryWrapper<SysOrgDO> wrapper = query
            .eqAlways(SysOrgDO::getStatus, CommonStatus.ENABLED.getCode()).build();
        return MaterializedPathSubtreeFilter.filterIds(sysOrgMapper.selectList(wrapper),
            normalizedRootIds, includeSelf, includeChildren, SysOrgDO::getId, SysOrgDO::getAncestors);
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
        QueryConditions<SysOrgDO> query = bySubtree(rootIds).select(SysOrgDO::getId, SysOrgDO::getAncestors);
        if (status != null) {
            query.eqAlways(SysOrgDO::getStatus, status.getCode());
        }
        LambdaQueryWrapper<SysOrgDO> wrapper = query.build();
        return MaterializedPathSubtreeFilter.filterIds(sysOrgMapper.selectList(wrapper),
            rootIds, false, true, SysOrgDO::getId, SysOrgDO::getAncestors);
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
        LambdaQueryWrapper<SysOrgDO> wrapper = bySubtree(normalizedRootIds)
            .select(SysOrgDO::getId, SysOrgDO::getAncestors).build();
        return MaterializedPathSubtreeFilter.filterIds(sysOrgMapper.selectList(wrapper),
            normalizedRootIds, true, true, SysOrgDO::getId, SysOrgDO::getAncestors);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public List<SysOrg> findSelfAndDescendants(Collection<Long> rootIds) {
        Set<Long> normalizedRootIds = MaterializedPathSubtreeFilter.normalizeRootIds(rootIds);
        if (normalizedRootIds.isEmpty()) {
            return List.of();
        }
        List<SysOrgDO> rows = sysOrgMapper.selectList(bySubtree(normalizedRootIds).build());
        Set<Long> matchedIds = MaterializedPathSubtreeFilter.filterIds(rows,
            normalizedRootIds, true, true, SysOrgDO::getId, SysOrgDO::getAncestors);
        return rows.stream().filter(row -> matchedIds.contains(row.getId())).map(sysOrgAssembler::toEntity).toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public boolean updateSubtreePaths(Collection<SysOrg> nodes) {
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
        LambdaQueryWrapper<SysOrgDO> wrapper = QueryConditions.lambda(SysOrgDO.class)
            .inAlways(SysOrgDO::getId, ids)
            .eqAlways(SysOrgDO::getStatus, CommonStatus.ENABLED.getCode())
            .build();
        return Math.toIntExact(sysOrgMapper.selectCount(wrapper));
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
        LambdaUpdateWrapper<SysOrgDO> wrapper = UpdateConditions.lambda(SysOrgDO.class)
            .in(SysOrgDO::getId, ids)
            .ne(SysOrgDO::getStatus, status.getCode())
            .set(SysOrgDO::getStatus, status.getCode())
            .setSql("version = version + 1")
            .build();
        return sysOrgMapper.update(null, wrapper);
    }

    @Override
    public boolean existsUserReferenceByOrgIds(Collection<Long> orgIds) {
        if (ObjectUtils.isEmpty(orgIds)) {
            return false;
        }
        LambdaQueryWrapper<SysUserOrgDO> wrapper = QueryConditions.lambda(SysUserOrgDO.class)
            .inAlways(SysUserOrgDO::getOrgId, orgIds).build();
        return sysUserOrgMapper.exists(wrapper);
    }

    @Override
    public RPage<SysOrgVO> findPage(SysOrgQueryDTO queryDTO) {
        LambdaQueryWrapper<SysOrgDO> wrapper = byQuery(queryDTO).orderByAsc(SysOrgDO::getSort).build();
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
    private QueryConditions<SysOrgDO> bySubtree(Collection<Long> rootIds) {
        return QueryConditions.lambda(SysOrgDO.class)
            .subtree(SysOrgDO::getId, SysOrgDO::getAncestors, rootIds);
    }

    /**
     * 组装组织列表与树共用的筛选条件，排序由调用方追加
     *
     * @param queryDTO 组织查询条件
     * @return {@link QueryConditions} 尚未排序的条件构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private QueryConditions<SysOrgDO> byQuery(SysOrgQueryDTO queryDTO) {
        return QueryConditions.lambda(SysOrgDO.class)
            // 平台身份下租户拦截器不追加条件，组织树、分页和选项都要显式限定当前工作区
            .workspace(SysOrgDO::getTenantId, UserContextHolder.tenantId())
            .like(SysOrgDO::getName, queryDTO.getName())
            .like(SysOrgDO::getCode, queryDTO.getCode())
            .eq(SysOrgDO::getOrgType, queryDTO.getOrgType())
            .eq(SysOrgDO::getStatus, queryDTO.getStatus());
    }

    /**
     * 将组织平铺数据组装为树，缺少父节点的记录按根节点处理
     *
     * @param dataObjects 组织数据
     * @return {@link List} 组织树根节点
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private List<SysOrgTreeVO> buildTree(List<SysOrgDO> dataObjects) {
        List<SysOrgTreeVO> nodes = dataObjects.stream().map(sysOrgAssembler::toTreeVO).toList();
        return FlatTreeBuilder.build(nodes, FlatTreeBuilder.ROOT_PARENT_ID,
            SysOrgTreeVO::getId, SysOrgTreeVO::getParentId, SysOrgTreeVO::getChildren);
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
        QueryConditions<SysOrgDO> conditions = QueryConditions.lambda(SysOrgDO.class)
            .select(SysOrgDO::getId)
            .inAlways(SysOrgDO::getId, ids)
            .eqAlways(SysOrgDO::getStatus, CommonStatus.ENABLED.getCode());
        if (tenantId == null) {
            conditions.isNull(SysOrgDO::getTenantId);
        } else {
            conditions.eqAlways(SysOrgDO::getTenantId, tenantId);
        }
        return sysOrgMapper.selectList(conditions.build()).stream().map(SysOrgDO::getId).toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public int countByIds(Collection<Long> ids) {
        if (ObjectUtils.isEmpty(ids)) {
            return 0;
        }
        LambdaQueryWrapper<SysOrgDO> wrapper = QueryConditions.lambda(SysOrgDO.class)
            .inAlways(SysOrgDO::getId, ids)
            .build();
        return Math.toIntExact(sysOrgMapper.selectCount(wrapper));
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
        LambdaQueryWrapper<SysOrgDO> wrapper = QueryConditions.lambda(SysOrgDO.class)
            .select(SysOrgDO::getCode)
            .eqAlways(SysOrgDO::getId, id)
            .build();
        SysOrgDO row = sysOrgMapper.selectOne(wrapper);
        return row == null ? null : row.getCode();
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
        LambdaQueryWrapper<SysOrgDO> wrapper = QueryConditions.lambda(SysOrgDO.class)
            .select(SysOrgDO::getId, SysOrgDO::getName)
            .inAlways(SysOrgDO::getId, ids)
            .workspace(SysOrgDO::getTenantId, tenantId)
            .build();
        return sysOrgMapper.selectList(wrapper).stream()
            .collect(Collectors.toMap(SysOrgDO::getId, SysOrgDO::getName, (existing, _) -> existing));
    }
}
