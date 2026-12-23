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

package cn.zclabs.panova.modules.system.application.assembler;

import cn.zclabs.panova.infrastructure.scaffold.Assembler;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.IgnoreAuditFields;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.IgnoreDeletedField;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.IgnoreTenantField;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.modules.system.api.enums.SettingFieldAccess;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysSettingAccessVO;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysSettingDefinitionVO;
import cn.zclabs.panova.modules.system.domain.entity.SysSettingDefinition;
import cn.zclabs.panova.modules.system.domain.enums.SettingDefinitionType;
import cn.zclabs.panova.modules.system.domain.setting.SettingFieldDefinition;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysSettingDefinitionDO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

/**
 * 设置项定义对象转换器（MapStruct）：定义目录以代码注册表为事实源、由启动期同步维护，仅提供 DO/Entity/VO 互转
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysSettingDefinitionAssembler
    extends Assembler<SysSettingDefinition, SysSettingDefinitionVO, SysSettingDefinitionDO> {

    /**
     * 领域实体 → 数据对象
     *
     * @param entity 领域实体
     * @return {@link SysSettingDefinitionDO} 数据对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Override
    @IgnoreAuditFields
    @IgnoreDeletedField
    @IgnoreTenantField
    SysSettingDefinitionDO toDO(SysSettingDefinition entity);

    /**
     * 字段定义和当前访问级别转视图
     *
     * @param field  字段定义
     * @param access 当前访问级别
     * @return {@link SysSettingAccessVO.Field} 字段访问配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Mapping(target = "locked", source = "field.accessLocked")
    SysSettingAccessVO.Field toFieldAccessVO(SettingFieldDefinition field, SettingFieldAccess access);

    /**
     * 设置组、定义版本和字段访问配置转视图
     *
     * @param type     设置组
     * @param fieldVOs 组内字段的访问配置
     * @param version  定义记录乐观锁版本
     * @return {@link SysSettingAccessVO} 设置组的字段访问配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Mapping(target = "settingKey", source = "type.settingKey")
    @Mapping(target = "settingGroup", source = "type.group.code")
    @Mapping(target = "fields", source = "fieldVOs")
    @Mapping(target = "version", source = "version")
    SysSettingAccessVO toAccessVO(SettingDefinitionType type, List<SysSettingAccessVO.Field> fieldVOs, Integer version);
}
