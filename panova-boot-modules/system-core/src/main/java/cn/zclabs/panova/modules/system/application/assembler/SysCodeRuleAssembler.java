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

import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.*;
import cn.zclabs.panova.modules.system.api.coderule.CodeVariables;
import cn.zclabs.panova.modules.system.api.enums.CodeDateSource;
import cn.zclabs.panova.modules.system.api.enums.CodeOverflowPolicy;
import cn.zclabs.panova.modules.system.api.enums.CodeResetCycle;
import cn.zclabs.panova.modules.system.api.enums.CodeSegmentType;
import cn.zclabs.panova.modules.system.application.dto.coderule.SysCodeRuleConfigDTO;
import cn.zclabs.panova.modules.system.application.dto.coderule.SysCodeRuleCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.coderule.SysCodeRuleUpdateDTO;
import cn.zclabs.panova.modules.system.application.dto.coderule.SysCodeVariableDTO;
import cn.zclabs.panova.modules.system.controller.vo.coderule.SysCodeCapacityVO;
import cn.zclabs.panova.modules.system.controller.vo.coderule.SysCodeDateFormatVO;
import cn.zclabs.panova.modules.system.controller.vo.coderule.SysCodeRuleVO;
import cn.zclabs.panova.modules.system.controller.vo.coderule.SysCodeVariableVO;
import cn.zclabs.panova.modules.system.domain.entity.SysCodeRule;
import cn.zclabs.panova.modules.system.domain.enums.CodeDateFormat;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysCodeRuleDO;
import org.apache.commons.lang3.EnumUtils;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.PropertyKey;
import org.mapstruct.*;

import java.time.LocalDate;
import java.time.temporal.ChronoField;
import java.util.List;
import java.util.stream.Stream;

/**
 * 编码规则的对象与 JSON 转换，空列表转为空列表
 * 未知规则枚举直接拒绝，未知段类型交给 {@link SysCodeRule#validate()} 按位置报错
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */
@Mapper(config = MapStructConfiguration.class, imports = {CommonStatus.class, List.class})
public interface SysCodeRuleAssembler {

    /**
     * 内置变量名称的 i18n 键模板，参数为变量编码
     */
    String BUILT_IN_VARIABLE_NAME_KEY = "code.var.built-in.%s";

    /**
     * 数据对象转领域实体，JSON 列还原为类型化字段
     *
     * @param dataObject 数据对象
     * @return {@link SysCodeRule} 领域实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Mapping(target = "variables", qualifiedByName = "variablesFromJson")
    @Mapping(target = "segments", qualifiedByName = "segmentsFromJson")
    @Mapping(target = "sequenceDimensions", qualifiedByName = "dimensionsFromJson")
    SysCodeRule toEntity(SysCodeRuleDO dataObject);

    /**
     * 领域实体转数据对象，审计和删除字段由持久化层维护
     * <p>
     * 租户规则沿用平台规则的名称、最大长度和业务变量，这三列不写入
     *
     * @param entity 领域实体
     * @return {@link SysCodeRuleDO} 数据对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @IgnoreAuditFields
    @IgnoreDeletedField
    @Mapping(target = "ruleName", expression = "java(entity.isTenantRule() ? null : entity.getRuleName())")
    @Mapping(target = "maxLength", expression = "java(entity.isTenantRule() ? null : entity.getMaxLength())")
    @Mapping(target = "variables", expression = "java(entity.isTenantRule() ? null : variablesToJson(entity.getVariables()))")
    @Mapping(target = "segments", qualifiedByName = "segmentsToJson")
    @Mapping(target = "sequenceDimensions", qualifiedByName = "dimensionsToJson")
    SysCodeRuleDO toDO(SysCodeRule entity);

    /**
     * 新建平台规则，规则配置平铺到实体，状态缺省启用
     *
     * @param createDTO 新建请求
     * @return {@link SysCodeRule} 待保存的平台规则
     * @throws BizException 重置周期、日期来源或溢出策略无法识别时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @IgnoreIdField
    @IgnoreAuditAndVersionFields
    @Mapping(target = "tenantId", ignore = true)
    @Mapping(target = "ruleCode", qualifiedByName = "trim")
    @Mapping(target = "ruleName", qualifiedByName = "trim")
    @Mapping(target = ".", source = "config")
    @Mapping(target = "status", source = "config.status", defaultExpression = "java(CommonStatus.ENABLED.getCode())")
    SysCodeRule toEntity(SysCodeRuleCreateDTO createDTO);

    /**
     * 修改平台规则的名称、最大长度、业务变量和配置，编码、归属和版本号保持读取时的值
     *
     * @param updateDTO 修改请求
     * @param entity    已读取的平台规则
     * @throws BizException 重置周期、日期来源或溢出策略无法识别时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @IgnoreIdField
    @IgnoreAuditAndVersionFields
    @Mapping(target = "tenantId", ignore = true)
    @Mapping(target = "ruleCode", ignore = true)
    @Mapping(target = "ruleName", qualifiedByName = "trim")
    @Mapping(target = ".", source = "config")
    @Mapping(target = "sequenceDimensions", source = "config.sequenceDimensions", defaultExpression = "java(List.of())")
    @Mapping(target = "status", source = "config.status", defaultExpression = "java(CommonStatus.ENABLED.getCode())")
    void updateEntity(SysCodeRuleUpdateDTO updateDTO, @MappingTarget SysCodeRule entity);

    /**
     * 只覆盖规则配置，名称、最大长度和业务变量不变，状态缺省启用
     *
     * @param config 规则配置
     * @param entity 待修改的规则
     * @throws BizException 重置周期、日期来源或溢出策略无法识别时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "segments", source = "segments")
    @Mapping(target = "resetCycle", source = "resetCycle")
    @Mapping(target = "sequenceDimensions", source = "sequenceDimensions", defaultExpression = "java(List.of())")
    @Mapping(target = "dateSource", source = "dateSource")
    @Mapping(target = "overflowPolicy", source = "overflowPolicy")
    @Mapping(target = "status", source = "status", defaultExpression = "java(CommonStatus.ENABLED.getCode())")
    void updateConfig(SysCodeRuleConfigDTO config, @MappingTarget SysCodeRule entity);

    /**
     * 只带规则配置的新规则，用于预览
     *
     * @param config 规则配置
     * @return {@link SysCodeRule} 只带配置的规则
     * @throws BizException 重置周期、日期来源或溢出策略无法识别时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @InheritConfiguration(name = "updateConfig")
    SysCodeRule toEntity(SysCodeRuleConfigDTO config);

    /**
     * 原样复制平台规则的配置作为租户规则，默认启用；名称、最大长度和业务变量沿用平台规则，不复制
     *
     * @param platform 平台规则
     * @param tenantId 租户 ID
     * @return {@link SysCodeRule} 只带配置的租户规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "tenantId", source = "tenantId")
    @Mapping(target = "ruleCode", source = "platform.ruleCode")
    @Mapping(target = "segments", source = "platform.segments")
    @Mapping(target = "resetCycle", source = "platform.resetCycle")
    @Mapping(target = "sequenceDimensions", source = "platform.sequenceDimensions")
    @Mapping(target = "dateSource", source = "platform.dateSource")
    @Mapping(target = "overflowPolicy", source = "platform.overflowPolicy")
    @Mapping(target = "status", expression = "java(CommonStatus.ENABLED.getCode())")
    SysCodeRule toTenantRule(SysCodeRule platform, Long tenantId);

    /**
     * 规则实体转视图，显示名称按当前语言翻译，可用变量含内置变量
     *
     * @param entity              规则实体，租户规则已沿用平台规则的名称、最大长度和变量
     * @param platform            同编码的平台规则，平台规则传自己，已不存在时为 {@code null}
     * @param previewCode         列表预览编号，不兼容或渲染失败时为空
     * @param incompatibleMessage 不兼容原因（已翻译），兼容时为空
     * @return {@link SysCodeRuleVO} 规则视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Mapping(target = "id", source = "entity.id")
    @Mapping(target = "tenantId", source = "entity.tenantId")
    @Mapping(target = "ruleCode", source = "entity.ruleCode")
    @Mapping(target = "ruleName", source = "entity.ruleName")
    @Mapping(target = "displayName", source = "entity.ruleName", qualifiedByName = "translate")
    @Mapping(target = "maxLength", source = "entity.maxLength")
    @Mapping(target = "variables", source = "entity.variables", qualifiedByName = "variableVOs")
    @Mapping(target = "segments", source = "entity.segments")
    @Mapping(target = "resetCycle", source = "entity.resetCycle")
    @Mapping(target = "sequenceDimensions", source = "entity.sequenceDimensions")
    @Mapping(target = "dateSource", source = "entity.dateSource")
    @Mapping(target = "overflowPolicy", source = "entity.overflowPolicy")
    @Mapping(target = "status", source = "entity.status")
    @Mapping(target = "incompatible", expression = "java(incompatibleMessage != null)")
    @Mapping(target = "platformRuleId", expression = "java(entity.isTenantRule() && platform != null ? platform.getId() : null)")
    @Mapping(target = "platformRuleVersion", expression = "java(entity.isTenantRule() && platform != null ? platform.getVersion() : null)")
    @Mapping(target = "version", source = "entity.version")
    SysCodeRuleVO toRuleVO(SysCodeRule entity, SysCodeRule platform, String previewCode, String incompatibleMessage);

    /**
     * 业务变量请求转领域变量，空元素转成空变量，由校验报告
     *
     * @param variables 业务变量请求，可为空
     * @return {@link List} 领域变量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    List<SysCodeRule.Variable> toVariables(List<SysCodeVariableDTO> variables);

    /**
     * 单个业务变量请求转领域变量，为空时转成空变量
     *
     * @param variable 业务变量请求
     * @return {@link SysCodeRule.Variable} 领域变量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @BeanMapping(nullValueMappingStrategy = NullValueMappingStrategy.RETURN_DEFAULT)
    SysCodeRule.Variable toVariable(SysCodeVariableDTO variable);

    /**
     * 领域变量转为用于 JSON 存储的 DTO
     *
     * @param variables 领域变量
     * @return {@link List} 用于 JSON 存储的业务变量 DTO
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    List<SysCodeVariableDTO> toVariableDTOs(List<SysCodeRule.Variable> variables);

    /**
     * 业务变量转视图
     *
     * @param variable 领域变量
     * @return {@link SysCodeVariableVO} 业务变量视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Mapping(target = "displayName", source = "name", qualifiedByName = "translate")
    @Mapping(target = "builtIn", constant = "false")
    SysCodeVariableVO toVariableVO(SysCodeRule.Variable variable);

    /**
     * 内置变量转视图
     *
     * @param variable 内置变量，名称是 i18n 键
     * @return {@link SysCodeVariableVO} 内置变量视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @InheritConfiguration(name = "toVariableVO")
    @Mapping(target = "builtIn", constant = "true")
    SysCodeVariableVO toBuiltInVariableVO(SysCodeRule.Variable variable);

    /**
     * 段请求转领域段，空元素转成空段，由校验带位置报告
     *
     * @param segments 段请求，可为空
     * @return {@link List} 领域段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    List<SysCodeRule.Segment> toSegments(List<SysCodeRuleConfigDTO.Segment> segments);

    /**
     * 单个段请求转领域段，为空时转成空段
     *
     * @param segment 段请求
     * @return {@link SysCodeRule.Segment} 领域段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @BeanMapping(nullValueMappingStrategy = NullValueMappingStrategy.RETURN_DEFAULT)
    SysCodeRule.Segment toSegment(SysCodeRuleConfigDTO.Segment segment);

    /**
     * 领域段转为用于 JSON 存储的 DTO
     *
     * @param segments 领域段
     * @return {@link List} 用于 JSON 存储的段 DTO
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    List<SysCodeRuleConfigDTO.Segment> toSegmentDTOs(List<SysCodeRule.Segment> segments);

    /**
     * 周期容量转视图
     *
     * @param rule     规则
     * @param sequence 流水号段
     * @param maxCount 一个重置周期内最多能发出的编号数量
     * @return {@link SysCodeCapacityVO} 周期容量视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Mapping(target = "sequenceLength", source = "sequence.length")
    SysCodeCapacityVO toCapacityVO(SysCodeRule rule, SysCodeRule.Segment sequence, long maxCount);

    /**
     * 业务变量声明 JSON 转领域变量
     *
     * @param json 业务变量声明 JSON，可为空
     * @return {@link List} 领域变量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Named("variablesFromJson")
    default List<SysCodeRule.Variable> variablesFromJson(String json) {
        return toVariables(JsonUtils.fromJsonList(json, SysCodeVariableDTO.class));
    }

    /**
     * 领域变量转业务变量声明 JSON
     *
     * @param variables 领域变量
     * @return {@link String} 业务变量声明 JSON
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Named("variablesToJson")
    default String variablesToJson(List<SysCodeRule.Variable> variables) {
        return JsonUtils.toJson(toVariableDTOs(variables));
    }

    /**
     * 段列表 JSON 转领域段
     *
     * @param json 段列表 JSON，可为空
     * @return {@link List} 领域段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Named("segmentsFromJson")
    default List<SysCodeRule.Segment> segmentsFromJson(String json) {
        return toSegments(JsonUtils.fromJsonList(json, SysCodeRuleConfigDTO.Segment.class));
    }

    /**
     * 领域段转段列表 JSON
     *
     * @param segments 领域段
     * @return {@link String} 段列表 JSON
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Named("segmentsToJson")
    default String segmentsToJson(List<SysCodeRule.Segment> segments) {
        return JsonUtils.toJson(toSegmentDTOs(segments));
    }

    /**
     * 计数维度 JSON 转变量编码列表
     *
     * @param json 计数维度 JSON，可为空
     * @return {@link List} 变量编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Named("dimensionsFromJson")
    default List<String> dimensionsFromJson(String json) {
        return JsonUtils.fromJsonList(json, String.class);
    }

    /**
     * 变量编码列表转计数维度 JSON
     *
     * @param dimensions 变量编码
     * @return {@link String} 计数维度 JSON
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Named("dimensionsToJson")
    default String dimensionsToJson(List<String> dimensions) {
        return JsonUtils.toJson(dimensions);
    }

    /**
     * 可用变量转视图，内置变量在前，业务变量在后
     *
     * @param variables 平台规则声明的业务变量
     * @return {@link List} 变量视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Named("variableVOs")
    default List<SysCodeVariableVO> toVariableVOs(List<SysCodeRule.Variable> variables) {
        return Stream.concat(toBuiltInVariableVOs().stream(), variables.stream().map(this::toVariableVO)).toList();
    }

    /**
     * 内置变量转视图，名称是 i18n 键，带当前语言的显示名称
     *
     * @return {@link List} 内置变量视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    default List<SysCodeVariableVO> toBuiltInVariableVOs() {
        return Stream.of(CodeVariables.ORG_CODE, CodeVariables.DEPT_CODE, CodeVariables.TENANT_CODE)
            .map(code -> toBuiltInVariableVO(new SysCodeRule.Variable(code, BUILT_IN_VARIABLE_NAME_KEY.formatted(code))))
            .toList();
    }

    /**
     * 规则的周期容量视图
     *
     * @param rule 规则
     * @return {@link SysCodeCapacityVO} 周期容量，没有流水号段或位数、步长不合法时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    default SysCodeCapacityVO toCapacityVO(SysCodeRule rule) {
        Long capacity = rule.sequenceCapacity();
        return capacity == null ? null : toCapacityVO(rule, rule.sequenceSegment(), capacity);
    }

    /**
     * 日期格式转视图，带以指定日期生成的示例
     *
     * @param format 日期格式
     * @param date   示例日期
     * @return {@link SysCodeDateFormatVO} 日期格式视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    default SysCodeDateFormatVO toDateFormatVO(CodeDateFormat format, LocalDate date) {
        return SysCodeDateFormatVO.builder().code(format.code()).example(format.format(date))
            .weekOnly(format.weekOnly()).coversYear(format.fields().contains(ChronoField.YEAR)).build();
    }

    /**
     * 段种类名称转枚举，无法识别时为 {@code null}，由校验带位置报告
     *
     * @param type 段种类名称
     * @return {@link CodeSegmentType} 段种类
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    default CodeSegmentType toSegmentType(String type) {
        return EnumUtils.getEnum(CodeSegmentType.class, type);
    }

    /**
     * 日期格式标识转枚举，不在白名单内时为 {@code null}，由校验报告
     *
     * @param code 日期格式标识
     * @return {@link CodeDateFormat} 日期格式
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    default CodeDateFormat toDateFormat(String code) {
        return CodeDateFormat.fromCode(code).orElse(null);
    }

    /**
     * 日期格式转标识
     *
     * @param format 日期格式，可为空
     * @return {@link String} 日期格式标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    default String toDateFormatCode(CodeDateFormat format) {
        return format == null ? null : format.code();
    }

    /**
     * 重置周期名称转枚举，为空时不重置
     *
     * @param name 重置周期名称
     * @return {@link CodeResetCycle} 重置周期
     * @throws BizException 名称无法识别时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    default CodeResetCycle toResetCycle(String name) {
        return toEnum(CodeResetCycle.class, name, CodeResetCycle.NONE, "code.rule.reset-cycle.invalid");
    }

    /**
     * 日期来源名称转枚举，为空时取当天
     *
     * @param name 日期来源名称
     * @return {@link CodeDateSource} 日期来源
     * @throws BizException 名称无法识别时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    default CodeDateSource toDateSource(String name) {
        return toEnum(CodeDateSource.class, name, CodeDateSource.CURRENT_DATE, "code.rule.date-source.invalid");
    }

    /**
     * 溢出策略名称转枚举，为空时自动扩位
     *
     * @param name 溢出策略名称
     * @return {@link CodeOverflowPolicy} 溢出策略
     * @throws BizException 名称无法识别时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    default CodeOverflowPolicy toOverflowPolicy(String name) {
        return toEnum(CodeOverflowPolicy.class, name, CodeOverflowPolicy.EXPAND, "code.rule.overflow-policy.invalid");
    }

    /**
     * 去掉首尾空白
     *
     * @param value 文本，可为空
     * @return {@link String} 去掉首尾空白后的文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Named("trim")
    default String trim(String value) {
        return StringUtils.trim(value);
    }

    /**
     * 名称是 i18n 键时显示当前语言的翻译，否则原样显示
     *
     * @param name 原文或 i18n 键
     * @return {@link String} 显示名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Named("translate")
    default String translate(String name) {
        return I18nUtils.getMessageOrDefault(name, name);
    }

    /**
     * 枚举名称转枚举，为空时取缺省值
     *
     * @param type         枚举类型
     * @param name         枚举名称
     * @param defaultValue 缺省值
     * @param messageKey   无法识别时的 i18n 键
     * @param <E>          枚举类型
     * @return {@link Enum} 枚举值
     * @throws BizException 名称无法识别时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private <E extends Enum<E>> E toEnum(Class<E> type, String name, E defaultValue, @PropertyKey(resourceBundle = "i18n.messages") String messageKey) {
        if (StringUtils.isBlank(name)) {
            return defaultValue;
        }
        E value = EnumUtils.getEnum(type, name);
        if (value == null) {
            throw BizException.i18n(messageKey);
        }
        return value;
    }
}
