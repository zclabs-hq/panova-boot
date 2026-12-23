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
import cn.zclabs.panova.modules.system.application.dto.setting.SysSettingValueQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysSettingValueVO;
import cn.zclabs.panova.modules.system.domain.entity.SysSettingValue;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 设置取值仓储接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
public interface SysSettingValueRepository extends Repository<SysSettingValue, SysSettingValueVO, SysSettingValueQueryDTO, Long> {

    /**
     * 按 (scopeType, scopeId, settingKey) 精确查询单条取值
     *
     * @param scopeType  归属类型
     * @param scopeId    归属 ID
     * @param settingKey 设置 key
     * @return {@link SysSettingValue} 取值实体；不存在返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    SysSettingValue findByScope(Integer scopeType, Long scopeId, String settingKey);

    /**
     * 查询指定归属下的设置值并建立 key 索引
     *
     * @param scopeType   归属类型
     * @param scopeId     归属 ID
     * @param settingKeys 设置组 key 集合
     * @return {@link Map} 设置组 key 到 JSON 值的映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    Map<String, String> findValuesByScopeAndKeys(Integer scopeType, Long scopeId, Collection<String> settingKeys);

    /**
     * 按归属范围和键批量查询设置值记录（含 ID、值与乐观锁版本号）
     *
     * @param scopeType   归属类型
     * @param scopeId     归属 ID
     * @param settingKeys 设置组 key 集合
     * @return {@link Map} 设置组 key 到实体快照的映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    Map<String, SysSettingValue> findByScopeAndKeys(Integer scopeType, Long scopeId, Collection<String> settingKeys);

    /**
     * 查询指定设置组的全部租户值
     *
     * @param settingKey 设置组 key
     * @return {@link List} 租户值实体列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    List<SysSettingValue> findTenantValuesByKey(String settingKey);

    /**
     * 按 ID 和预期版本号条件逻辑删除设置值并推进版本
     *
     * @param id              设置值 ID
     * @param expectedVersion 预期乐观锁版本
     * @return {@code boolean} 恰好更新 1 行时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean removeByIdAndVersion(Long id, Integer expectedVersion);

    /**
     * 批量保存设置取值
     * <p>
     * 仅用于确定不存在既有取值的场景（如新建租户初始化）；重复的 (scopeType, scopeId, settingKey)
     * 会命中唯一约束冲突，需要覆盖既有取值时请改用逐条保存
     *
     * @param values 取值实体列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    void saveAll(List<SysSettingValue> values);

    /**
     * 批量更新设置值
     *
     * @param values 设置值实体
     * @return {@code boolean} 全部更新成功返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    boolean updateAll(Collection<SysSettingValue> values);
}
