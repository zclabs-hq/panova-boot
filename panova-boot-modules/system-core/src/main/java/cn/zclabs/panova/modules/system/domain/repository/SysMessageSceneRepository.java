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

import cn.zclabs.panova.modules.system.domain.entity.SysMessageScene;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 消息场景配置仓储，平台和租户的配置在同一张表，按工作区显式过滤
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
public interface SysMessageSceneRepository {

    /**
     * 查询全部未删除的场景配置（含平台和各租户），供启动期批量核对使用
     *
     * @return {@link List} 全部场景配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    List<SysMessageScene> findAll();

    /**
     * 按工作区和主键查询场景配置
     *
     * @param tenantId 租户 ID，平台为 {@code null}
     * @param id       配置行主键
     * @return {@link SysMessageScene} 配置，不存在时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-22
     */
    SysMessageScene findById(Long tenantId, Long id);

    /**
     * 查询工作区内某场景的配置
     *
     * @param tenantId  租户 ID，平台为 {@code null}
     * @param sceneCode 场景编码
     * @return {@link SysMessageScene} 配置，没有保存过时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    SysMessageScene findBySceneCode(Long tenantId, String sceneCode);

    /**
     * 查询工作区内保存过的全部场景配置
     *
     * @param tenantId 租户 ID，平台为 {@code null}
     * @return {@link List} 配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    List<SysMessageScene> findAllByTenant(Long tenantId);

    /**
     * 查询消息列表所需的场景名称
     *
     * @param tenantId 当前工作区，平台为空
     * @param codes    本页场景编码
     * @return {@link Map} 以编码为键的自定义名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    Map<String, String> findNames(Long tenantId, Collection<String> codes);

    /**
     * 查询所有租户对某个场景保存的配置，不含平台
     *
     * @param sceneCode 场景编码
     * @return {@link List} 配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    List<SysMessageScene> findTenantScenesBySceneCode(String sceneCode);

    /**
     * 新增配置
     *
     * @param scene 配置，租户归属取实体上的租户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    void save(SysMessageScene scene);

    /**
     * 按主键和版本号更新配置
     *
     * @param scene 配置，携带读取时的版本号
     * @return {@code boolean} 更新了一行时为 true，版本已变化时为 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    boolean update(SysMessageScene scene);

    /**
     * 按主键、工作区和预期版本逻辑删除场景配置并递增版本
     *
     * @param tenantId        租户 ID，平台为 {@code null}
     * @param id              配置行主键
     * @param expectedVersion 预期乐观锁版本号
     * @return {@code boolean} 删除了恰好一行时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean removeByIdAndVersion(Long tenantId, Long id, Integer expectedVersion);

    /**
     * 各工作区是否有场景配置引用该渠道账号
     *
     * @param code 账号编码
     * @return {@code boolean} 有引用时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    boolean existsByChannelCode(String code);

    /**
     * 查询关联了该模板编码的场景配置：平台模板查各工作区，租户模板只查所属租户
     *
     * @param tenantId 模板所属租户 ID，平台模板为空
     * @param code     模板编码
     * @return {@link List} 配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    List<SysMessageScene> findByTemplateCode(Long tenantId, String code);
}
