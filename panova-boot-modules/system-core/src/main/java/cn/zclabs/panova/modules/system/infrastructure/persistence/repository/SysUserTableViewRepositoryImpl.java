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

import cn.zclabs.panova.modules.system.application.assembler.SysUserTableViewAssembler;
import cn.zclabs.panova.modules.system.domain.entity.SysUserTableView;
import cn.zclabs.panova.modules.system.domain.repository.SysUserTableViewRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysUserTableViewDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysUserTableViewMapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 用户保存视图仓储实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-21
 */
@Repository
@RequiredArgsConstructor
public class SysUserTableViewRepositoryImpl implements SysUserTableViewRepository {

    private final SysUserTableViewMapper sysUserTableViewMapper;

    private final SysUserTableViewAssembler sysUserTableViewAssembler;

    @Override
    public List<SysUserTableView> findAll(Long userId, Long tenantId, String tableKey) {
        return sysUserTableViewMapper.selectAllScoped(userId, tenantId, tableKey).stream()
            .map(sysUserTableViewAssembler::toEntity).toList();
    }

    @Override
    public long count(Long userId, Long tenantId, String tableKey) {
        return sysUserTableViewMapper.selectScopedCount(userId, tenantId, tableKey);
    }

    @Override
    public SysUserTableView findById(Long id, Long userId, Long tenantId) {
        return sysUserTableViewAssembler.toEntity(sysUserTableViewMapper.selectOneScoped(id, userId, tenantId));
    }

    @Override
    public boolean existsName(Long userId, Long tenantId, String tableKey, String name, Long excludedId) {
        return sysUserTableViewMapper.selectNameCount(userId, tenantId, tableKey, name, excludedId) > 0;
    }

    @Override
    public void save(SysUserTableView entity) {
        SysUserTableViewDO dataObject = sysUserTableViewAssembler.toDO(entity);
        dataObject.setId(IdWorker.getId());
        sysUserTableViewMapper.insert(dataObject);
        entity.setId(dataObject.getId());
        entity.setVersion(dataObject.getVersion());
    }

    @Override
    public boolean update(SysUserTableView entity) {
        SysUserTableViewDO dataObject = sysUserTableViewAssembler.toDO(entity);
        return sysUserTableViewMapper.updateScoped(dataObject, entity.getUserId(), entity.getTenantId()) > 0;
    }

    @Override
    public boolean remove(Long id, Long userId, Long tenantId, String tableKey, Integer expectedVersion) {
        return sysUserTableViewMapper.deleteScoped(id, userId, tenantId, tableKey, expectedVersion) > 0;
    }

    @Override
    public void clearDefault(Long userId, Long tenantId, String tableKey) {
        sysUserTableViewMapper.updateClearDefaultScoped(userId, tenantId, tableKey);
    }

    @Override
    public boolean setDefault(Long id, Long userId, Long tenantId, String tableKey) {
        return sysUserTableViewMapper.updateSetDefaultScoped(id, userId, tenantId, tableKey) > 0;
    }

}
