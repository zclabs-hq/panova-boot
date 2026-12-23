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
import cn.zclabs.panova.modules.system.application.assembler.SysTenantMenuAssembler;
import cn.zclabs.panova.modules.system.application.dto.tenant.menu.SysTenantMenuQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.menu.SysTenantMenuVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTenantMenu;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantMenuRepository;
import cn.zclabs.panova.modules.system.infrastructure.cache.MenuCache;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysTenantMenuDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysTenantMenuMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 租户菜单开通仓储实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Repository
@RequiredArgsConstructor
public class SysTenantMenuRepositoryImpl
    extends AbstractRepositoryImpl<SysTenantMenu, SysTenantMenuVO, SysTenantMenuQueryDTO, SysTenantMenuDO, SysTenantMenuMapper>
    implements SysTenantMenuRepository {

    private final SysTenantMenuMapper sysTenantMenuMapper;

    private final SysTenantMenuAssembler sysTenantMenuAssembler;

    private final MenuCache menuCache;

    @Override
    protected SysTenantMenuMapper mapper() {
        return sysTenantMenuMapper;
    }

    @Override
    protected SysTenantMenuAssembler assembler() {
        return sysTenantMenuAssembler;
    }

    @Override
    public List<SysTenantMenu> findByTenantId(Long tenantId) {
        if (tenantId == null) {
            return List.of();
        }
        LambdaQueryWrapper<SysTenantMenuDO> wrapper = QueryConditions.lambda(SysTenantMenuDO.class)
            .eqAlways(SysTenantMenuDO::getTenantId, tenantId)
            .orderByAsc(SysTenantMenuDO::getMenuId)
            .build();
        // 每次都从缓存的原始行转换出新对象，调用方改了对象也不会影响缓存
        return menuCache.getTenantActivations(tenantId, () -> sysTenantMenuMapper.selectList(wrapper)).stream()
            .map(sysTenantMenuAssembler::toEntity).toList();
    }

    @Override
    public Set<Long> findMenuIdsByTenantId(Long tenantId) {
        if (tenantId == null) {
            return Set.of();
        }
        // 只查 menu_id，避免为取 ID 集合而把整行覆写字段都加载出来
        LambdaQueryWrapper<SysTenantMenuDO> wrapper = QueryConditions.lambda(SysTenantMenuDO.class)
            .select(SysTenantMenuDO::getMenuId)
            .eqAlways(SysTenantMenuDO::getTenantId, tenantId)
            .build();
        return sysTenantMenuMapper.selectList(wrapper).stream()
            .map(SysTenantMenuDO::getMenuId).collect(Collectors.toSet());
    }

    @Override
    public SysTenantMenu findByTenantIdAndMenuId(Long tenantId, Long menuId) {
        if (tenantId == null || menuId == null) {
            return null;
        }
        LambdaQueryWrapper<SysTenantMenuDO> wrapper = QueryConditions.lambda(SysTenantMenuDO.class)
            .eqAlways(SysTenantMenuDO::getTenantId, tenantId)
            .eqAlways(SysTenantMenuDO::getMenuId, menuId)
            .build();
        return sysTenantMenuAssembler.toEntity(sysTenantMenuMapper.selectOne(wrapper));
    }

    @Override
    public void saveAll(List<SysTenantMenu> relations) {
        if (ObjectUtils.isEmpty(relations)) {
            return;
        }
        List<SysTenantMenuDO> dataObjects = relations.stream().map(sysTenantMenuAssembler::toDO).toList();
        sysTenantMenuMapper.insert(dataObjects);
    }

    @Override
    public void removeByTenantIdAndMenuIds(Long tenantId, Collection<Long> menuIds) {
        if (tenantId == null || ObjectUtils.isEmpty(menuIds)) {
            return;
        }
        LambdaQueryWrapper<SysTenantMenuDO> wrapper = QueryConditions.lambda(SysTenantMenuDO.class)
            .eqAlways(SysTenantMenuDO::getTenantId, tenantId).inAlways(SysTenantMenuDO::getMenuId, menuIds).build();
        sysTenantMenuMapper.delete(wrapper);
    }

    @Override
    public RPage<SysTenantMenuVO> findPage(SysTenantMenuQueryDTO queryDTO) {
        LambdaQueryWrapper<SysTenantMenuDO> wrapper = QueryConditions.lambda(SysTenantMenuDO.class)
            .eq(SysTenantMenuDO::getTenantId, queryDTO.getTenantId())
            .eq(SysTenantMenuDO::getMenuId, queryDTO.getMenuId())
            .eq(SysTenantMenuDO::getVisible, queryDTO.getVisible()).orderByAsc(SysTenantMenuDO::getMenuId).build();
        return findPage(queryDTO, wrapper);
    }
}
