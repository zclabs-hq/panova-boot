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

import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.infrastructure.persistence.mybatis.UpdateConditions;
import cn.zclabs.panova.modules.system.application.assembler.SysMessageSceneAssembler;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageScene;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageSceneRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysMessageSceneDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysMessageSceneMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 消息场景配置仓储实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-12
 */
@Repository
@RequiredArgsConstructor
public class SysMessageSceneRepositoryImpl implements SysMessageSceneRepository {

    private final SysMessageSceneMapper sysMessageSceneMapper;

    private final SysMessageSceneAssembler sysMessageSceneAssembler;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @Override
    public List<SysMessageScene> findAll() {
        return sysMessageSceneMapper.selectList(null).stream().map(sysMessageSceneAssembler::toEntity).toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-22
     */
    @Override
    public SysMessageScene findById(Long tenantId, Long id) {
        LambdaQueryWrapper<SysMessageSceneDO> wrapper = workspaceConditions(tenantId)
            .eqAlways(SysMessageSceneDO::getId, id)
            .build();
        return sysMessageSceneAssembler.toEntity(sysMessageSceneMapper.selectOne(wrapper));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @Override
    public SysMessageScene findBySceneCode(Long tenantId, String sceneCode) {
        LambdaQueryWrapper<SysMessageSceneDO> wrapper = workspaceConditions(tenantId)
            .eqAlways(SysMessageSceneDO::getSceneCode, sceneCode)
            .build();
        return sysMessageSceneAssembler.toEntity(sysMessageSceneMapper.selectOne(wrapper));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @Override
    public Map<String, String> findNames(Long tenantId, Collection<String> codes) {
        if (codes.isEmpty()) {
            return Map.of();
        }
        var wrapper = workspaceConditions(tenantId).inAlways(SysMessageSceneDO::getSceneCode, codes)
            .select(SysMessageSceneDO::getSceneCode, SysMessageSceneDO::getName).build();
        return sysMessageSceneMapper.selectList(wrapper).stream()
            .collect(Collectors.toMap(SysMessageSceneDO::getSceneCode, SysMessageSceneDO::getName));
    }

    @Override
    public List<SysMessageScene> findAllByTenant(Long tenantId) {
        LambdaQueryWrapper<SysMessageSceneDO> wrapper = workspaceConditions(tenantId).build();
        return sysMessageSceneMapper.selectList(wrapper).stream().map(sysMessageSceneAssembler::toEntity).toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @Override
    public List<SysMessageScene> findTenantScenesBySceneCode(String sceneCode) {
        LambdaQueryWrapper<SysMessageSceneDO> wrapper = QueryConditions.lambda(SysMessageSceneDO.class)
            .isNotNull(SysMessageSceneDO::getTenantId)
            .eqAlways(SysMessageSceneDO::getSceneCode, sceneCode)
            .build();
        return sysMessageSceneMapper.selectList(wrapper).stream().map(sysMessageSceneAssembler::toEntity).toList();
    }

    @Override
    public void save(SysMessageScene scene) {
        SysMessageSceneDO dataObject = sysMessageSceneAssembler.toDO(scene);
        sysMessageSceneMapper.insert(dataObject);
        scene.setId(dataObject.getId());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @Override
    public boolean update(SysMessageScene scene) {
        return sysMessageSceneMapper.updateById(sysMessageSceneAssembler.toDO(scene)) > 0;
    }

    @Override
    public boolean removeByIdAndVersion(Long tenantId, Long id, Integer expectedVersion) {
        LambdaUpdateWrapper<SysMessageSceneDO> wrapper = UpdateConditions.lambda(SysMessageSceneDO.class)
            .eq(SysMessageSceneDO::getId, id)
            .eq(SysMessageSceneDO::getVersion, expectedVersion)
            .eq(SysMessageSceneDO::getDeleted, FlagUtils.toValue(false))
            .workspace(SysMessageSceneDO::getTenantId, tenantId)
            .set(SysMessageSceneDO::getDeleted, FlagUtils.toValue(true))
            .setSql("version = version + 1")
            .setUpdateAudit()
            .build();
        return sysMessageSceneMapper.update(null, wrapper) == 1;
    }

    /**
     * 工作区条件：平台配置的租户 ID 为空，租户配置按租户 ID 过滤
     *
     * @param tenantId 租户 ID，平台为 {@code null}
     * @return {@link QueryConditions} 查询条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private QueryConditions<SysMessageSceneDO> workspaceConditions(Long tenantId) {
        QueryConditions<SysMessageSceneDO> conditions = QueryConditions.lambda(SysMessageSceneDO.class);
        if (tenantId == null) {
            return conditions.isNull(SysMessageSceneDO::getTenantId);
        }
        return conditions.eqAlways(SysMessageSceneDO::getTenantId, tenantId);
    }

    @Override
    public boolean existsByChannelCode(String code) {
        return sysMessageSceneMapper.selectChannelReferenceCount(code) > 0;
    }

    @Override
    public List<SysMessageScene> findByTemplateCode(Long tenantId, String code) {
        return sysMessageSceneMapper.selectByTemplateCode(code).stream()
            .filter(scene -> tenantId == null || tenantId.equals(scene.getTenantId()))
            .map(sysMessageSceneAssembler::toEntity).toList();
    }
}
