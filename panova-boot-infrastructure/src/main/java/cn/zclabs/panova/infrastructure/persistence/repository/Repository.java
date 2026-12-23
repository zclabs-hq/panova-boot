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

package cn.zclabs.panova.infrastructure.persistence.repository;

import cn.zclabs.panova.common.core.RPage;

import java.io.Serializable;
import java.util.Collection;
import java.util.List;

/**
 * 定义领域实体写入和实体、视图查询的仓储契约，DTO 与实体转换由应用层负责
 * 事务、数据范围和租户限制由调用方及具体持久化配置提供，接口本身不执行这些检查
 *
 * @param <ENTITY> 领域实体类型
 * @param <VO>     视图对象类型
 * @param <QUERY>  分页查询 DTO
 * @param <ID>     主键类型
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
public interface Repository<ENTITY, VO, QUERY, ID extends Serializable> {

    /**
     * 分页查询
     *
     * @param queryDTO 分页查询条件
     * @return {@link RPage} 分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    RPage<VO> findPage(QUERY queryDTO);

    /**
     * 根据 ID 查询领域实体
     *
     * @param id 主键 ID
     * @return {@code ENTITY} 领域实体；不存在返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    ENTITY findById(ID id);

    /**
     * 根据 ID 查询视图对象
     *
     * @param id 主键 ID
     * @return {@code VO} 视图对象；不存在返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    VO findVOById(ID id);

    /**
     * 根据 ID 集合查询领域实体列表
     *
     * @param ids 主键 ID 集合
     * @return {@link List} 领域实体列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    List<ENTITY> findByIds(Collection<ID> ids);

    /**
     * 保存实体（新增）
     *
     * @param entity 领域实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    void save(ENTITY entity);

    /**
     * 更新实体
     *
     * @param entity 领域实体
     * @return {@code boolean} 是否更新了记录，false 可能表示记录未命中、范围受限或版本不匹配，不能据此区分原因
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    boolean update(ENTITY entity);

    /**
     * 根据 ID 删除
     *
     * @param id 主键 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    void remove(ID id);

    /**
     * 根据 ID 集合批量删除
     *
     * @param ids 主键 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    void removeByIds(Collection<ID> ids);
}
