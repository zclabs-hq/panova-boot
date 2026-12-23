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
import cn.zclabs.panova.modules.system.application.dto.dict.item.SysDictItemQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.dict.item.SysDictItemVO;
import cn.zclabs.panova.modules.system.domain.entity.SysDictItem;

import java.util.Collection;
import java.util.List;

/**
 * 字典项仓储接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
public interface SysDictItemRepository extends Repository<SysDictItem, SysDictItemVO, SysDictItemQueryDTO, Long> {

    /**
     * 按字典编码查询启用状态字典项列表（按 sort 升序）
     *
     * @param dictCode 字典编码
     * @return {@link List} 字典项 返回对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    List<SysDictItemVO> findEnabledByCode(String dictCode);

    /**
     * 查询全部启用状态字典项列表（按 dictCode、sort 升序），用于前端全量下拉选项
     *
     * @return {@link List} 全部启用字典项 返回对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    List<SysDictItemVO> findAllEnabled();

    /**
     * 按字典 ID 集合批量逻辑删除字典项（用于批量删除字典时级联）
     *
     * @param dictIds 字典 ID 列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    void removeByDictIds(Collection<Long> dictIds);

    /**
     * 查询字典下的全部字典项（含停用），供启动时核对枚举取值
     *
     * @param dictId 字典 ID
     * @return {@link List} 字典项实体列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    List<SysDictItem> findByDictId(Long dictId);

    /**
     * 按字典 ID 集合批量查询全部字典项（含停用），供启动时批量核对枚举取值
     *
     * @param dictIds 字典 ID 集合
     * @return {@link List} 字典项实体列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    List<SysDictItem> findByDictIds(Collection<Long> dictIds);

    /**
     * 批量新增字典项，供启动时补建枚举中缺少的值
     *
     * @param items 字典项实体集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    void saveAll(Collection<SysDictItem> items);
}
