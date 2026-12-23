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

import cn.zclabs.panova.common.enums.DataScopeType;
import cn.zclabs.panova.infrastructure.datascope.DataScopeAction;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.scaffold.Assembler;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.*;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterFieldDefinition;
import cn.zclabs.panova.modules.system.controller.vo.role.SysRoleDataRuleVO;
import cn.zclabs.panova.modules.system.controller.vo.table.filter.SysTableFilterInitFieldVO;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleDataRule;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysRoleDataRuleDO;
import org.apache.commons.lang3.StringUtils;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * 角色数据规则转换
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@Mapper(config = MapStructConfiguration.class, imports = DataScopeType.class)
public interface SysRoleDataRuleAssembler extends Assembler<SysRoleDataRule, SysRoleDataRuleVO, SysRoleDataRuleDO> {

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @IgnoreIdField
    @IgnoreTenantField
    @IgnoreDeletedField
    @IgnoreAuditAndVersionFields
    @Override
    SysRoleDataRuleDO toDO(SysRoleDataRule entity);

    /**
     * 内置角色的全量规则视图，不来自数据库
     *
     * @param roleId       角色 ID
     * @param resourceCode 数据资源编码
     * @param action       读取或写入操作
     * @return {@link SysRoleDataRuleVO} 内置全量规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "roleId", source = "roleId")
    @Mapping(target = "resourceCode", source = "resourceCode")
    @Mapping(target = "action", source = "action")
    @Mapping(target = "scopeType", expression = "java(DataScopeType.ALL.name())")
    SysRoleDataRuleVO toBuiltinVO(Long roleId, String resourceCode, DataScopeAction action);

    /**
     * 授权字段定义转只读展示字段，归属字段名称按当前语言翻译，业务字段沿用属性名
     *
     * @param spec 字段定义
     * @return {@link SysTableFilterInitFieldVO} 授权字段信息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "fieldKey", source = "fieldKey")
    @Mapping(target = "label", expression = "java(fieldLabel(spec))")
    @Mapping(target = "i18nKey", source = "i18nKey")
    @Mapping(target = "valueKind", source = "valueKind")
    @Mapping(target = "allowedOperators", source = "operators")
    @Mapping(target = "defaultOperator", source = "defaultOperator")
    @Mapping(target = "valueSource", source = "optionType")
    @Mapping(target = "submitTarget", constant = "FILTER")
    @Mapping(target = "queryProperty", source = "property")
    @Mapping(target = "options", source = "options")
    SysTableFilterInitFieldVO toFilterFieldVO(FilterFieldDefinition spec);

    /**
     * 授权字段的显示名称：配置了 i18n 键时按当前语言翻译，否则沿用属性名
     *
     * @param spec 字段定义
     * @return {@link String} 显示名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    default String fieldLabel(FilterFieldDefinition spec) {
        return StringUtils.isNotBlank(spec.i18nKey()) ? I18nUtils.getMessage(spec.i18nKey()) : spec.fieldName();
    }
}
