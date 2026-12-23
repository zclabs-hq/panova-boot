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

import cn.zclabs.panova.infrastructure.persistence.repository.Repository;
import cn.zclabs.panova.modules.system.application.dto.role.SysRoleQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.role.SysRoleVO;
import cn.zclabs.panova.modules.system.domain.entity.SysRole;
import cn.zclabs.panova.modules.system.domain.valueobject.SysRoleOwnership;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 角色仓储接口，定义角色的持久化操作
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
public interface SysRoleRepository extends Repository<SysRole, SysRoleVO, SysRoleQueryDTO, Long> {

    /**
     * 根据角色编码查询角色（用于内置角色定位等场景）
     *
     * @param code 角色编码
     * @return {@link SysRole} 角色实体；不存在返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    SysRole findByCode(String code);

    /**
     * 查询全部角色列表
     *
     * @return {@link List} 角色返回对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    List<SysRoleVO> findAll();

    /**
     * 联表查询用户的全量角色列表（手动分配 + 岗位继承，已去重）
     *
     * @param userId 用户 ID
     * @return {@link List} 角色返回对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    List<SysRoleVO> findAllByUserId(Long userId);

    /**
     * 联表查询用户已启用的角色列表（手动分配 + 岗位继承，已去重），供登录上下文和鉴权使用
     *
     * @param userId 用户 ID
     * @return {@link List} 已启用的角色返回对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    List<SysRoleVO> findEnabledByUserId(Long userId);

    /**
     * 按 ID 查询当前上下文可见且启用的角色，并按 ID 建立映射
     *
     * @param roleIds 角色 ID 集合
     * @return {@link Map} 可见且启用的角色映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    Map<Long, SysRoleVO> findEnabledVOMapByIds(Collection<Long> roleIds);

    /**
     * 联表查询用户已启用角色的编码列表，停用角色不参与鉴权
     *
     * @param userId 用户 ID
     * @return {@link List} 角色编码列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    List<String> findCodesByUserId(Long userId);

    /**
     * 判断用户是否绑定了特权平台角色，包含停用角色
     *
     * @param userId 用户 ID
     * @return {@code boolean} true 表示用户至少持有一个未删除的平台角色绑定
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    boolean existsPlatformRoleByUserId(Long userId);

    /**
     * 判断用户是否有资格进入平台工作区
     *
     * @param userId 用户 ID
     * @return {@code boolean} 用户是否绑定了启用的特权平台角色
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-12
     */
    boolean existsEnabledPlatformRoleByUserId(Long userId);

    /**
     * 批量查询多角色授权用户 ID 集合（手动分配 + 岗位继承，库层去重）
     * <p>
     * 不携带 username / sourceType 等冗余字段，适用于撤销会话、删除前置校验等仅需用户 ID 的场景
     *
     * @param roleIds 角色 ID 集合
     * @return {@link Set} 用户 ID 集合，按 ID 升序迭代；roleIds 为空时返回空集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    Set<Long> findAllocatedUserIdsByRoleIds(Collection<Long> roleIds);

    /**
     * 批量查询角色归属，供应用层校验所选角色是否属于当前平台或租户工作区
     *
     * @param roleIds 角色 ID 集合
     * @return {@link List} 角色 ID 与归属租户 ID 列表；平台角色的 tenantId 为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    List<SysRoleOwnership> findOwnershipsByIds(Collection<Long> roleIds);

    /**
     * 为指定租户创建角色，新建租户时用它创建 {@code TENANT_ADMIN}
     * <p>
     * 调用方必须传入目标租户 ID；{@code AuditFieldFillHandler} 会根据当前登录信息写入创建人等审计字段
     *
     * @param id          雪花主键
     * @param tenantId    租户ID
     * @param code        角色编码
     * @param name        角色名称
     * @param description 角色描述
     * @param builtin     是否内置：0-否 1-是
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    void saveTenantScopedRole(Long id, Long tenantId, String code, String name, String description, Integer builtin);

    /**
     * 按租户与编码查询启用角色 ID（典型用法：定位租户内置 TENANT_ADMIN）
     *
     * @param tenantId 租户 ID（不可为 NULL；平台角色不经此方法查询）
     * @param code     角色编码
     * @return {@link Long} 角色 ID；不存在或已停用返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    Long findEnabledIdByTenantIdAndCode(Long tenantId, String code);

    /**
     * 按角色主键、工作区归属和预期版本号原子递增一次角色版本与更新审计字段
     *
     * @param roleId          角色 ID
     * @param tenantId        工作区租户 ID，平台工作区传 {@code null}
     * @param expectedVersion 预期乐观锁版本
     * @return {@code boolean} 恰好更新 1 行时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean incrementVersion(Long roleId, Long tenantId, Integer expectedVersion);

    /**
     * 按主键升序去重递增指定工作区内一组角色的版本与更新审计字段
     *
     * @param roleIds  待递增的角色 ID 集合
     * @param tenantId 工作区租户 ID，平台工作区传 {@code null}
     * @return {@code boolean} 所有目标行均更新成功时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean incrementVersions(Collection<Long> roleIds, Long tenantId);

    /**
     * 返回当前工作区内 ID 命中的角色名称，不区分启用状态，供审批记录这类历史内容显示
     *
     * @param tenantId 工作区的租户 ID，平台工作区为空
     * @param ids      角色 ID 集合
     * @return {@link Map} 角色 ID 到名称的映射；不存在的角色不在结果中
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    Map<Long, String> findNameMapByIds(Long tenantId, Collection<Long> ids);
}
