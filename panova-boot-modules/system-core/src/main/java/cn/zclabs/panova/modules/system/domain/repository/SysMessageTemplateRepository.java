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

import cn.zclabs.panova.modules.system.domain.entity.SysMessageTemplate;

import java.util.Collection;
import java.util.List;

/**
 * 消息模板仓储，平台模板的租户 ID 为空；所有查询都显式指定工作区
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
public interface SysMessageTemplateRepository {

    /**
     * 查询全部未删除的消息模板（含平台和各租户），供启动期批量核对使用
     *
     * @return {@link List} 全部消息模板
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    List<SysMessageTemplate> findAll();

    /**
     * 按 ID 查询模板，不限工作区，调用方自行检查归属
     *
     * @param id 模板 ID
     * @return {@link SysMessageTemplate} 模板；不存在时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    SysMessageTemplate findById(Long id);

    /**
     * 按编码查询一个工作区的模板，不查平台
     *
     * @param tenantId 租户 ID，平台为空
     * @param code     模板编码
     * @return {@link SysMessageTemplate} 模板；不存在时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    SysMessageTemplate findByCode(Long tenantId, String code);

    /**
     * 按编码查询工作区可以使用的模板：本工作区和平台的模板，编码相同时取本工作区的
     *
     * @param tenantId 租户 ID，平台为空
     * @param codes    模板编码
     * @return {@link List} 模板，顺序不保证；不存在的编码不返回
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    List<SysMessageTemplate> findVisibleByCodes(Long tenantId, Collection<String> codes);

    /**
     * 查询工作区可以使用的全部模板：本工作区的模板在前，租户再附上平台的模板，各自按编码排序；编码相同时只取本工作区的
     *
     * @param tenantId 租户 ID，平台为空
     * @return {@link List} 模板
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    List<SysMessageTemplate> findAllVisible(Long tenantId);

    /**
     * 工作区内是否已有该编码的模板
     *
     * @param tenantId 租户 ID，平台为空
     * @param code     模板编码
     * @return {@code boolean} 已有时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    boolean existsByCode(Long tenantId, String code);

    /**
     * 检查是否有租户模板已使用该编码，供平台创建模板前校验
     *
     * @param code 模板编码
     * @return {@code boolean} 已有租户使用时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    boolean existsTenantByCode(String code);

    /**
     * 工作区内是否已有同名模板
     *
     * @param tenantId  租户 ID，平台为空
     * @param name      模板名称
     * @param excludeId 排除的模板 ID，新建时为空
     * @return {@code boolean} 已有时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    boolean existsByName(Long tenantId, String name, Long excludeId);

    /**
     * 新建模板，回填 ID
     *
     * @param template 模板
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    void save(SysMessageTemplate template);

    /**
     * 按版本号更新模板
     *
     * @param template 模板，含读取时的版本号
     * @return {@code boolean} 版本号一致并更新成功为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    boolean update(SysMessageTemplate template);

    /**
     * 按版本号物理删除模板
     *
     * @param id      模板 ID
     * @param version 读取时的版本号
     * @return {@code boolean} 版本号一致并删除成功为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    boolean remove(Long id, Integer version);

    /**
     * 各工作区是否有模板绑定该短信账号
     *
     * @param code 账号编码
     * @return {@code boolean} 有绑定时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    boolean existsBySmsChannelCode(String code);
}
