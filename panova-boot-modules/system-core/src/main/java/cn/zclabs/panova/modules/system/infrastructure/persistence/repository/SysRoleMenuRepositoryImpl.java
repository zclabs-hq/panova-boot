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

import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.modules.system.application.assembler.SysRoleMenuAssembler;
import cn.zclabs.panova.modules.system.controller.vo.role.menu.SysRoleMenuVO;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleMenu;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleMenuRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysRoleMenuDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysRoleMenuMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 角色菜单关联仓储实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@Repository
@RequiredArgsConstructor
public class SysRoleMenuRepositoryImpl implements SysRoleMenuRepository {

    private final SysRoleMenuMapper sysRoleMenuMapper;

    private final SysRoleMenuAssembler sysRoleMenuAssembler;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public List<SysRoleMenu> findByRoleId(Long roleId) {
        LambdaQueryWrapper<SysRoleMenuDO> wrapper = byRoleIdWrapper(roleId);
        List<SysRoleMenuDO> dataObjects = sysRoleMenuMapper.selectList(wrapper);
        return sysRoleMenuAssembler.toEntityList(dataObjects);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public List<Long> findMenuIdsByRoleId(Long roleId) {
        LambdaQueryWrapper<SysRoleMenuDO> wrapper = byRoleIdWrapper(roleId);
        wrapper.select(SysRoleMenuDO::getMenuId);
        return sysRoleMenuMapper.selectList(wrapper).stream().map(SysRoleMenuDO::getMenuId).toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public Set<Long> findMenuIdsByRoleIds(Collection<Long> roleIds) {
        if (ObjectUtils.isEmpty(roleIds)) {
            return Set.of();
        }
        LambdaQueryWrapper<SysRoleMenuDO> wrapper = QueryConditions.lambda(SysRoleMenuDO.class)
            .inAlways(SysRoleMenuDO::getRoleId, roleIds).build();
        wrapper.select(SysRoleMenuDO::getMenuId);
        return sysRoleMenuMapper.selectList(wrapper).stream().map(SysRoleMenuDO::getMenuId)
            .collect(Collectors.toSet());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public List<SysRoleMenuVO> findVOByRoleId(Long roleId) {
        LambdaQueryWrapper<SysRoleMenuDO> wrapper = byRoleIdWrapper(roleId);
        return sysRoleMenuMapper.selectList(wrapper).stream().map(sysRoleMenuAssembler::toVO).toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public void saveAll(List<SysRoleMenu> roleMenus) {
        List<SysRoleMenuDO> dos = roleMenus.stream().map(sysRoleMenuAssembler::toDO).toList();
        sysRoleMenuMapper.insert(dos);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public void removeByRoleIdAndMenuIds(Long roleId, java.util.Collection<Long> menuIds) {
        if (ObjectUtils.isEmpty(menuIds)) {
            return;
        }
        sysRoleMenuMapper.delete(byRoleIdAndMenuIdsWrapper(roleId, menuIds));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public void removeByRoleIdsAndMenuIds(Collection<Long> roleIds, Collection<Long> menuIds) {
        if (ObjectUtils.isEmpty(roleIds) || ObjectUtils.isEmpty(menuIds)) {
            return;
        }
        LambdaQueryWrapper<SysRoleMenuDO> wrapper = QueryConditions.lambda(SysRoleMenuDO.class)
            .inAlways(SysRoleMenuDO::getRoleId, roleIds)
            .inAlways(SysRoleMenuDO::getMenuId, menuIds)
            .build();
        sysRoleMenuMapper.delete(wrapper);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public List<Long> findRoleIdsByMenuIds(Collection<Long> menuIds) {
        if (ObjectUtils.isEmpty(menuIds)) {
            return List.of();
        }
        LambdaQueryWrapper<SysRoleMenuDO> wrapper = QueryConditions.lambda(SysRoleMenuDO.class)
            .inAlways(SysRoleMenuDO::getMenuId, menuIds).build();
        return sysRoleMenuMapper.selectList(wrapper).stream().map(SysRoleMenuDO::getRoleId).distinct().toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public boolean existsByRoleIds(Collection<Long> roleIds) {
        if (ObjectUtils.isEmpty(roleIds)) {
            return false;
        }
        LambdaQueryWrapper<SysRoleMenuDO> wrapper = QueryConditions.lambda(SysRoleMenuDO.class)
            .inAlways(SysRoleMenuDO::getRoleId, roleIds).build();
        return sysRoleMenuMapper.exists(wrapper);
    }

    /**
     * 按角色 ID 构造角色菜单绑定查询条件
     *
     * @param roleId 角色 ID
     * @return {@link LambdaQueryWrapper} 已设置角色条件的查询构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private LambdaQueryWrapper<SysRoleMenuDO> byRoleIdWrapper(Long roleId) {
        return QueryConditions.lambda(SysRoleMenuDO.class).eqAlways(SysRoleMenuDO::getRoleId, roleId).build();
    }

    /**
     * 按角色 ID 和菜单 ID 集合构造删除条件
     *
     * @param roleId  角色 ID
     * @param menuIds 菜单 ID 集合
     * @return {@link LambdaQueryWrapper} 已设置角色和菜单条件的查询构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private LambdaQueryWrapper<SysRoleMenuDO> byRoleIdAndMenuIdsWrapper(Long roleId, Collection<Long> menuIds) {
        return QueryConditions.lambda(SysRoleMenuDO.class).eqAlways(SysRoleMenuDO::getRoleId, roleId)
            .inAlways(SysRoleMenuDO::getMenuId, menuIds).build();
    }

}
