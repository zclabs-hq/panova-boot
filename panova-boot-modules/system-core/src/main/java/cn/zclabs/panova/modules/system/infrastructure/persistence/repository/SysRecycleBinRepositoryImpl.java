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
import cn.zclabs.panova.infrastructure.datascope.DataScopeOwnershipBuilder;
import cn.zclabs.panova.infrastructure.persistence.mybatis.PageSupport;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.modules.system.api.enums.RecycleBinStatus;
import cn.zclabs.panova.modules.system.application.assembler.SysRecycleBinAssembler;
import cn.zclabs.panova.modules.system.application.dto.recyclebin.SysRecycleBinQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.recyclebin.SysRecycleBinVO;
import cn.zclabs.panova.modules.system.domain.entity.SysRecycleBin;
import cn.zclabs.panova.modules.system.domain.repository.SysRecycleBinRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysRecycleBinDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysRecycleBinMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * 通用回收站仓储实现，显式按工作区隔离平台与租户记录
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Repository
@RequiredArgsConstructor
public class SysRecycleBinRepositoryImpl implements SysRecycleBinRepository {

    private final SysRecycleBinMapper sysRecycleBinMapper;

    private final SysRecycleBinAssembler sysRecycleBinAssembler;

    @Override
    public void save(SysRecycleBin record) {
        SysRecycleBinDO dataObject = sysRecycleBinAssembler.toDO(record);
        sysRecycleBinMapper.insert(dataObject);
        record.setId(dataObject.getId());
        record.setVersion(dataObject.getVersion());
    }

    @Override
    public boolean update(SysRecycleBin record) {
        return sysRecycleBinMapper.updateById(sysRecycleBinAssembler.toDO(record)) > 0;
    }

    @Override
    public SysRecycleBin findRecyclableByBiz(Long tenantId, String bizType, Long bizId) {
        LambdaQueryWrapper<SysRecycleBinDO> wrapper = workspaceConditions(tenantId)
            .eqAlways(SysRecycleBinDO::getBizType, bizType)
            .eqAlways(SysRecycleBinDO::getBizId, bizId)
            .eqAlways(SysRecycleBinDO::getStatus, RecycleBinStatus.RECYCLABLE.getCode())
            .orderByDesc(SysRecycleBinDO::getId)
            .build()
            .last("LIMIT 1");
        return sysRecycleBinAssembler.toEntity(sysRecycleBinMapper.selectOne(wrapper));
    }

    @Override
    public SysRecycleBin findByWorkspaceAndId(Long tenantId, Long id) {
        return sysRecycleBinAssembler.toEntity(sysRecycleBinMapper.selectByWorkspaceAndId(tenantId, id));
    }

    @Override
    public RPage<SysRecycleBinVO> findPage(Long tenantId, SysRecycleBinQueryDTO queryDTO, Visibility visibility) {
        if (visibility != null && visibility.isEmpty()) {
            return RPage.of(queryDTO.normalizedPageNo(), queryDTO.normalizedPageSize(), 0, List.of());
        }

        QueryConditions<SysRecycleBinDO> conditions = workspaceConditions(tenantId)
            .eq(SysRecycleBinDO::getBizType, StringUtils.trimToNull(queryDTO.getBizType()))
            .like(SysRecycleBinDO::getDeletedByName, StringUtils.trimToNull(queryDTO.getDeletedByName()))
            .eq(SysRecycleBinDO::getStatus, queryDTO.getStatus());

        String keyword = StringUtils.trimToNull(queryDTO.getKeyword());
        if (StringUtils.isNotBlank(keyword)) {
            conditions.and(nested -> nested.likeAlways(SysRecycleBinDO::getBizNo, keyword)
                .or()
                .likeAlways(SysRecycleBinDO::getBizTitle, keyword));
        }
        if (visibility != null && !visibility.unrestricted()) {
            appendVisibilityConditions(conditions, visibility);
        }

        LambdaQueryWrapper<SysRecycleBinDO> wrapper = conditions
            .orderByDesc(SysRecycleBinDO::getDeletedAt, SysRecycleBinDO::getId)
            .build();
        IPage<SysRecycleBinDO> page = sysRecycleBinMapper.selectPage(PageSupport.toPage(queryDTO), wrapper);
        return PageSupport.toResult(page).map(sysRecycleBinAssembler::toVO);
    }

    /**
     * 按查看人在各业务类型上的数据范围追加 SQL 过滤条件
     *
     * @param conditions 主查询条件构造器
     * @param visibility 当前查看人的回收站可见规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static void appendVisibilityConditions(QueryConditions<SysRecycleBinDO> conditions,
                                                   Visibility visibility) {
        conditions.and(group -> {
            boolean first = true;
            for (Map.Entry<String, DataScopeOwnershipBuilder.AllowedOwnership> entry : visibility.rulesByBizType().entrySet()) {
                if (!first) {
                    group.or();
                }
                first = false;
                String bizType = entry.getKey();
                DataScopeOwnershipBuilder.AllowedOwnership ownership = entry.getValue();
                group.and(bizGroup -> {
                    bizGroup.eqAlways(SysRecycleBinDO::getBizType, bizType);
                    if (!ownership.unrestricted()) {
                        bizGroup.and(ownerGroup -> appendOwnershipConditions(ownerGroup, ownership));
                    }
                });
            }
        });
    }

    /**
     * 为单一业务类型拼接删除人、组织与部门归属过滤条件，各维度按 OR 匹配
     *
     * @param ownerGroup 归属过滤子分组
     * @param ownership  该业务类型对应的允许归属集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static void appendOwnershipConditions(QueryConditions<SysRecycleBinDO> ownerGroup,
                                                  DataScopeOwnershipBuilder.AllowedOwnership ownership) {
        boolean hasCondition = false;
        if (!ownership.ownerIds().isEmpty()) {
            ownerGroup.inAlways(SysRecycleBinDO::getDeletedBy, ownership.ownerIds());
            hasCondition = true;
        }
        if (!ownership.orgIds().isEmpty()) {
            if (hasCondition) {
                ownerGroup.or();
            }
            ownerGroup.inAlways(SysRecycleBinDO::getOrgId, ownership.orgIds());
            hasCondition = true;
        }
        if (!ownership.deptIds().isEmpty()) {
            if (hasCondition) {
                ownerGroup.or();
            }
            ownerGroup.inAlways(SysRecycleBinDO::getDeptId, ownership.deptIds());
            hasCondition = true;
        }
        if (!hasCondition) {
            ownerGroup.eqAlways(SysRecycleBinDO::getId, -1L);
        }
    }

    @Override
    public List<SysRecycleBin> findExpiredBatch(Instant now, long afterId, int limit) {
        return sysRecycleBinMapper.selectExpiredBatch(RecycleBinStatus.RECYCLABLE.getCode(), now, afterId, limit)
            .stream()
            .map(sysRecycleBinAssembler::toEntity)
            .toList();
    }

    /**
     * 构造当前工作区的租户过滤条件：平台后台限定 {@code tenant_id IS NULL}，租户工作区限定 {@code tenant_id = ?}
     *
     * @param tenantId 租户 ID，平台后台为 {@code null}
     * @return {@link QueryConditions} 查询条件构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static QueryConditions<SysRecycleBinDO> workspaceConditions(Long tenantId) {
        QueryConditions<SysRecycleBinDO> conditions = QueryConditions.lambda(SysRecycleBinDO.class);
        if (tenantId == null) {
            return conditions.isNull(SysRecycleBinDO::getTenantId);
        }
        return conditions.eqAlways(SysRecycleBinDO::getTenantId, tenantId);
    }
}
