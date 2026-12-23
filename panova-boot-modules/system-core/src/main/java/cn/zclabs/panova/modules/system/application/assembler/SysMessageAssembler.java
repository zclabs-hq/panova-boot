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
import cn.zclabs.panova.infrastructure.scaffold.Assembler;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.IgnoreAuditFields;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.IgnoreDeletedField;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.modules.system.api.message.receiver.dto.MessageReceiverContextDTO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageVO;
import cn.zclabs.panova.modules.system.domain.entity.SysMessage;
import cn.zclabs.panova.modules.system.domain.valueobject.*;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysMessageDO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;
import tools.jackson.databind.node.ObjectNode;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 消息转换器；JSON 字段在这里与值对象互转
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-19
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysMessageAssembler extends Assembler<SysMessage, SysMessageVO, SysMessageDO> {

    /**
     * 数据对象转实体
     *
     * @param dataObject 数据对象
     * @return {@link SysMessage} 实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @Override
    SysMessage toEntity(SysMessageDO dataObject);

    /**
     * 实体转数据对象；领取标识和租约只由领取语句维护，数据对象上已禁止写入
     *
     * @param entity 实体
     * @return {@link SysMessageDO} 数据对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @Override
    @IgnoreAuditFields
    @IgnoreDeletedField
    @Mapping(target = "variables", source = "variables", qualifiedByName = "toJson")
    @Mapping(target = "related", source = "related", qualifiedByName = "toJson")
    @Mapping(target = "contacts", source = "contacts", qualifiedByName = "toJson")
    @Mapping(target = "extraReceivers", source = "extraReceivers", qualifiedByName = "toJson")
    @Mapping(target = "receiverRulesOverride", source = "receiverRulesOverride", qualifiedByName = "toJson")
    @Mapping(target = "requestedChannels", source = "requestedChannels", qualifiedByName = "toJson")
    @Mapping(target = "manualContent", source = "manualContent", qualifiedByName = "toJson")
    @Mapping(target = "action", source = "action", qualifiedByName = "toJson")
    @Mapping(target = "attachmentFileIds", source = "attachmentFileIds", qualifiedByName = "toJson")
    SysMessageDO toDO(SysMessage entity);

    /**
     * 数据对象转发送记录；场景名称由应用服务按当前语言回填
     *
     * @param dataObject 数据对象
     * @return {@link SysMessageVO} 发送记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @Override
    @Mapping(target = "sceneName", ignore = true)
    @Mapping(target = "tenantName", ignore = true)
    @Mapping(target = "writable", ignore = true)
    SysMessageVO toVO(SysMessageDO dataObject);

    /**
     * 值对象转 JSON；空值保持为空，可空的 JSONB 列写入 NULL
     *
     * @param value 值对象
     * @return {@link String} JSON
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @Named("toJson")
    default String toJson(Object value) {
        return JsonUtils.toJson(value);
    }

    /**
     * 读取业务变量；金额、表格等读出后是 JSON 对象，渲染前由格式化器按变量类型还原
     *
     * @param json {@code variables} 列保存的 JSON 文本，可为空
     * @return {@link Map} 变量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @SuppressWarnings("unchecked")
    default Map<String, Object> variablesFromJson(String json) {
        Map<String, Object> values = JsonUtils.fromJson(json, LinkedHashMap.class);
        return Objects.requireNonNullElse(values, Map.of());
    }

    /**
     * 读取人员基准，逐项按长整型读取，避免小数值被读成 Integer
     *
     * @param json {@code related} 列保存的 JSON 文本，可为空
     * @return {@link Map} 人员基准编码到用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    default Map<String, List<Long>> relatedFromJson(String json) {
        Map<String, List<Long>> related = new LinkedHashMap<>();
        ObjectNode node = JsonUtils.toObjectNode(json);
        if (node != null) {
            node.properties().forEach(entry ->
                related.put(entry.getKey(), JsonUtils.fromJsonList(entry.getValue().toString(), Long.class)));
        }
        return related;
    }

    /**
     * 读取外部联系人
     *
     * @param json {@code contacts} 列保存的 JSON 文本，可为空
     * @return {@link Map} 联系人编码到联系人
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    default Map<String, MessageStoredContact> contactsFromJson(String json) {
        Map<String, MessageStoredContact> contacts = new LinkedHashMap<>();
        ObjectNode node = JsonUtils.toObjectNode(json);
        if (node != null) {
            node.properties().forEach(entry ->
                contacts.put(entry.getKey(), JsonUtils.convertValue(entry.getValue(), MessageStoredContact.class)));
        }
        return contacts;
    }

    /**
     * 读取业务代码补入的接收人
     *
     * @param json {@code extra_receivers} 列保存的 JSON 文本，可为空
     * @return {@link MessageExtraReceivers} 接收人，没有时为空集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    default MessageExtraReceivers extraReceiversFromJson(String json) {
        MessageExtraReceivers receivers = JsonUtils.fromJson(json, MessageExtraReceivers.class);
        return Objects.requireNonNullElseGet(receivers, () -> new MessageExtraReceivers(List.of(), List.of()));
    }

    /**
     * 读取手动发送的范围；业务消息没有保存时返回空
     *
     * @param json {@code receiver_rules_override} 列保存的 JSON 数组文本，可为空
     * @return {@link List} 规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    default List<MessageReceiverRule> rulesFromJson(String json) {
        return json == null ? null : JsonUtils.fromJsonList(json, MessageReceiverRule.class);
    }

    /**
     * 读取本次选择的渠道；没有限定时返回空
     *
     * @param json {@code requested_channels} 列保存的 JSON 数组文本，可为空
     * @return {@link List} 渠道
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    default List<MessageChannel> channelsFromJson(String json) {
        return json == null ? null : JsonUtils.fromJsonList(json, MessageChannel.class);
    }

    /**
     * 读取手动发送的内容
     *
     * @param json {@code manual_content} 列保存的 JSON 文本，可为空
     * @return {@link MessageManualContent} 内容，业务消息为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    default MessageManualContent manualContentFromJson(String json) {
        return JsonUtils.fromJson(json, MessageManualContent.class);
    }

    /**
     * 读取跳转目标
     *
     * @param json {@code action} 列保存的 JSON 文本，可为空
     * @return {@link MessageAction} 跳转目标，没有时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    default MessageAction actionFromJson(String json) {
        return JsonUtils.fromJson(json, MessageAction.class);
    }

    /**
     * 读取附件文件 ID
     *
     * @param json JSON 数组
     * @return {@link List} 文件 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    default List<Long> fileIdsFromJson(String json) {
        return JsonUtils.fromJsonList(json, Long.class);
    }

    /**
     * 投递时计算接收人的上下文，场景、租户、相关人、操作人和组织基准都取自消息本身
     *
     * @param message 消息
     * @return {@link MessageReceiverContextDTO} 接收人上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    MessageReceiverContextDTO toReceiverContext(SysMessage message);
}
