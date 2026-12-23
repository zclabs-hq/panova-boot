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
import cn.zclabs.panova.modules.system.application.dto.setting.SysSettingDefinitionQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysSettingDefinitionVO;
import cn.zclabs.panova.modules.system.domain.entity.SysSettingDefinition;

import java.util.Collection;
import java.util.List;

/**
 * 设置项定义仓储接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
public interface SysSettingDefinitionRepository
    extends Repository<SysSettingDefinition, SysSettingDefinitionVO, SysSettingDefinitionQueryDTO, Long> {

    /**
     * 根据设置 key 查询定义
     *
     * @param settingKey 设置 key
     * @return {@link SysSettingDefinition} 定义实体；不存在返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    SysSettingDefinition findByKey(String settingKey);

    /**
     * 一次读取指定设置组的定义，包含禁用项，由调用方校验
     *
     * @param settingKeys 设置组 key
     * @return {@link List} 已存在的定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    List<SysSettingDefinition> findByKeys(Collection<String> settingKeys);

    /**
     * 查询全部定义（含禁用），供启动期对账同步核对代码注册表与数据库目录两侧
     *
     * @return {@link List} 定义实体列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    List<SysSettingDefinition> findAll();

    /**
     * 批量新增定义（启动期对账同步补插代码注册表中缺失的定义）
     *
     * @param definitions 定义实体集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    void saveAll(Collection<SysSettingDefinition> definitions);

    /**
     * 批量更新定义（启动期对账同步回写代码属字段、恢复启用或禁用代码已移除的定义）
     *
     * @param definitions 定义实体集合
     * @return {@code boolean} 全部更新成功返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    boolean updateAll(Collection<SysSettingDefinition> definitions);

}
