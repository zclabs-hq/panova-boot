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

import cn.zclabs.panova.modules.system.domain.entity.SysUserTableView;

import java.util.List;

/**
 * 用户保存视图仓储，所有操作都必须带上完整访问范围
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-20
 */
public interface SysUserTableViewRepository {

    /**
     * 查询用户在指定访问范围和表格下的全部视图
     *
     * @param userId   用户 ID
     * @param tenantId 租户 ID，平台工作区为 {@code null}
     * @param tableKey 表格标识
     * @return {@link List} 视图列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-20
     */
    List<SysUserTableView> findAll(Long userId, Long tenantId, String tableKey);

    /**
     * 统计用户在指定访问范围和表格下保存的视图数量
     *
     * @param userId   用户 ID
     * @param tenantId 租户 ID，平台工作区为 {@code null}
     * @param tableKey 表格标识
     * @return {@code long} 保存视图数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-20
     */
    long count(Long userId, Long tenantId, String tableKey);

    /**
     * 按 ID 和完整访问范围查询视图
     *
     * @param id       视图 ID
     * @param userId   用户 ID
     * @param tenantId 租户 ID，平台工作区为 {@code null}
     * @return {@link SysUserTableView} 视图，不存在时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-20
     */
    SysUserTableView findById(Long id, Long userId, Long tenantId);

    /**
     * 判断当前访问范围和表格下是否存在同名视图
     *
     * @param userId     用户 ID
     * @param tenantId   租户 ID，平台工作区为 {@code null}
     * @param tableKey   表格标识
     * @param name       视图名称
     * @param excludedId 更新时排除的视图 ID
     * @return {@code boolean} 是否存在同名视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-20
     */
    boolean existsName(Long userId, Long tenantId, String tableKey, String name, Long excludedId);

    /**
     * 保存视图
     *
     * @param entity 视图实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-20
     */
    void save(SysUserTableView entity);

    /**
     * 按实体携带的访问范围和版本更新视图
     *
     * @param entity 视图实体
     * @return {@code boolean} 是否更新成功
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-20
     */
    boolean update(SysUserTableView entity);

    /**
     * 在完整访问范围约束下软删除视图
     *
     * @param id              视图 ID
     * @param userId          用户 ID
     * @param tenantId        租户 ID，平台工作区为 {@code null}
     * @param tableKey        表格标识
     * @param expectedVersion 预期乐观锁版本号
     * @return {@code boolean} 是否删除成功
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-20
     */
    boolean remove(Long id, Long userId, Long tenantId, String tableKey, Integer expectedVersion);

    /**
     * 清除当前表格已有的默认视图
     *
     * @param userId   用户 ID
     * @param tenantId 租户 ID，平台工作区为 {@code null}
     * @param tableKey 表格标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-20
     */
    void clearDefault(Long userId, Long tenantId, String tableKey);

    /**
     * 把访问范围内的指定视图设为默认视图
     *
     * @param id       视图 ID
     * @param userId   用户 ID
     * @param tenantId 租户 ID，平台工作区为 {@code null}
     * @param tableKey 表格标识
     * @return {@code boolean} 是否设置成功
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-20
     */
    boolean setDefault(Long id, Long userId, Long tenantId, String tableKey);
}
