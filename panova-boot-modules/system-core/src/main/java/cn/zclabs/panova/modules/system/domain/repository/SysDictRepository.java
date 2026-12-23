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
import cn.zclabs.panova.modules.system.application.dto.dict.SysDictQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.dict.SysDictVO;
import cn.zclabs.panova.modules.system.domain.entity.SysDict;

import java.util.Collection;
import java.util.List;

/**
 * 字典仓储接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
public interface SysDictRepository extends Repository<SysDict, SysDictVO, SysDictQueryDTO, Long> {

    /**
     * 根据字典编码查询
     *
     * @param code 字典编码
     * @return {@link SysDict} 字典实体；不存在返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    SysDict findByCode(String code);

    /**
     * 根据字典编码集合批量查询，供启动时一次性加载全部枚举字典
     *
     * @param codes 字典编码集合
     * @return {@link List} 字典实体列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    List<SysDict> findByCodes(Collection<String> codes);

    /**
     * 查询当前可见字典中同类字典的最大排序
     *
     * @param builtin 是否内置字典
     * @return {@link Integer} 最大排序；没有同类字典时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    Integer findMaxSort(boolean builtin);
}
