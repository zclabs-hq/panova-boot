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
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.infrastructure.persistence.repository.AbstractRepositoryImpl;
import cn.zclabs.panova.modules.system.application.assembler.SysSettingDefinitionAssembler;
import cn.zclabs.panova.modules.system.application.dto.setting.SysSettingDefinitionQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysSettingDefinitionVO;
import cn.zclabs.panova.modules.system.domain.entity.SysSettingDefinition;
import cn.zclabs.panova.modules.system.domain.repository.SysSettingDefinitionRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysSettingDefinitionDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysSettingDefinitionMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * 设置项定义仓储实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Repository
@RequiredArgsConstructor
public class SysSettingDefinitionRepositoryImpl
    extends AbstractRepositoryImpl<SysSettingDefinition, SysSettingDefinitionVO, SysSettingDefinitionQueryDTO, SysSettingDefinitionDO, SysSettingDefinitionMapper>
    implements SysSettingDefinitionRepository {

    private final SysSettingDefinitionMapper sysSettingDefinitionMapper;

    private final SysSettingDefinitionAssembler sysSettingDefinitionAssembler;

    @Override
    protected SysSettingDefinitionMapper mapper() {
        return sysSettingDefinitionMapper;
    }

    @Override
    protected SysSettingDefinitionAssembler assembler() {
        return sysSettingDefinitionAssembler;
    }

    @Override
    public SysSettingDefinition findByKey(String settingKey) {
        if (StringUtils.isBlank(settingKey)) {
            return null;
        }
        LambdaQueryWrapper<SysSettingDefinitionDO> wrapper = QueryConditions.lambda(SysSettingDefinitionDO.class)
            .eqAlways(SysSettingDefinitionDO::getSettingKey, settingKey)
            .build();
        SysSettingDefinitionDO dataObject = sysSettingDefinitionMapper.selectOne(wrapper);
        return sysSettingDefinitionAssembler.toEntity(dataObject);
    }

    @Override
    public List<SysSettingDefinition> findByKeys(Collection<String> settingKeys) {
        if (settingKeys.isEmpty()) {
            return List.of();
        }
        LambdaQueryWrapper<SysSettingDefinitionDO> wrapper = QueryConditions.lambda(SysSettingDefinitionDO.class)
            .in(SysSettingDefinitionDO::getSettingKey, settingKeys)
            .build();
        return sysSettingDefinitionAssembler.toEntityList(sysSettingDefinitionMapper.selectList(wrapper));
    }

    @Override
    public List<SysSettingDefinition> findAll() {
        return sysSettingDefinitionAssembler.toEntityList(sysSettingDefinitionMapper.selectList(null));
    }

    @Override
    public void saveAll(Collection<SysSettingDefinition> definitions) {
        saveBatch(definitions);
    }

    @Override
    public boolean updateAll(Collection<SysSettingDefinition> definitions) {
        return updateBatch(definitions);
    }

    @Override
    public RPage<SysSettingDefinitionVO> findPage(SysSettingDefinitionQueryDTO queryDTO) {
        LambdaQueryWrapper<SysSettingDefinitionDO> wrapper = QueryConditions.lambda(SysSettingDefinitionDO.class)
            .like(SysSettingDefinitionDO::getSettingKey, queryDTO.getSettingKey())
            .eq(SysSettingDefinitionDO::getSettingGroup, queryDTO.getSettingGroup())
            .eq(SysSettingDefinitionDO::getStatus, queryDTO.getStatus())
            .orderByAsc(SysSettingDefinitionDO::getSettingGroup)
            .orderByAsc(SysSettingDefinitionDO::getSettingKey)
            .build();
        return findPage(queryDTO, wrapper);
    }
}
