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

import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.IgnoreAuditFields;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.modules.system.api.message.dto.MessageTemplateOptionDTO;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageTemplateContentDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageTemplateCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageTemplateUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageTemplateOptionVO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageTemplateVO;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageTemplate;
import cn.zclabs.panova.modules.system.domain.model.MessageSceneConfig;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageTemplateContent;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageDisplayNames;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysMessageTemplateDO;
import org.apache.commons.lang3.EnumUtils;
import org.apache.commons.lang3.StringUtils;
import org.mapstruct.*;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.*;

/**
 * 消息模板对象转换
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-12
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysMessageTemplateAssembler {

    /**
     * 数据对象转实体
     *
     * @param dataObject 数据对象
     * @return {@link SysMessageTemplate} 实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    SysMessageTemplate toEntity(SysMessageTemplateDO dataObject);

    /**
     * 实体转数据对象，审计字段由填充器维护
     *
     * @param entity 实体
     * @return {@link SysMessageTemplateDO} 数据对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @IgnoreAuditFields
    SysMessageTemplateDO toDO(SysMessageTemplate entity);

    /**
     * 新建请求转模板，编码、名称和语言去掉首尾空白，短信账号和备注空白时不保存
     *
     * @param createDTO 新建请求
     * @param tenantId  当前工作区的租户 ID，平台为空
     * @return {@link SysMessageTemplate} 待保存的模板
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "tenantId", source = "tenantId")
    @Mapping(target = "code", source = "createDTO.code", qualifiedByName = "trim")
    @Mapping(target = "name", source = "createDTO.name", qualifiedByName = "trim")
    @Mapping(target = "locales", source = "createDTO.locales", qualifiedByName = "trimLocales")
    @Mapping(target = "defaultLocale", source = "createDTO.defaultLocale", qualifiedByName = "trim")
    @Mapping(target = "contents", source = "createDTO.contents")
    @Mapping(target = "smsChannelCode", source = "createDTO.smsChannelCode", qualifiedByName = "trimToNull")
    @Mapping(target = "remark", source = "createDTO.remark", qualifiedByName = "trimToNull")
    SysMessageTemplate toNewEntity(SysMessageTemplateCreateDTO createDTO, Long tenantId);

    /**
     * 修改请求整份替换模板字段，编码和版本号不变，规则同新建
     *
     * @param updateDTO 修改请求
     * @param template  待修改的模板
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "name", source = "name", qualifiedByName = "trim")
    @Mapping(target = "locales", source = "locales", qualifiedByName = "trimLocales")
    @Mapping(target = "defaultLocale", source = "defaultLocale", qualifiedByName = "trim")
    @Mapping(target = "contents", source = "contents")
    @Mapping(target = "smsChannelCode", source = "smsChannelCode", qualifiedByName = "trimToNull")
    @Mapping(target = "remark", source = "remark", qualifiedByName = "trimToNull")
    void updateEntity(SysMessageTemplateUpdateDTO updateDTO, @MappingTarget SysMessageTemplate template);

    /**
     * 页面提交的一个渠道、一种语言的内容转模板内容；单行字段去掉首尾空白，空白正文按未填写处理
     *
     * @param content 页面提交的内容
     * @return {@link MessageTemplateContent} 模板内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "title", source = "title", qualifiedByName = "trimToNull")
    @Mapping(target = "body", source = "body", qualifiedByName = "blankToNull")
    @Mapping(target = "editorDocument", source = "editorDocument")
    @Mapping(target = "preview", source = "preview", qualifiedByName = "trimToNull")
    @Mapping(target = "providerTemplateCode", source = "providerTemplateCode", qualifiedByName = "trimToNull")
    @Mapping(target = "signName", source = "signName", qualifiedByName = "trimToNull")
    @Mapping(target = "paramMapping", source = "paramMapping")
    MessageTemplateContent toContent(SysMessageTemplateContentDTO content);

    /**
     * 页面提交的各渠道、各语言内容转模板内容，去掉空渠道和空语言，语言去掉首尾空白
     *
     * @param contents 渠道 → 语言 → 页面提交的内容
     * @return {@link Map} 渠道 → 语言 → 内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    default Map<MessageChannel, Map<String, MessageTemplateContent>> toContents(
        Map<MessageChannel, Map<String, SysMessageTemplateContentDTO>> contents) {
        Map<MessageChannel, Map<String, MessageTemplateContent>> result = new EnumMap<>(MessageChannel.class);
        contents.forEach((channel, byLocale) -> {
            if (channel == null || byLocale == null) {
                return;
            }
            Map<String, MessageTemplateContent> converted = new LinkedHashMap<>();
            byLocale.forEach((locale, content) -> {
                if (locale == null || content == null) {
                    return;
                }

                converted.put(locale.strip(), toContent(content));
            });
            result.put(channel, converted);
        });
        return result;
    }

    /**
     * 一个渠道、一种语言的内容转视图
     *
     * @param content 内容
     * @return {@link SysMessageTemplateVO.Content} 视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    SysMessageTemplateVO.Content toContentVO(MessageTemplateContent content);

    /**
     * 各渠道、各语言的内容转视图，保留渠道和语言的顺序，跳过空内容
     *
     * @param contents 渠道 → 语言 → 内容
     * @return {@link Map} 渠道 → 语言 → 内容视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    default Map<MessageChannel, Map<String, SysMessageTemplateVO.Content>> toContentVOs(
        Map<MessageChannel, Map<String, MessageTemplateContent>> contents) {
        Map<MessageChannel, Map<String, SysMessageTemplateVO.Content>> result = new EnumMap<>(MessageChannel.class);
        contents.forEach((channel, byLocale) -> {
            Map<String, SysMessageTemplateVO.Content> converted = new LinkedHashMap<>();
            byLocale.forEach((locale, content) -> {
                if (content == null) {
                    return;
                }

                converted.put(locale, toContentVO(content));
            });
            result.put(channel, converted);
        });
        return result;
    }

    /**
     * 模板转列表视图，不含内容和变量
     *
     * @param template        模板
     * @param preset          是否为场景的预置模板
     * @param readonly        是否只读
     * @param scenes          当前工作区使用它的场景
     * @param channels        关联场景开启且可用的渠道
     * @param sceneSmsChannel 关联场景使用的短信账号
     * @return {@link SysMessageTemplateVO} 视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @Mapping(target = "name", source = "template.name", qualifiedByName = "templateName")
    @Mapping(target = "contents", ignore = true)
    @Mapping(target = "variables", ignore = true)
    SysMessageTemplateVO toVO(SysMessageTemplate template, boolean preset, boolean readonly,
                              List<SysMessageTemplateVO.Scene> scenes, List<MessageChannel> channels,
                              String sceneSmsChannel);

    /**
     * 模板转编辑视图，含内容和可插入的变量
     *
     * @param template        模板
     * @param preset          是否为场景的预置模板
     * @param readonly        是否只读
     * @param scenes          当前工作区使用它的场景
     * @param channels        关联场景开启且可用的渠道
     * @param sceneSmsChannel 关联场景使用的短信账号
     * @param variables       可插入的变量
     * @return {@link SysMessageTemplateVO} 视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @Mapping(target = "name", source = "template.name", qualifiedByName = "templateName")
    @Mapping(target = "contents", source = "template.contents")
    @Mapping(target = "variables", source = "variables")
    SysMessageTemplateVO toDetailVO(SysMessageTemplate template, boolean preset, boolean readonly,
                                    List<SysMessageTemplateVO.Scene> scenes, List<MessageChannel> channels,
                                    String sceneSmsChannel, List<SysMessageTemplateVO.Variable> variables);

    /**
     * 新建模板的草稿：语言、短信配置和内容取底稿，没有 ID、编码、名称和版本号
     *
     * @param source          底稿模板
     * @param scenes          新模板要关联的场景
     * @param channels        场景开启且可用的渠道
     * @param sceneSmsChannel 场景使用的短信账号
     * @param variables       可插入的变量
     * @return {@link SysMessageTemplateVO} 草稿
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "scenes", source = "scenes")
    @Mapping(target = "channels", source = "channels")
    @Mapping(target = "locales", source = "source.locales")
    @Mapping(target = "defaultLocale", source = "source.defaultLocale")
    @Mapping(target = "smsChannelCode", source = "source.smsChannelCode")
    @Mapping(target = "sceneSmsChannel", source = "sceneSmsChannel")
    @Mapping(target = "contents", source = "source.contents")
    @Mapping(target = "variables", source = "variables")
    SysMessageTemplateVO toDraftVO(SysMessageTemplate source, List<SysMessageTemplateVO.Scene> scenes,
                                   List<MessageChannel> channels, String sceneSmsChannel,
                                   List<SysMessageTemplateVO.Variable> variables);

    /**
     * 使用模板的场景转视图
     *
     * @param config          场景在当前工作区的配置
     * @param channels        场景开启且可用的渠道
     * @param defaultTemplate 是否为该场景的默认模板
     * @return {@link SysMessageTemplateVO.Scene} 视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @Mapping(target = "sceneCode", expression = "java(config.definition().code())")
    @Mapping(target = "sceneName", source = "config", qualifiedByName = "sceneName")
    @Mapping(target = "category", expression = "java(config.definition().category())")
    SysMessageTemplateVO.Scene toSceneVO(MessageSceneConfig config, List<MessageChannel> channels,
                                         boolean defaultTemplate);

    /**
     * 模板转场景配置可关联的选项
     *
     * @param template 模板
     * @param platform 是否平台模板，租户可以关联但不能修改
     * @return {@link SysMessageTemplateOptionVO} 选项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @Mapping(target = "name", source = "template.name", qualifiedByName = "templateName")
    SysMessageTemplateOptionVO toOptionVO(SysMessageTemplate template, boolean platform);

    /**
     * 模板转业务方选择模板的选项
     *
     * @param template        模板
     * @param defaultTemplate 是否为场景当前的默认模板
     * @return {@link MessageTemplateOptionDTO} 选项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @Mapping(target = "name", source = "template.name", qualifiedByName = "templateName")
    MessageTemplateOptionDTO toOptionDTO(SysMessageTemplate template, boolean defaultTemplate);

    /**
     * 场景声明的变量转视图
     *
     * @param variable 变量声明
     * @param label    显示名称，没有配置时为变量名
     * @return {@link SysMessageTemplateVO.Variable} 视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @Mapping(target = "builtIn", constant = "false")
    SysMessageTemplateVO.Variable toVariableVO(MessageSceneDefinition.Variable variable, String label);

    /**
     * 内置变量转视图，不带示例值和长度
     *
     * @param variable 内置变量
     * @param label    显示名称
     * @return {@link SysMessageTemplateVO.Variable} 视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @Mapping(target = "sample", ignore = true)
    @Mapping(target = "maxLength", ignore = true)
    @Mapping(target = "builtIn", constant = "true")
    SysMessageTemplateVO.Variable toBuiltInVariableVO(MessageSceneDefinition.Variable variable, String label);

    /**
     * 模板名称；预置模板的名称是 i18n 键，按当前语言显示
     *
     * @param name 模板名称或 i18n 键
     * @return {@link String} 名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @Named("templateName")
    default String templateName(String name) {
        return MessageDisplayNames.template(name);
    }

    /**
     * 场景在当前工作区的显示名称：保存过取保存值，否则取代码中的名称
     *
     * @param config 场景配置
     * @return {@link String} 名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @Named("sceneName")
    default String sceneName(MessageSceneConfig config) {
        return config.saved() != null ? config.saved().getName() : I18nUtils.getMessage(config.definition().nameKey());
    }

    /**
     * 去掉首尾空白
     *
     * @param value 文本，可为空
     * @return {@link String} 去掉首尾空白后的文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @Named("trim")
    default String trim(String value) {
        return StringUtils.trim(value);
    }

    /**
     * 去掉首尾空白，空白时为空
     *
     * @param value 文本，可为空
     * @return {@link String} 去掉首尾空白后的文本，空白时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @Named("trimToNull")
    default String trimToNull(String value) {
        return StringUtils.trimToNull(value);
    }

    /**
     * 空白正文按未填写处理，非空白时保留原文的换行和缩进
     *
     * @param value 正文，可为空
     * @return {@link String} 原文，空白时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @Named("blankToNull")
    default String blankToNull(String value) {
        return StringUtils.defaultIfBlank(value, null);
    }

    /**
     * 已选语言逐个去掉首尾空白
     *
     * @param locales 已选语言
     * @return {@link List} 去掉首尾空白后的语言
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @Named("trimLocales")
    default List<String> trimLocales(List<String> locales) {
        return locales.stream().map(StringUtils::trim).toList();
    }

    /**
     * 读取已选语言
     *
     * @param json JSON 数组
     * @return {@link List} 语言
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    default List<String> localesFromJson(String json) {
        return JsonUtils.fromJsonList(json, String.class);
    }

    /**
     * 写出已选语言
     *
     * @param locales 语言
     * @return {@link String} JSON 数组
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    default String localesToJson(List<String> locales) {
        return JsonUtils.toJson(Objects.requireNonNullElse(locales, List.of()));
    }

    /**
     * 读取各渠道、各语言的内容；忽略当前版本无法识别的渠道
     *
     * @param json {@code contents} 列保存的 JSON 文本，可为空
     * @return {@link Map} 渠道 → 语言 → 内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    default Map<MessageChannel, Map<String, MessageTemplateContent>> contentsFromJson(String json) {
        Map<MessageChannel, Map<String, MessageTemplateContent>> contents = new EnumMap<>(MessageChannel.class);
        ObjectNode root = JsonUtils.toObjectNode(json);
        if (root == null) {
            return contents;
        }
        for (Map.Entry<String, JsonNode> channelEntry : root.properties()) {
            MessageChannel channel = EnumUtils.getEnum(MessageChannel.class, channelEntry.getKey());
            if (channel == null || !channelEntry.getValue().isObject()) {
                continue;
            }
            Map<String, MessageTemplateContent> byLocale = new LinkedHashMap<>();
            for (Map.Entry<String, JsonNode> localeEntry : channelEntry.getValue().properties()) {
                byLocale.put(localeEntry.getKey(),
                    JsonUtils.convertValue(localeEntry.getValue(), MessageTemplateContent.class));
            }
            contents.put(channel, byLocale);
        }
        return contents;
    }

    /**
     * 写出各渠道、各语言的内容
     *
     * @param contents 渠道 → 语言 → 内容
     * @return {@link String} JSON 对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    default String contentsToJson(Map<MessageChannel, Map<String, MessageTemplateContent>> contents) {
        return JsonUtils.toJson(Objects.requireNonNullElse(contents, Map.of()));
    }
}
