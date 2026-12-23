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
import cn.zclabs.panova.infrastructure.persistence.mybatis.PageSupport;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.infrastructure.persistence.mybatis.UpdateConditions;
import cn.zclabs.panova.infrastructure.persistence.repository.AbstractRepositoryImpl;
import cn.zclabs.panova.modules.system.api.enums.RoleCode;
import cn.zclabs.panova.modules.system.application.assembler.SysTenantUserAssembler;
import cn.zclabs.panova.modules.system.application.dto.tenant.SysTenantUserProfileQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.tenant.SysTenantUserQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantUserProfileVO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantUserVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTenantUser;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantUserRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysTenantUserDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysTenantUserMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * 租户成员仓储实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Repository
@RequiredArgsConstructor
public class SysTenantUserRepositoryImpl
    extends AbstractRepositoryImpl<SysTenantUser, SysTenantUserVO, SysTenantUserQueryDTO, SysTenantUserDO, SysTenantUserMapper>
    implements SysTenantUserRepository {

    private final SysTenantUserMapper sysTenantUserMapper;

    private final SysTenantUserAssembler sysTenantUserAssembler;

    @Override
    protected SysTenantUserMapper mapper() {
        return sysTenantUserMapper;
    }

    @Override
    protected SysTenantUserAssembler assembler() {
        return sysTenantUserAssembler;
    }

    @Override
    public List<SysTenantUser> findActiveByUserId(Long userId) {
        if (userId == null) {
            return List.of();
        }
        LambdaQueryWrapper<SysTenantUserDO> wrapper = QueryConditions.lambda(SysTenantUserDO.class)
            .eqAlways(SysTenantUserDO::getUserId, userId)
            .eqAlways(SysTenantUserDO::getStatus, CommonStatus.ENABLED.getCode())
            .orderByAsc(SysTenantUserDO::getTenantId)
            .build();
        return findEntityList(wrapper);
    }

    @Override
    public SysTenantUser findByTenantIdAndUserId(Long tenantId, Long userId) {
        if (tenantId == null || userId == null) {
            return null;
        }
        LambdaQueryWrapper<SysTenantUserDO> wrapper = QueryConditions.lambda(SysTenantUserDO.class)
            .eqAlways(SysTenantUserDO::getTenantId, tenantId)
            .eqAlways(SysTenantUserDO::getUserId, userId)
            .build();
        return sysTenantUserAssembler.toEntity(sysTenantUserMapper.selectOne(wrapper));
    }

    @Override
    public boolean existsByTenantIdAndUserId(Long tenantId, Long userId) {
        if (tenantId == null || userId == null) {
            return false;
        }
        LambdaQueryWrapper<SysTenantUserDO> wrapper = QueryConditions.lambda(SysTenantUserDO.class)
            .eqAlways(SysTenantUserDO::getTenantId, tenantId)
            .eqAlways(SysTenantUserDO::getUserId, userId)
            .build();
        return sysTenantUserMapper.exists(wrapper);
    }

    @Override
    public long countActiveByTenantId(Long tenantId) {
        if (tenantId == null) {
            return 0L;
        }
        LambdaQueryWrapper<SysTenantUserDO> wrapper = QueryConditions.lambda(SysTenantUserDO.class)
            .eqAlways(SysTenantUserDO::getTenantId, tenantId)
            .eqAlways(SysTenantUserDO::getStatus, CommonStatus.ENABLED.getCode())
            .build();
        return sysTenantUserMapper.selectCount(wrapper);
    }

    @Override
    public List<Long> findActiveUserIdsByTenantIdAndUserIds(Long tenantId, Collection<Long> userIds) {
        if (tenantId == null || ObjectUtils.isEmpty(userIds)) {
            return List.of();
        }
        LambdaQueryWrapper<SysTenantUserDO> wrapper = QueryConditions.lambda(SysTenantUserDO.class)
            .eqAlways(SysTenantUserDO::getTenantId, tenantId)
            .eqAlways(SysTenantUserDO::getStatus, CommonStatus.ENABLED.getCode())
            .inAlways(SysTenantUserDO::getUserId, userIds)
            .build();
        return sysTenantUserMapper.selectList(wrapper).stream().map(SysTenantUserDO::getUserId).distinct().toList();
    }

    @Override
    public List<Long> findUserIdsByTenantIdAndUserIds(Long tenantId, Collection<Long> userIds) {
        return findByTenantIdAndUserIds(tenantId, userIds).stream().map(SysTenantUser::getUserId).distinct().toList();
    }

    @Override
    public List<SysTenantUser> findByTenantIdAndUserIds(Long tenantId, Collection<Long> userIds) {
        if (tenantId == null || ObjectUtils.isEmpty(userIds)) {
            return List.of();
        }
        LambdaQueryWrapper<SysTenantUserDO> wrapper = QueryConditions.lambda(SysTenantUserDO.class)
            .eqAlways(SysTenantUserDO::getTenantId, tenantId)
            .inAlways(SysTenantUserDO::getUserId, userIds)
            .build();
        return findEntityList(wrapper);
    }

    @Override
    public RPage<SysTenantUserVO> findPage(SysTenantUserQueryDTO queryDTO) {
        LambdaQueryWrapper<SysTenantUserDO> wrapper = QueryConditions.lambda(SysTenantUserDO.class)
            .eq(SysTenantUserDO::getTenantId, queryDTO.getTenantId())
            .eq(SysTenantUserDO::getUserId, queryDTO.getUserId())
            .eq(SysTenantUserDO::getStatus, queryDTO.getStatus())
            .orderByDesc(SysTenantUserDO::getCreatedAt)
            .build();
        return findPage(queryDTO, wrapper);
    }

    @Override
    public RPage<SysTenantUserProfileVO> findUserProfilePage(SysTenantUserProfileQueryDTO queryDTO, Long tenantId) {
        IPage<SysTenantUserProfileVO> page = PageSupport.toPage(queryDTO);
        IPage<SysTenantUserProfileVO> profilePage = sysTenantUserMapper.selectUserProfilePage(page, queryDTO, tenantId);
        return PageSupport.toResult(profilePage);
    }

    @Override
    public boolean incrementVersion(Long memberId, Long tenantId, Integer expectedVersion) {
        if (memberId == null || tenantId == null || expectedVersion == null) {
            return false;
        }
        var wrapper = UpdateConditions.lambda(SysTenantUserDO.class)
            .eq(SysTenantUserDO::getId, memberId)
            .eq(SysTenantUserDO::getTenantId, tenantId)
            .eq(SysTenantUserDO::getVersion, expectedVersion)
            .setSql("version = version + 1")
            .setUpdateAudit()
            .build();
        return sysTenantUserMapper.update(null, wrapper) == 1;
    }

    @Override
    public boolean incrementVersionByTenantAndUser(Long tenantId, Long userId) {
        if (tenantId == null || userId == null) {
            return false;
        }
        var wrapper = UpdateConditions.lambda(SysTenantUserDO.class)
            .eq(SysTenantUserDO::getTenantId, tenantId)
            .eq(SysTenantUserDO::getUserId, userId)
            .setSql("version = version + 1")
            .setUpdateAudit()
            .build();
        return sysTenantUserMapper.update(null, wrapper) == 1;
    }

    @Override
    public List<Long> findActiveAdminUserIds(Long tenantId) {
        return sysTenantUserMapper.selectActiveAdminUserIds(tenantId, RoleCode.TENANT_ADMIN.getCode());
    }
}
