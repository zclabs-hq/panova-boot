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
import cn.zclabs.panova.modules.system.application.dto.customfield.SysCustomFieldDefQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.customfield.SysCustomFieldDefVO;
import cn.zclabs.panova.modules.system.domain.entity.SysCustomFieldDef;

import java.util.Collection;
import java.util.List;

/**
 * 租户自定义字段定义仓储接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
public interface SysCustomFieldDefRepository
    extends Repository<SysCustomFieldDef, SysCustomFieldDefVO, SysCustomFieldDefQueryDTO, Long> {

    /**
     * 检查当前租户指定实体下是否已存在相同字段键
     *
     * @param entityCode 业务实体编码
     * @param fieldKey   字段键
     * @return {@code boolean} 已存在时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    boolean existsByEntityCodeAndFieldKey(String entityCode, String fieldKey);

    /**
     * 查询当前租户指定实体下全部已启用的字段定义实体，按排序升序排列
     *
     * @param entityCode 业务实体编码
     * @return {@link List} 已启用的自定义字段定义列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    List<SysCustomFieldDef> findEnabledByEntityCode(String entityCode);

    /**
     * 查询当前租户指定实体集合下已启用且开启字段权限的自定义字段定义，按实体编码、排序与主键升序排列
     *
     * @param entityCodes 业务实体编码集合
     * @return {@link List} 受控且已启用的自定义字段定义列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    List<SysCustomFieldDef> findControlledEnabledByEntityCodes(Collection<String> entityCodes);

    /**
     * 按预期版本原子切换自定义字段启停状态并递增版本号
     *
     * @param id              字段定义 ID
     * @param status          目标状态，0 停用，1 启用
     * @param expectedVersion 预期乐观锁版本号
     * @return {@code boolean} 恰好更新 1 行时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean updateStatusByVersion(Long id, Integer status, Integer expectedVersion);

    /**
     * 按预期版本原子逻辑删除自定义字段定义并递增版本号
     *
     * @param id              字段定义 ID
     * @param expectedVersion 预期乐观锁版本号
     * @return {@code boolean} 恰好删除 1 行时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean removeByIdAndVersion(Long id, Integer expectedVersion);
}
