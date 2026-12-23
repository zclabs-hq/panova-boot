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
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.infrastructure.persistence.repository.AbstractRepositoryImpl;
import cn.zclabs.panova.modules.system.application.assembler.SysTableFilterFieldAssembler;
import cn.zclabs.panova.modules.system.application.dto.table.filter.SysTableFilterFieldQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.table.filter.SysTableFilterFieldVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTableFilterField;
import cn.zclabs.panova.modules.system.domain.repository.SysTableFilterFieldRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysTableFilterFieldDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysTableFilterFieldMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * 筛选字段配置仓储实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-07
 */
@Repository
@RequiredArgsConstructor
public class SysTableFilterFieldRepositoryImpl extends
    AbstractRepositoryImpl<SysTableFilterField, SysTableFilterFieldVO, SysTableFilterFieldQueryDTO,
        SysTableFilterFieldDO, SysTableFilterFieldMapper> implements SysTableFilterFieldRepository {

    private final SysTableFilterFieldMapper sysTableFilterFieldMapper;

    private final SysTableFilterFieldAssembler sysTableFilterFieldAssembler;

    @Override
    protected SysTableFilterFieldMapper mapper() {
        return sysTableFilterFieldMapper;
    }

    @Override
    protected SysTableFilterFieldAssembler assembler() {
        return sysTableFilterFieldAssembler;
    }

    @Override
    public RPage<SysTableFilterFieldVO> findPage(SysTableFilterFieldQueryDTO queryDTO) {
        LambdaQueryWrapper<SysTableFilterFieldDO> wrapper = QueryConditions.lambda(SysTableFilterFieldDO.class)
            .eq(SysTableFilterFieldDO::getTableKey, queryDTO.getTableKey())
            .like(SysTableFilterFieldDO::getFieldName, queryDTO.getFieldName())
            .eq(SysTableFilterFieldDO::getFilterActive, queryDTO.getFilterActive())
            .orderByAsc(SysTableFilterFieldDO::getTableKey)
            .orderByAsc(SysTableFilterFieldDO::getDisplayOrder)
            .orderByAsc(SysTableFilterFieldDO::getId)
            .build();
        return findPage(queryDTO, wrapper);
    }

    @Override
    public List<SysTableFilterFieldVO> findEnabledByTableKey(String tableKey) {
        LambdaQueryWrapper<SysTableFilterFieldDO> wrapper = QueryConditions.lambda(SysTableFilterFieldDO.class)
            .eqAlways(SysTableFilterFieldDO::getTableKey, tableKey)
            .eqAlways(SysTableFilterFieldDO::getFilterActive, FlagUtils.toValue(true))
            .orderByAsc(SysTableFilterFieldDO::getDisplayOrder)
            .orderByAsc(SysTableFilterFieldDO::getId)
            .build();
        return findVOList(wrapper);
    }

    @Override
    public List<SysTableFilterFieldVO> findAllByTableKey(String tableKey) {
        LambdaQueryWrapper<SysTableFilterFieldDO> wrapper = QueryConditions.lambda(SysTableFilterFieldDO.class)
            .eqAlways(SysTableFilterFieldDO::getTableKey, tableKey)
            .orderByAsc(SysTableFilterFieldDO::getDisplayOrder)
            .orderByAsc(SysTableFilterFieldDO::getId)
            .build();
        return findVOList(wrapper);
    }

    @Override
    public SysTableFilterFieldVO findVOByIdentity(String tableKey, String fieldKey) {
        LambdaQueryWrapper<SysTableFilterFieldDO> wrapper = QueryConditions.lambda(SysTableFilterFieldDO.class)
            .eqAlways(SysTableFilterFieldDO::getTableKey, tableKey)
            .eqAlways(SysTableFilterFieldDO::getFieldKey, fieldKey)
            .build();
        return sysTableFilterFieldAssembler.toVO(sysTableFilterFieldMapper.selectOne(wrapper));
    }

    @Override
    public List<SysTableFilterField> findAll() {
        return sysTableFilterFieldAssembler.toEntityList(sysTableFilterFieldMapper.selectList(null));
    }

    @Override
    public void saveAll(Collection<SysTableFilterField> fields) {
        saveBatch(fields);
    }
}
