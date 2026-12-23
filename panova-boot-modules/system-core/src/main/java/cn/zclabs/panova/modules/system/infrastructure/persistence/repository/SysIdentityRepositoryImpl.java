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
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.infrastructure.persistence.repository.AbstractRepositoryImpl;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.application.assembler.SysIdentityAssembler;
import cn.zclabs.panova.modules.system.application.dto.identity.SysIdentityQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.identity.SysIdentityVO;
import cn.zclabs.panova.modules.system.domain.entity.SysIdentity;
import cn.zclabs.panova.modules.system.domain.repository.SysIdentityRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysIdentityDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysIdentityMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * 登录身份仓储实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
@Repository
@RequiredArgsConstructor
public class SysIdentityRepositoryImpl
    extends AbstractRepositoryImpl<SysIdentity, SysIdentityVO, SysIdentityQueryDTO, SysIdentityDO, SysIdentityMapper>
    implements SysIdentityRepository {

    private final SysIdentityMapper sysIdentityMapper;

    private final SysIdentityAssembler sysIdentityAssembler;

    @Override
    protected SysIdentityMapper mapper() {
        return sysIdentityMapper;
    }

    @Override
    protected SysIdentityAssembler assembler() {
        return sysIdentityAssembler;
    }

    @Override
    public SysIdentity findByTypeAndIdentifier(IdentityType identityType, String identifier) {
        if (identityType == null || StringUtils.isBlank(identifier)) {
            return null;
        }
        LambdaQueryWrapper<SysIdentityDO> wrapper = QueryConditions.lambda(SysIdentityDO.class)
            .eqAlways(SysIdentityDO::getIdentityType, identityType.getCode())
            .eqAlways(SysIdentityDO::getIdentifier, identifier)
            .build();
        return sysIdentityAssembler.toEntity(sysIdentityMapper.selectOne(wrapper));
    }

    @Override
    public SysIdentity findVerifiedByTypeAndIdentifier(IdentityType identityType, String identifier) {
        if (identityType == null || StringUtils.isBlank(identifier)) {
            return null;
        }
        // 表里正常只有已验证的身份，这个条件防止数据被手工改动后绕过验证
        LambdaQueryWrapper<SysIdentityDO> wrapper = QueryConditions.lambda(SysIdentityDO.class)
            .eqAlways(SysIdentityDO::getIdentityType, identityType.getCode())
            .eqAlways(SysIdentityDO::getIdentifier, identifier)
            .eqAlways(SysIdentityDO::getVerifiedFlag, FlagUtils.toValue(true))
            .build();
        return sysIdentityAssembler.toEntity(sysIdentityMapper.selectOne(wrapper));
    }

    @Override
    public SysIdentity findByUserIdAndType(Long userId, IdentityType identityType) {
        if (userId == null || identityType == null) {
            return null;
        }
        LambdaQueryWrapper<SysIdentityDO> wrapper = QueryConditions.lambda(SysIdentityDO.class)
            .eqAlways(SysIdentityDO::getUserId, userId)
            .eqAlways(SysIdentityDO::getIdentityType, identityType.getCode())
            .build();
        return sysIdentityAssembler.toEntity(sysIdentityMapper.selectOne(wrapper));
    }

    @Override
    public SysIdentity findVerifiedByUserIdAndType(Long userId, IdentityType identityType) {
        if (userId == null || identityType == null) {
            return null;
        }
        LambdaQueryWrapper<SysIdentityDO> wrapper = QueryConditions.lambda(SysIdentityDO.class)
            .eqAlways(SysIdentityDO::getUserId, userId)
            .eqAlways(SysIdentityDO::getIdentityType, identityType.getCode())
            .eqAlways(SysIdentityDO::getVerifiedFlag, FlagUtils.toValue(true))
            .build();
        return sysIdentityAssembler.toEntity(sysIdentityMapper.selectOne(wrapper));
    }

    @Override
    public List<SysIdentity> findVerifiedByUserIds(Collection<Long> userIds, Collection<IdentityType> identityTypes) {
        if (ObjectUtils.isEmpty(userIds) || ObjectUtils.isEmpty(identityTypes)) {
            return List.of();
        }
        LambdaQueryWrapper<SysIdentityDO> wrapper = QueryConditions.lambda(SysIdentityDO.class)
            .inAlways(SysIdentityDO::getUserId, userIds)
            .inAlways(SysIdentityDO::getIdentityType, identityTypes.stream().map(IdentityType::getCode).toList())
            .eqAlways(SysIdentityDO::getVerifiedFlag, FlagUtils.toValue(true))
            .build();
        return sysIdentityMapper.selectList(wrapper).stream().map(sysIdentityAssembler::toEntity).toList();
    }

    @Override
    public List<SysIdentity> findEnabledVerifiedByUserIds(Collection<Long> userIds, Collection<IdentityType> identityTypes) {
        if (ObjectUtils.isEmpty(userIds) || ObjectUtils.isEmpty(identityTypes)) {
            return List.of();
        }
        LambdaQueryWrapper<SysIdentityDO> wrapper = QueryConditions.lambda(SysIdentityDO.class)
            .inAlways(SysIdentityDO::getUserId, userIds)
            .inAlways(SysIdentityDO::getIdentityType, identityTypes.stream().map(IdentityType::getCode).toList())
            .eqAlways(SysIdentityDO::getVerifiedFlag, FlagUtils.toValue(true))
            .eqAlways(SysIdentityDO::getStatus, CommonStatus.ENABLED.getCode())
            .build();
        return sysIdentityMapper.selectList(wrapper).stream().map(sysIdentityAssembler::toEntity).toList();
    }

    @Override
    public List<SysIdentity> findByUserId(Long userId) {
        if (userId == null) {
            return List.of();
        }
        LambdaQueryWrapper<SysIdentityDO> wrapper = QueryConditions.lambda(SysIdentityDO.class)
            .eqAlways(SysIdentityDO::getUserId, userId)
            .orderByAsc(SysIdentityDO::getCreatedAt)
            .build();
        return sysIdentityMapper.selectList(wrapper).stream().map(sysIdentityAssembler::toEntity).toList();
    }

    @Override
    public long countByUserId(Long userId) {
        if (userId == null) {
            return 0L;
        }
        LambdaQueryWrapper<SysIdentityDO> wrapper = QueryConditions.lambda(SysIdentityDO.class)
            .eqAlways(SysIdentityDO::getUserId, userId)
            .build();
        return sysIdentityMapper.selectCount(wrapper);
    }

    @Override
    public boolean existsByTypeAndIdentifier(IdentityType identityType, String identifier) {
        if (identityType == null || StringUtils.isBlank(identifier)) {
            return false;
        }
        LambdaQueryWrapper<SysIdentityDO> wrapper = QueryConditions.lambda(SysIdentityDO.class)
            .eqAlways(SysIdentityDO::getIdentityType, identityType.getCode())
            .build();
        // 账号唯一性忽略大小写，邮箱和手机号写入前已统一格式，按原值比较
        if (identityType == IdentityType.ACCOUNT) {
            wrapper.apply("LOWER(identifier) = LOWER({0})", identifier);
        } else {
            wrapper.eq(SysIdentityDO::getIdentifier, identifier);
        }
        return sysIdentityMapper.exists(wrapper);
    }

    @Override
    public void removeByUserIds(Collection<Long> userIds) {
        if (ObjectUtils.isEmpty(userIds)) {
            return;
        }
        // 按主键批量逻辑删除，保证防全表更新拦截器放行并回填删除审计字段
        LambdaQueryWrapper<SysIdentityDO> wrapper = QueryConditions.lambda(SysIdentityDO.class)
            .select(SysIdentityDO::getId)
            .inAlways(SysIdentityDO::getUserId, userIds)
            .build();
        List<Long> identityIds = sysIdentityMapper.selectList(wrapper).stream()
            .map(SysIdentityDO::getId)
            .toList();
        if (identityIds.isEmpty()) {
            return;
        }
        sysIdentityMapper.deleteByIds(identityIds);
    }

    @Override
    public RPage<SysIdentityVO> findPage(SysIdentityQueryDTO queryDTO) {
        LambdaQueryWrapper<SysIdentityDO> wrapper = QueryConditions.lambda(SysIdentityDO.class)
            .eq(SysIdentityDO::getUserId, queryDTO.getUserId())
            .eq(SysIdentityDO::getIdentityType, queryDTO.getIdentityType())
            .likeRight(SysIdentityDO::getIdentifier, queryDTO.getIdentifier())
            .eq(SysIdentityDO::getStatus, queryDTO.getStatus())
            .orderByDesc(SysIdentityDO::getCreatedAt)
            .build();
        return findPage(queryDTO, wrapper);
    }
}
