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
import cn.zclabs.panova.infrastructure.persistence.mybatis.UpdateConditions;
import cn.zclabs.panova.infrastructure.persistence.repository.AbstractRepositoryImpl;
import cn.zclabs.panova.modules.system.api.enums.SettingScope;
import cn.zclabs.panova.modules.system.application.assembler.SysSettingValueAssembler;
import cn.zclabs.panova.modules.system.application.dto.setting.SysSettingValueQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysSettingValueVO;
import cn.zclabs.panova.modules.system.domain.entity.SysSettingValue;
import cn.zclabs.panova.modules.system.domain.repository.SysSettingValueRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysSettingValueDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysSettingValueMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 设置取值仓储实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Repository
@RequiredArgsConstructor
public class SysSettingValueRepositoryImpl
    extends AbstractRepositoryImpl<SysSettingValue, SysSettingValueVO, SysSettingValueQueryDTO, SysSettingValueDO, SysSettingValueMapper>
    implements SysSettingValueRepository {

    private final SysSettingValueMapper sysSettingValueMapper;

    private final SysSettingValueAssembler sysSettingValueAssembler;

    @Override
    protected SysSettingValueMapper mapper() {
        return sysSettingValueMapper;
    }

    @Override
    protected SysSettingValueAssembler assembler() {
        return sysSettingValueAssembler;
    }

    @Override
    public SysSettingValue findByScope(Integer scopeType, Long scopeId, String settingKey) {
        if (ObjectUtils.isEmpty(scopeType) || ObjectUtils.isEmpty(scopeId) || StringUtils.isBlank(settingKey)) {
            return null;
        }
        LambdaQueryWrapper<SysSettingValueDO> wrapper = QueryConditions.lambda(SysSettingValueDO.class)
            .eqAlways(SysSettingValueDO::getScopeType, scopeType)
            .eqAlways(SysSettingValueDO::getScopeId, scopeId)
            .eqAlways(SysSettingValueDO::getSettingKey, settingKey)
            .build();
        SysSettingValueDO dataObject = sysSettingValueMapper.selectOne(wrapper);
        return sysSettingValueAssembler.toEntity(dataObject);
    }

    @Override
    public Map<String, String> findValuesByScopeAndKeys(Integer scopeType, Long scopeId,
                                                        Collection<String> settingKeys) {
        if (ObjectUtils.isEmpty(scopeType) || ObjectUtils.isEmpty(scopeId) || ObjectUtils.isEmpty(settingKeys)) {
            return Map.of();
        }
        LambdaQueryWrapper<SysSettingValueDO> wrapper = QueryConditions.lambda(SysSettingValueDO.class)
            .eqAlways(SysSettingValueDO::getScopeType, scopeType)
            .eqAlways(SysSettingValueDO::getScopeId, scopeId)
            .inAlways(SysSettingValueDO::getSettingKey, settingKeys)
            .select(SysSettingValueDO::getSettingKey, SysSettingValueDO::getSettingValue)
            .build();
        return sysSettingValueMapper.selectList(wrapper).stream()
            .collect(Collectors.toMap(SysSettingValueDO::getSettingKey, SysSettingValueDO::getSettingValue));
    }

    @Override
    public Map<String, SysSettingValue> findByScopeAndKeys(Integer scopeType, Long scopeId,
                                                           Collection<String> settingKeys) {
        if (ObjectUtils.isEmpty(scopeType) || ObjectUtils.isEmpty(scopeId) || ObjectUtils.isEmpty(settingKeys)) {
            return Map.of();
        }
        LambdaQueryWrapper<SysSettingValueDO> wrapper = QueryConditions.lambda(SysSettingValueDO.class)
            .eqAlways(SysSettingValueDO::getScopeType, scopeType)
            .eqAlways(SysSettingValueDO::getScopeId, scopeId)
            .inAlways(SysSettingValueDO::getSettingKey, settingKeys)
            .select(SysSettingValueDO::getId, SysSettingValueDO::getSettingKey,
                SysSettingValueDO::getSettingValue, SysSettingValueDO::getVersion)
            .build();
        return sysSettingValueMapper.selectList(wrapper).stream()
            .collect(Collectors.toMap(SysSettingValueDO::getSettingKey, sysSettingValueAssembler::toEntity));
    }

    @Override
    public List<SysSettingValue> findTenantValuesByKey(String settingKey) {
        if (StringUtils.isBlank(settingKey)) {
            return List.of();
        }
        LambdaQueryWrapper<SysSettingValueDO> wrapper = QueryConditions.lambda(SysSettingValueDO.class)
            .eqAlways(SysSettingValueDO::getScopeType, SettingScope.TENANT.getCode())
            .eqAlways(SysSettingValueDO::getSettingKey, settingKey)
            .build();
        return findEntityList(wrapper);
    }

    @Override
    public boolean removeByIdAndVersion(Long id, Integer expectedVersion) {
        if (id == null || expectedVersion == null) {
            return false;
        }
        var wrapper = UpdateConditions.lambda(SysSettingValueDO.class)
            .eq(SysSettingValueDO::getId, id)
            .eq(SysSettingValueDO::getVersion, expectedVersion)
            .eq(SysSettingValueDO::getDeleted, FlagUtils.toValue(false))
            .set(SysSettingValueDO::getDeleted, FlagUtils.toValue(true))
            .setSql("version = version + 1")
            .setUpdateAudit()
            .build();
        return sysSettingValueMapper.update(null, wrapper) == 1;
    }

    @Override
    public void saveAll(List<SysSettingValue> values) {
        // 基类负责跳过空集合，并在插入后回填生成的 ID
        saveBatch(values);
    }

    @Override
    public boolean updateAll(Collection<SysSettingValue> values) {
        return updateBatch(values);
    }

    @Override
    public RPage<SysSettingValueVO> findPage(SysSettingValueQueryDTO queryDTO) {
        LambdaQueryWrapper<SysSettingValueDO> wrapper = QueryConditions.lambda(SysSettingValueDO.class)
            .eq(SysSettingValueDO::getScopeType, queryDTO.getScopeType())
            .eq(SysSettingValueDO::getScopeId, queryDTO.getScopeId())
            .like(SysSettingValueDO::getSettingKey, queryDTO.getSettingKey())
            .orderByAsc(SysSettingValueDO::getSettingKey)
            .build();
        return findPage(queryDTO, wrapper);
    }
}
