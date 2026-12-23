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

import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.scaffold.Assembler;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.*;
import cn.zclabs.panova.modules.system.application.dto.customfield.SysCustomFieldDefCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.customfield.SysCustomFieldDefUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.customfield.SysCustomFieldDefVO;
import cn.zclabs.panova.modules.system.controller.vo.table.SysTableCustomFieldVO;
import cn.zclabs.panova.modules.system.domain.entity.SysCustomFieldDef;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysCustomFieldDefDO;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.util.List;

/**
 * 自定义字段定义对象转换器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysCustomFieldDefAssembler
    extends Assembler<SysCustomFieldDef, SysCustomFieldDefVO, SysCustomFieldDefDO>,
    Assembler.Command<SysCustomFieldDef, SysCustomFieldDefCreateDTO, SysCustomFieldDefUpdateDTO> {

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @IgnoreAuditFields
    @IgnoreDeletedField
    @IgnoreTenantField
    @Mapping(target = "optionsJson", source = "options", qualifiedByName = "optionsToJson")
    @Override
    SysCustomFieldDefDO toDO(SysCustomFieldDef entity);

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Mapping(target = "options", source = "optionsJson", qualifiedByName = "jsonToOptions")
    @Override
    SysCustomFieldDef toEntity(SysCustomFieldDefDO dataObject);

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Mapping(target = "options", source = "optionsJson", qualifiedByName = "jsonToOptions")
    @Override
    SysCustomFieldDefVO toVO(SysCustomFieldDefDO dataObject);

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @IgnoreIdField
    @IgnoreAuditAndVersionFields
    @Mapping(target = "status", ignore = true)
    @Override
    SysCustomFieldDef toCreateEntity(SysCustomFieldDefCreateDTO dto);

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @IgnoreAuditFields
    @Mapping(target = "entityCode", ignore = true)
    @Mapping(target = "fieldKey", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Override
    SysCustomFieldDef toUpdateEntity(SysCustomFieldDefUpdateDTO dto);

    /**
     * 仅返回表单和列渲染所需的定义，管理端版本和审计信息不随表格下发
     *
     * @param entity 当前用户可见的字段
     * @return {@link SysTableCustomFieldVO} 表格字段定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    SysTableCustomFieldVO toTableField(SysCustomFieldDef entity);

    /**
     * 静态选项列表序列化为 JSON 字符串
     *
     * @param options 静态选项列表，可为空
     * @return {@link String} JSON 数组字符串，空列表返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Named("optionsToJson")
    default String optionsToJson(List<String> options) {
        if (ObjectUtils.isEmpty(options)) {
            return null;
        }
        return JsonUtils.toJson(options);
    }

    /**
     * JSON 字符串反序列化为静态选项列表
     *
     * @param optionsJson JSON 数组字符串，可为空
     * @return {@link List} 选项字符串列表，空白时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Named("jsonToOptions")
    default List<String> jsonToOptions(String optionsJson) {
        if (StringUtils.isBlank(optionsJson)) {
            return null;
        }
        return JsonUtils.fromJsonList(optionsJson, String.class);
    }
}
