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

import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.common.filter.FilterOptionType;
import cn.zclabs.panova.common.filter.FilterSubmitTarget;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.scaffold.Assembler;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.*;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterFieldDefinition;
import cn.zclabs.panova.modules.system.application.dto.table.filter.SysTableFilterFieldCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.table.filter.SysTableFilterFieldUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.table.filter.SysTableFilterCandidateFieldVO;
import cn.zclabs.panova.modules.system.controller.vo.table.filter.SysTableFilterFieldVO;
import cn.zclabs.panova.modules.system.controller.vo.table.filter.SysTableFilterInitFieldVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTableFilterField;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysTableFilterFieldDO;
import org.apache.commons.lang3.EnumUtils;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.util.List;

/**
 * 筛选字段配置在请求、领域和持久化对象之间的转换
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-07
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysTableFilterFieldAssembler
    extends Assembler<SysTableFilterField, SysTableFilterFieldVO, SysTableFilterFieldDO>,
    Assembler.Command<SysTableFilterField, SysTableFilterFieldCreateDTO, SysTableFilterFieldUpdateDTO> {

    @Override
    @Mapping(target = "allowedOperators", source = "allowedOperators")
    @Mapping(target = "defaultValue", source = "defaultValue", qualifiedByName = "deserializeDefaultValue")
    @Mapping(target = "queryRequired", source = "queryRequired")
    SysTableFilterFieldVO toVO(SysTableFilterFieldDO dataObject);

    /**
     * 把领域实体转换为配置页结果
     *
     * @param entity 筛选字段实体
     * @return {@link SysTableFilterFieldVO} 配置页字段记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    @Mapping(target = "allowedOperators", source = "allowedOperators")
    @Mapping(target = "defaultValue", source = "defaultValue", qualifiedByName = "deserializeDefaultValue")
    @Mapping(target = "queryRequired", source = "queryRequired")
    SysTableFilterFieldVO toVO(SysTableFilterField entity);

    @Override
    @IgnoreIdField
    @IgnoreAuditAndVersionFields
    @Mapping(target = "allowedOperators", source = "allowedOperators")
    @Mapping(target = "valueKind", ignore = true)
    @Mapping(target = "valueSource", ignore = true)
    @Mapping(target = "valueSourceKey", ignore = true)
    @Mapping(target = "defaultValue", source = "defaultValue", qualifiedByName = "serializeDefaultValue")
    @Mapping(target = "queryRequired", source = "queryRequired")
    @Mapping(target = "filterActive", ignore = true)
    @Mapping(target = "submitTarget", ignore = true)
    SysTableFilterField toCreateEntity(SysTableFilterFieldCreateDTO dto);

    @Override
    @IgnoreAuditFields
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "allowedOperators", source = "allowedOperators")
    @Mapping(target = "tableKey", ignore = true)
    @Mapping(target = "fieldKey", ignore = true)
    @Mapping(target = "valueKind", ignore = true)
    @Mapping(target = "valueSource", ignore = true)
    @Mapping(target = "valueSourceKey", ignore = true)
    @Mapping(target = "defaultValue", source = "defaultValue", qualifiedByName = "serializeDefaultValue")
    @Mapping(target = "queryRequired", source = "queryRequired")
    @Mapping(target = "filterActive", ignore = true)
    @Mapping(target = "submitTarget", ignore = true)
    SysTableFilterField toUpdateEntity(SysTableFilterFieldUpdateDTO dto);

    @Override
    @IgnoreAuditFields
    @IgnoreDeletedField
    @IgnoreTenantField
    @Mapping(target = "queryRequired", source = "queryRequired")
    SysTableFilterFieldDO toDO(SysTableFilterField entity);

    /**
     * 把代码目录字段转成设置页候选字段
     * <p>
     * 只复制目录建议值，已保存配置由调用方传入；目录失效原因不在这次转换里填写，首次启用的必备查询固定为否
     *
     * @param spec          代码目录字段
     * @param configuration 已保存配置，尚未保存时为空
     * @return {@link SysTableFilterCandidateFieldVO} 候选字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    @Mapping(target = "fieldKey", source = "spec.fieldKey")
    @Mapping(target = "label", source = "spec.fieldName")
    @Mapping(target = "i18nKey", source = "spec.i18nKey")
    @Mapping(target = "valueKind", source = "spec.valueKind")
    @Mapping(target = "allowedOperators", source = "spec.operators")
    @Mapping(target = "defaultOperator", source = "spec.defaultOperator")
    @Mapping(target = "valueSourceTypes", source = "spec", qualifiedByName = "candidateValueSourceTypes")
    @Mapping(target = "valueSourceKey", source = "spec.optionKey")
    @Mapping(target = "submitTarget", source = "spec.submitTarget")
    @Mapping(target = "queryProperty", source = "spec.property")
    @Mapping(target = "emptyQueryValue", source = "spec.emptyQueryValue")
    @Mapping(target = "recommendedDefaultValue", source = "spec.recommendedDefaultValue")
    @Mapping(target = "basicBarVisible", source = "spec.defaultVisible")
    @Mapping(target = "basicBarPinned", source = "spec.fixed")
    @Mapping(target = "queryRequired", constant = "false")
    @Mapping(target = "basicBarWidth", source = "spec.layoutSpan")
    @Mapping(target = "basicBarMaxWidth", source = "spec.layoutSpanMax")
    @Mapping(target = "invalidReason", ignore = true)
    @Mapping(target = "configuration", source = "configuration")
    SysTableFilterCandidateFieldVO toCandidate(FilterFieldDefinition spec,
                                               SysTableFilterCandidateFieldVO.ConfigurationState configuration);

    /**
     * 读取目录字段允许的选项来源
     * <p>
     * 该方法不是记录组件，MapStruct 不能按属性名直接映射
     *
     * @param spec 代码目录字段，为空时没有可选来源
     * @return {@link List} 允许的选项来源
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    @Named("candidateValueSourceTypes")
    default List<FilterOptionType> candidateValueSourceTypes(FilterFieldDefinition spec) {
        return spec == null ? List.of() : spec.allowedOptionTypes();
    }

    /**
     * 把数据库中的 JSON 操作符数组还原为枚举列表
     *
     * @param allowedOperators JSON 操作符数组
     * @return {@link List} 操作符枚举列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    default List<FilterOperator> toOperators(String allowedOperators) {
        try {
            return JsonUtils.fromJsonList(allowedOperators, FilterOperator.class);
        } catch (RuntimeException exception) {
            return List.of();
        }
    }

    /**
     * 容错解析数据库中的默认操作符，无法识别的值交给配置校验标成不匹配
     *
     * @param operatorCode 操作符编码
     * @return {@link FilterOperator} 操作符枚举，未知或为空时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    default FilterOperator toOperator(String operatorCode) {
        return EnumUtils.getEnum(FilterOperator.class, operatorCode);
    }

    /**
     * 写入时只保存操作符代码数组
     *
     * @param operators 操作符枚举列表
     * @return {@link String} JSON 操作符数组
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    default String toOperatorCodes(List<FilterOperator> operators) {
        return JsonUtils.toJson(operators);
    }

    /**
     * 把默认筛选值序列化为 JSON；未配置时保持数据库空值
     *
     * @param value 默认筛选值
     * @return {@link String} JSON 文本，未配置时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    @Named("serializeDefaultValue")
    default String serializeDefaultValue(Object value) {
        return JsonUtils.toJson(value);
    }

    /**
     * 读取默认筛选值；未配置或无法解析时返回 {@code null}
     *
     * @param value 默认筛选值 JSON
     * @return {@link Object} JSON 节点，未配置或无法解析时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    @Named("deserializeDefaultValue")
    default Object deserializeDefaultValue(String value) {
        return JsonUtils.fromJson(value, Object.class);
    }

    /**
     * 与代码定义匹配的字段转前端运行时元数据：展示配置取数据库，排序能力和查询属性取目录
     *
     * @param config   数据库中的字段配置
     * @param spec     目录中的字段定义
     * @param submitTo 实际提交位置
     * @return {@link SysTableFilterInitFieldVO} 运行时字段元数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    @Mapping(target = "fieldKey", source = "config.fieldKey")
    @Mapping(target = "label", source = "config.fieldName")
    @Mapping(target = "i18nKey", source = "config.i18nKey")
    @Mapping(target = "valueKind", source = "config.valueKind")
    @Mapping(target = "defaultOperator", source = "config.defaultOperator")
    @Mapping(target = "basicBarVisible", source = "config.basicBarVisible", qualifiedByName = "isTrue")
    @Mapping(target = "basicBarPinned", source = "config.basicBarPinned", qualifiedByName = "isTrue")
    @Mapping(target = "queryRequired", source = "config.queryRequired", qualifiedByName = "isTrue")
    @Mapping(target = "basicBarWidth", source = "config.basicBarWidth",
        defaultExpression = "java(SysTableFilterField.DEFAULT_BASIC_BAR_WIDTH)")
    @Mapping(target = "basicBarMaxWidth", source = "config.basicBarMaxWidth",
        defaultExpression = "java(spec.layoutSpanMax())")
    @Mapping(target = "submitTarget", source = "submitTo")
    @Mapping(target = "queryProperty", source = "spec.property")
    @Mapping(target = "options", ignore = true)
    SysTableFilterInitFieldVO toRuntimeVO(SysTableFilterFieldVO config, FilterFieldDefinition spec,
                                          FilterSubmitTarget submitTo);

    /**
     * 候选字段的配置状态
     *
     * @param config        数据库中的字段配置
     * @param submitTo      解析后的提交位置，无法识别时为空
     * @param invalidReason 与当前目录不匹配的原因，匹配时为空
     * @return {@link SysTableFilterCandidateFieldVO.ConfigurationState} 配置状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    @Mapping(target = "submitTarget", source = "submitTo")
    @Mapping(target = "valid", expression = "java(invalidReason == null)")
    SysTableFilterCandidateFieldVO.ConfigurationState toConfigurationState(SysTableFilterFieldVO config,
                                                                           FilterSubmitTarget submitTo,
                                                                           String invalidReason);

    /**
     * 0/1 开关转布尔值，为空时视为关闭
     *
     * @param value 开关值
     * @return {@code boolean} 是否开启
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    @Named("isTrue")
    default boolean isTrue(Integer value) {
        return FlagUtils.isTrue(value);
    }
}
