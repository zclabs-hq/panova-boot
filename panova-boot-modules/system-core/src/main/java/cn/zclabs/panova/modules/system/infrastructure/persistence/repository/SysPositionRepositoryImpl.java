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

import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.infrastructure.persistence.mybatis.UpdateConditions;
import cn.zclabs.panova.infrastructure.persistence.repository.AbstractRepositoryImpl;
import cn.zclabs.panova.modules.system.application.assembler.SysPositionAssembler;
import cn.zclabs.panova.modules.system.application.dto.position.SysPositionQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.position.SysPositionVO;
import cn.zclabs.panova.modules.system.domain.entity.SysPosition;
import cn.zclabs.panova.modules.system.domain.repository.SysPositionRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysPositionDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysUserPositionDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysPositionMapper;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysUserPositionMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 岗位仓储实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Repository
@RequiredArgsConstructor
public class SysPositionRepositoryImpl
    extends AbstractRepositoryImpl<SysPosition, SysPositionVO, SysPositionQueryDTO, SysPositionDO, SysPositionMapper>
    implements SysPositionRepository {

    private final SysPositionMapper sysPositionMapper;
    private final SysUserPositionMapper sysUserPositionMapper;

    private final SysPositionAssembler sysPositionAssembler;

    @Override
    protected SysPositionMapper mapper() {
        return sysPositionMapper;
    }

    @Override
    protected SysPositionAssembler assembler() {
        return sysPositionAssembler;
    }

    @Override
    public List<SysPositionVO> findAll() {
        LambdaQueryWrapper<SysPositionDO> wrapper = QueryConditions.lambda(SysPositionDO.class)
            .orderByAsc(SysPositionDO::getSort).build();
        return findVOList(wrapper);
    }

    @Override
    public RPage<SysPositionVO> findPage(SysPositionQueryDTO queryDTO) {
        LambdaQueryWrapper<SysPositionDO> wrapper = QueryConditions.lambda(SysPositionDO.class)
            .like(SysPositionDO::getName, queryDTO.getName()).eq(SysPositionDO::getStatus, queryDTO.getStatus())
            .orderByAsc(SysPositionDO::getSort).build();
        return findPage(queryDTO, wrapper);
    }

    @Override
    public boolean existsUserReferenceByPositionIds(Collection<Long> positionIds) {
        if (ObjectUtils.isEmpty(positionIds)) {
            return false;
        }
        LambdaQueryWrapper<SysUserPositionDO> wrapper = QueryConditions.lambda(SysUserPositionDO.class)
            .inAlways(SysUserPositionDO::getPositionId, positionIds).build();
        return sysUserPositionMapper.exists(wrapper);
    }


    @Override
    public Map<Long, SysPositionVO> findUniqueVOMapByIds(Collection<Long> ids) {
        return findVOByIds(ids).stream()
            .collect(Collectors.toMap(SysPositionVO::getId, Function.identity()));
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
        QueryConditions<SysPositionDO> conditions = QueryConditions.lambda(SysPositionDO.class)
            .select(SysPositionDO::getId)
            .inAlways(SysPositionDO::getId, ids)
            .eqAlways(SysPositionDO::getStatus, CommonStatus.ENABLED.getCode());
        if (tenantId == null) {
            conditions.isNull(SysPositionDO::getTenantId);
        } else {
            conditions.eqAlways(SysPositionDO::getTenantId, tenantId);
        }
        return sysPositionMapper.selectList(conditions.build()).stream().map(SysPositionDO::getId).toList();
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
        LambdaQueryWrapper<SysPositionDO> wrapper = QueryConditions.lambda(SysPositionDO.class)
            .inAlways(SysPositionDO::getId, ids)
            .build();
        return Math.toIntExact(sysPositionMapper.selectCount(wrapper));
    }

    @Override
    public boolean incrementVersions(Collection<Long> positionIds, Long tenantId) {
        if (ObjectUtils.isEmpty(positionIds)) {
            return true;
        }
        List<Long> sortedIds = positionIds.stream().filter(Objects::nonNull).distinct().sorted().toList();
        for (Long positionId : sortedIds) {
            var wrapper = UpdateConditions.lambda(SysPositionDO.class)
                .eq(SysPositionDO::getId, positionId)
                .workspace(SysPositionDO::getTenantId, tenantId)
                .setSql("version = version + 1")
                .setUpdateAudit()
                .build();
            if (sysPositionMapper.update(null, wrapper) != 1) {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean incrementVersion(Long positionId, Long tenantId, Integer expectedVersion) {
        if (positionId == null || expectedVersion == null) {
            return false;
        }
        var wrapper = UpdateConditions.lambda(SysPositionDO.class)
            .eq(SysPositionDO::getId, positionId)
            .workspace(SysPositionDO::getTenantId, tenantId)
            .eq(SysPositionDO::getVersion, expectedVersion)
            .setSql("version = version + 1")
            .setUpdateAudit()
            .build();
        return sysPositionMapper.update(null, wrapper) == 1;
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
        LambdaQueryWrapper<SysPositionDO> wrapper = QueryConditions.lambda(SysPositionDO.class)
            .select(SysPositionDO::getId, SysPositionDO::getName)
            .inAlways(SysPositionDO::getId, ids)
            .workspace(SysPositionDO::getTenantId, tenantId)
            .build();
        return sysPositionMapper.selectList(wrapper).stream()
            .collect(Collectors.toMap(SysPositionDO::getId, SysPositionDO::getName, (existing, _) -> existing));
    }
}
