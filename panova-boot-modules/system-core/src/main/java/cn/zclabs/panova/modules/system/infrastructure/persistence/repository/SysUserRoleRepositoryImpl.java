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

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.infrastructure.persistence.mybatis.PageSupport;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlLikeUtils;
import cn.zclabs.panova.modules.system.application.assembler.SysUserRoleAssembler;
import cn.zclabs.panova.modules.system.application.dto.user.role.SysUserRoleQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.role.SysRoleUserVO;
import cn.zclabs.panova.modules.system.controller.vo.user.role.SysUserRolePageVO;
import cn.zclabs.panova.modules.system.domain.entity.SysUserRole;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRoleRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysUserRoleDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysUserRoleMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 用户角色关联仓储实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@Repository
@RequiredArgsConstructor
public class SysUserRoleRepositoryImpl implements SysUserRoleRepository {

    private final SysUserRoleMapper sysUserRoleMapper;

    private final SysUserRoleAssembler sysUserRoleAssembler;

    @Override
    public Set<Long> findRoleIdsByUserId(Long userId) {
        LambdaQueryWrapper<SysUserRoleDO> wrapper = byUserIdWrapper(userId);
        wrapper.select(SysUserRoleDO::getRoleId);
        return new LinkedHashSet<>(sysUserRoleMapper.selectList(wrapper).stream()
            .map(SysUserRoleDO::getRoleId).toList());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public List<SysUserRole> findByRoleIdAndUserIds(Long roleId, Collection<Long> userIds) {
        if (ObjectUtils.isEmpty(userIds)) {
            return List.of();
        }
        LambdaQueryWrapper<SysUserRoleDO> wrapper = byRoleIdAndUserIdsWrapper(roleId, userIds);
        List<SysUserRoleDO> dataObjects = sysUserRoleMapper.selectList(wrapper);
        return sysUserRoleAssembler.toEntityList(dataObjects);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public void saveAll(List<SysUserRole> userRoles) {
        List<SysUserRoleDO> dos = userRoles.stream().map(sysUserRoleAssembler::toDO).toList();
        sysUserRoleMapper.insert(dos);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public void removeByUserId(Long userId) {
        sysUserRoleMapper.delete(byUserIdWrapper(userId));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public void removeByRoleIdAndUserIds(Long roleId, Collection<Long> userIds) {
        if (ObjectUtils.isEmpty(userIds)) {
            return;
        }
        sysUserRoleMapper.delete(byRoleIdAndUserIdsWrapper(roleId, userIds));
    }

    @Override
    public void removeByUserIdAndRoleIds(Long userId, Collection<Long> roleIds) {
        if (ObjectUtils.isEmpty(roleIds)) {
            return;
        }
        LambdaQueryWrapper<SysUserRoleDO> wrapper = byUserIdWrapper(userId);
        wrapper.in(SysUserRoleDO::getRoleId, roleIds);
        sysUserRoleMapper.delete(wrapper);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public RPage<SysRoleUserVO> findPage(Long roleId, SysUserRoleQueryDTO queryDTO) {
        IPage<SysUserRolePageVO> page = PageSupport.toPage(queryDTO);
        String keyword = SqlLikeUtils.contains(queryDTO.getKeyword());
        boolean platformContext = UserContextHolder.session().isPlatform();
        IPage<SysRoleUserVO> userPage = sysUserRoleMapper.selectAllocatedUsersPageByRoleId(page, roleId, keyword,
            platformContext);
        return PageSupport.toResult(userPage);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public void saveTenantScopedBinding(Long id, Long tenantId, Long userId, Long roleId) {
        // 新建租户时明确写入 tenant_id，创建人等审计字段由 AuditFieldFillHandler 自动填写
        SysUserRoleDO dataObject = new SysUserRoleDO();
        dataObject.setId(id);
        dataObject.setTenantId(tenantId);
        dataObject.setUserId(userId);
        dataObject.setRoleId(roleId);
        sysUserRoleMapper.insert(dataObject);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public boolean existsTenantScopedBinding(Long tenantId, Long userId, Long roleId) {
        LambdaQueryWrapper<SysUserRoleDO> wrapper = QueryConditions.lambda(SysUserRoleDO.class)
            .eqAlways(SysUserRoleDO::getTenantId, tenantId)
            .eqAlways(SysUserRoleDO::getUserId, userId)
            .eqAlways(SysUserRoleDO::getRoleId, roleId)
            .build();
        return sysUserRoleMapper.exists(wrapper);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public List<Long> findPlatformUserIdsByRoleCode(String roleCode) {
        if (StringUtils.isBlank(roleCode)) {
            return List.of();
        }
        return sysUserRoleMapper.selectPlatformUserIdsByRoleCode(roleCode);
    }

    /**
     * 按用户 ID 构造角色绑定查询条件，并根据当前上下文补充平台范围
     *
     * @param userId 用户 ID
     * @return {@link LambdaQueryWrapper} 已设置用户和平台范围条件的查询构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private LambdaQueryWrapper<SysUserRoleDO> byUserIdWrapper(Long userId) {
        LambdaQueryWrapper<SysUserRoleDO> wrapper = QueryConditions.lambda(SysUserRoleDO.class)
            .eqAlways(SysUserRoleDO::getUserId, userId).build();
        applyPlatformScope(wrapper);
        return wrapper;
    }

    /**
     * 按角色 ID 和用户 ID 集合构造角色绑定查询条件，并根据当前上下文补充平台范围
     *
     * @param roleId  角色 ID
     * @param userIds 用户 ID 集合
     * @return {@link LambdaQueryWrapper} 已设置角色、用户和平台范围条件的查询构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private LambdaQueryWrapper<SysUserRoleDO> byRoleIdAndUserIdsWrapper(Long roleId, Collection<Long> userIds) {
        LambdaQueryWrapper<SysUserRoleDO> wrapper = QueryConditions.lambda(SysUserRoleDO.class)
            .eqAlways(SysUserRoleDO::getRoleId, roleId)
            .inAlways(SysUserRoleDO::getUserId, userIds).build();
        applyPlatformScope(wrapper);
        return wrapper;
    }

    /**
     * 平台上下文显式限定平台角色绑定；租户上下文由全局拦截器追加租户条件
     *
     * @param wrapper 待补充工作区条件的查询构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private void applyPlatformScope(LambdaQueryWrapper<SysUserRoleDO> wrapper) {
        if (UserContextHolder.session().isPlatform()) {
            wrapper.isNull(SysUserRoleDO::getTenantId);
        }
    }

}
