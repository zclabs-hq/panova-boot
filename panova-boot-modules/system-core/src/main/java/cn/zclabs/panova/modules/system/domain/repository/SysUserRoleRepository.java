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

package cn.zclabs.panova.modules.system.domain.repository;

import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.modules.system.application.dto.user.role.SysUserRoleQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.role.SysRoleUserVO;
import cn.zclabs.panova.modules.system.domain.entity.SysUserRole;

import java.util.List;
import java.util.Set;

/**
 * 用户角色关联仓储接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
public interface SysUserRoleRepository {

    /**
     * 查询当前工作区内用户的角色 ID 集合
     *
     * @param userId 用户 ID
     * @return {@link Set} 角色 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    Set<Long> findRoleIdsByUserId(Long userId);

    /**
     * 批量查询指定角色下指定用户的关联
     *
     * @param roleId  角色ID
     * @param userIds 用户ID集合
     * @return {@link List} 用户角色关联列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    List<SysUserRole> findByRoleIdAndUserIds(Long roleId, java.util.Collection<Long> userIds);

    /**
     * 批量保存用户角色关联
     *
     * @param userRoles 用户角色关联实体列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    void saveAll(List<SysUserRole> userRoles);

    /**
     * 删除用户的所有角色关联
     *
     * @param userId 用户ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    void removeByUserId(Long userId);

    /**
     * 删除指定角色下指定用户的关联（逻辑删除）
     *
     * @param roleId  角色ID
     * @param userIds 用户ID集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    void removeByRoleIdAndUserIds(Long roleId, java.util.Collection<Long> userIds);

    /**
     * 删除当前工作区内指定用户的部分角色绑定
     *
     * @param userId  用户 ID
     * @param roleIds 角色 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    void removeByUserIdAndRoleIds(Long userId, java.util.Collection<Long> roleIds);

    /**
     * 分页查询指定用户的角色关联（含用户详情）
     *
     * @param roleId   用户ID
     * @param queryDTO 请求对象 分页查询参数
     * @return {@link RPage} 分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    RPage<SysRoleUserVO> findPage(Long roleId, SysUserRoleQueryDTO queryDTO);

    /**
     * 保存一条属于指定租户的用户角色关系
     * <p>
     * tenantId 不能为空（为空表示平台角色，不经此方法）；唯一索引保证同租户 / 用户 / 角色不重复
     *
     * @param id       雪花主键（由调用方分配）
     * @param tenantId 租户ID
     * @param userId   用户ID
     * @param roleId   角色ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    void saveTenantScopedBinding(Long id, Long tenantId, Long userId, Long roleId);

    /**
     * 判断指定租户内是否已有该用户与角色的有效绑定，不受当前工作区影响
     *
     * @param tenantId 租户ID
     * @param userId   用户ID
     * @param roleId   角色ID
     * @return {@code boolean} true 表示已绑定
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    boolean existsTenantScopedBinding(Long tenantId, Long userId, Long roleId);

    /**
     * 查询直接绑定了指定平台角色的用户，只看平台角色和平台绑定，在平台工作区下调用；
     * 角色须启用且未删除，不含通过岗位继承的角色，也不判断用户本身是否有效
     *
     * @param roleCode 角色编码
     * @return {@link List} 用户 ID，按 ID 升序且不重复；编码为空或没有绑定时为空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    List<Long> findPlatformUserIdsByRoleCode(String roleCode);

}
