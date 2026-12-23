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
import cn.zclabs.panova.modules.system.application.dto.table.filter.SysTableFilterFieldQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.table.filter.SysTableFilterFieldVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTableFilterField;

import java.util.Collection;
import java.util.List;

/**
 * 筛选字段配置仓储
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
public interface SysTableFilterFieldRepository
    extends Repository<SysTableFilterField, SysTableFilterFieldVO, SysTableFilterFieldQueryDTO, Long> {

    /**
     * 查询一张表当前启用的字段
     *
     * @param tableKey 表格标识
     * @return {@link List} 按展示顺序排列的字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    List<SysTableFilterFieldVO> findEnabledByTableKey(String tableKey);

    /**
     * 查询一张表的全部配置，包含停用记录，供配置页标记整表已配置状态
     *
     * @param tableKey 表格标识
     * @return {@link List} 按展示顺序排列的全部配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    List<SysTableFilterFieldVO> findAllByTableKey(String tableKey);

    /**
     * 按表格和字段标识查询现有配置
     *
     * @param tableKey 表格标识
     * @param fieldKey 字段标识
     * @return {@link SysTableFilterFieldVO} 配置，不存在时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    SysTableFilterFieldVO findVOByIdentity(String tableKey, String fieldKey);

    /**
     * 查出全部配置（含停用），启动时对照目录用
     *
     * @return {@link List} 配置实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    List<SysTableFilterField> findAll();

    /**
     * 批量插入；启动时只补目录里还没有的行
     *
     * @param fields 配置实体集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    void saveAll(Collection<SysTableFilterField> fields);
}
