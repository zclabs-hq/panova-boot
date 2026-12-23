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
import cn.zclabs.panova.infrastructure.persistence.mybatis.PageSupport;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.infrastructure.persistence.mybatis.UpdateConditions;
import cn.zclabs.panova.infrastructure.persistence.repository.AbstractRepositoryImpl;
import cn.zclabs.panova.modules.system.application.assembler.SysCustomFieldDefAssembler;
import cn.zclabs.panova.modules.system.application.dto.customfield.SysCustomFieldDefQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.customfield.SysCustomFieldDefVO;
import cn.zclabs.panova.modules.system.domain.entity.SysCustomFieldDef;
import cn.zclabs.panova.modules.system.domain.repository.SysCustomFieldDefRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysCustomFieldDefDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysCustomFieldDefMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * 租户自定义字段定义仓储实现，租户条件由默认租户拦截器追加
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Repository
@RequiredArgsConstructor
public class SysCustomFieldDefRepositoryImpl
    extends AbstractRepositoryImpl<SysCustomFieldDef, SysCustomFieldDefVO, SysCustomFieldDefQueryDTO,
    SysCustomFieldDefDO, SysCustomFieldDefMapper>
    implements SysCustomFieldDefRepository {

    private final SysCustomFieldDefMapper sysCustomFieldDefMapper;

    private final SysCustomFieldDefAssembler sysCustomFieldDefAssembler;

    @Override
    protected SysCustomFieldDefMapper mapper() {
        return sysCustomFieldDefMapper;
    }

    @Override
    protected SysCustomFieldDefAssembler assembler() {
        return sysCustomFieldDefAssembler;
    }

    @Override
    public RPage<SysCustomFieldDefVO> findPage(SysCustomFieldDefQueryDTO queryDTO) {
        String fieldType = queryDTO.getFieldType() == null ? null : queryDTO.getFieldType().name();
        LambdaQueryWrapper<SysCustomFieldDefDO> wrapper = QueryConditions.lambda(SysCustomFieldDefDO.class)
            .eq(SysCustomFieldDefDO::getEntityCode, queryDTO.getEntityCode())
            .like(SysCustomFieldDefDO::getFieldKey, queryDTO.getFieldKey())
            .like(SysCustomFieldDefDO::getLabel, queryDTO.getLabel())
            .eq(SysCustomFieldDefDO::getFieldType, fieldType)
            .eq(SysCustomFieldDefDO::getStatus, queryDTO.getStatus())
            .orderByAsc(SysCustomFieldDefDO::getEntityCode)
            .orderByAsc(SysCustomFieldDefDO::getSort)
            .orderByAsc(SysCustomFieldDefDO::getId)
            .build();
        IPage<SysCustomFieldDefDO> page = sysCustomFieldDefMapper.selectPage(PageSupport.toPage(queryDTO), wrapper);
        return PageSupport.toResult(page, sysCustomFieldDefAssembler::toVO);
    }

    @Override
    public boolean existsByEntityCodeAndFieldKey(String entityCode, String fieldKey) {
        LambdaQueryWrapper<SysCustomFieldDefDO> wrapper = QueryConditions.lambda(SysCustomFieldDefDO.class)
            .eqAlways(SysCustomFieldDefDO::getEntityCode, entityCode)
            .eqAlways(SysCustomFieldDefDO::getFieldKey, fieldKey)
            .build();
        return sysCustomFieldDefMapper.selectCount(wrapper) > 0;
    }

    @Override
    public List<SysCustomFieldDef> findEnabledByEntityCode(String entityCode) {
        LambdaQueryWrapper<SysCustomFieldDefDO> wrapper = QueryConditions.lambda(SysCustomFieldDefDO.class)
            .eqAlways(SysCustomFieldDefDO::getEntityCode, entityCode)
            .eqAlways(SysCustomFieldDefDO::getStatus, CommonStatus.ENABLED.getCode())
            .orderByAsc(SysCustomFieldDefDO::getSort)
            .orderByAsc(SysCustomFieldDefDO::getId)
            .build();
        return sysCustomFieldDefAssembler.toEntityList(sysCustomFieldDefMapper.selectList(wrapper));
    }

    @Override
    public List<SysCustomFieldDef> findControlledEnabledByEntityCodes(Collection<String> entityCodes) {
        if (ObjectUtils.isEmpty(entityCodes)) {
            return List.of();
        }
        LambdaQueryWrapper<SysCustomFieldDefDO> wrapper = QueryConditions.lambda(SysCustomFieldDefDO.class)
            .inAlways(SysCustomFieldDefDO::getEntityCode, entityCodes)
            .eqAlways(SysCustomFieldDefDO::getStatus, CommonStatus.ENABLED.getCode())
            .eqAlways(SysCustomFieldDefDO::getPermissionControlled, Boolean.TRUE)
            .orderByAsc(SysCustomFieldDefDO::getEntityCode)
            .orderByAsc(SysCustomFieldDefDO::getSort)
            .orderByAsc(SysCustomFieldDefDO::getId)
            .build();
        return sysCustomFieldDefAssembler.toEntityList(sysCustomFieldDefMapper.selectList(wrapper));
    }

    @Override
    public boolean updateStatusByVersion(Long id, Integer status, Integer expectedVersion) {
        LambdaUpdateWrapper<SysCustomFieldDefDO> wrapper = UpdateConditions.lambda(SysCustomFieldDefDO.class)
            .eq(SysCustomFieldDefDO::getId, id)
            .eq(SysCustomFieldDefDO::getVersion, expectedVersion)
            .set(SysCustomFieldDefDO::getStatus, status)
            .setSql("version = version + 1")
            .setUpdateAudit()
            .build();
        return sysCustomFieldDefMapper.update(null, wrapper) == 1;
    }

    @Override
    public boolean removeByIdAndVersion(Long id, Integer expectedVersion) {
        LambdaUpdateWrapper<SysCustomFieldDefDO> wrapper = UpdateConditions.lambda(SysCustomFieldDefDO.class)
            .eq(SysCustomFieldDefDO::getId, id)
            .eq(SysCustomFieldDefDO::getVersion, expectedVersion)
            .set(SysCustomFieldDefDO::getDeleted, FlagUtils.toValue(true))
            .setSql("version = version + 1")
            .setUpdateAudit()
            .build();
        return sysCustomFieldDefMapper.update(null, wrapper) == 1;
    }
}
