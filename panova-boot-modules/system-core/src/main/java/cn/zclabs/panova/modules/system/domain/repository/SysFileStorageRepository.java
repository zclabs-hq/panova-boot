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
import cn.zclabs.panova.modules.system.application.dto.file.SysFileStorageQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileStorageVO;
import cn.zclabs.panova.modules.system.domain.entity.SysFileStorage;

import java.util.List;

/**
 * 文件存储实例配置仓储；表不按租户隔离，读取不受当前工作区影响
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-01
 */
public interface SysFileStorageRepository
    extends Repository<SysFileStorage, SysFileStorageVO, SysFileStorageQueryDTO, Long> {

    /**
     * 按存储标识读取未删除的配置
     *
     * @param code 存储标识
     * @return {@link SysFileStorage} 配置，不存在时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    SysFileStorage findByCode(String code);

    /**
     * 读取平台默认存储
     *
     * @return {@link SysFileStorage} 默认存储，未设置时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    SysFileStorage findDefault();

    /**
     * 读取全部未删除的配置，默认存储在前，其余按创建时间排列
     *
     * @return {@link List} 存储配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    List<SysFileStorage> findAll();

    /**
     * 存储标识是否已被未删除的配置使用
     *
     * @param code 存储标识
     * @return {@code boolean} 已使用时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    boolean existsByCode(String code);

    /**
     * 修改状态并递增版本
     *
     * @param id     配置 ID
     * @param status 目标状态
     * @return {@code int} 更新行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    int updateStatus(Long id, Integer status);

    /**
     * 将当前默认存储改为非默认，需与 {@link #markDefault(Long)} 在同一事务中执行
     *
     * @return {@code int} 更新行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    int clearDefault();

    /**
     * 将启用的配置设为默认存储
     *
     * @param id 配置 ID
     * @return {@code int} 更新行数；配置不存在或已停用时为 0
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    int markDefault(Long id);
}
