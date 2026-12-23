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
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageDeliveryVO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageInboxVO;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageDelivery;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageAction;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageDeliveryPayload;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysMessageDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysMessageDeliveryDO;
import org.apache.commons.lang3.ObjectUtils;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.util.List;
import java.util.Map;

/**
 * 投递转换器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-19
 */
@Mapper(config = MapStructConfiguration.class, imports = ObjectUtils.class)
public interface SysMessageDeliveryAssembler
    extends Assembler<SysMessageDelivery, SysMessageDeliveryVO, SysMessageDeliveryDO> {

    /**
     * 数据对象转实体
     *
     * @param dataObject 数据对象
     * @return {@link SysMessageDelivery} 实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @Override
    SysMessageDelivery toEntity(SysMessageDeliveryDO dataObject);

    /**
     * 实体转数据对象；领取标识和租约只由领取语句维护，数据对象上已禁止写入
     *
     * @param entity 实体
     * @return {@link SysMessageDeliveryDO} 数据对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @Override
    SysMessageDeliveryDO toDO(SysMessageDelivery entity);

    /**
     * 未入库的投递转为展示对象，用于模板测试发送的结果
     *
     * @param entity 投递
     * @return {@link SysMessageDeliveryVO} 展示对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    SysMessageDeliveryVO toVO(SysMessageDelivery entity);

    /**
     * 读取请求快照
     *
     * @param json {@code payload_snapshot} 列保存的 JSON 文本，可为空
     * @return {@link MessageDeliveryPayload} 快照，没有时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    default MessageDeliveryPayload payloadFromJson(String json) {
        return JsonUtils.fromJson(json, MessageDeliveryPayload.class);
    }

    /**
     * 请求快照转 JSON
     *
     * @param payload 快照
     * @return {@link String} JSON，没有时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    default String payloadToJson(MessageDeliveryPayload payload) {
        return JsonUtils.toJson(payload);
    }

    /**
     * 站内投递和所属消息组成“我的消息”列表中的一条，不含正文和附件；摘要优先用手动消息的纯文本摘要，业务站内信直接用正文
     *
     * @param delivery   站内投递
     * @param sysMessage 所属消息，已被清理时为空
     * @return {@link SysMessageInboxVO} 站内信
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @Mapping(target = "id", source = "delivery.id")
    @Mapping(target = "sourceType", source = "delivery.sourceType")
    @Mapping(target = "sceneCode", source = "sysMessage.sceneCode")
    @Mapping(target = "category", source = "sysMessage.category")
    @Mapping(target = "priority", source = "sysMessage.priority")
    @Mapping(target = "title", source = "delivery.title")
    @Mapping(target = "summary", expression = "java(ObjectUtils.getIfNull(delivery.getSummary(), delivery.getContent()))")
    @Mapping(target = "content", ignore = true)
    @Mapping(target = "actionRoute", source = "sysMessage.action", qualifiedByName = "actionRoute")
    @Mapping(target = "actionParams", source = "sysMessage.action", qualifiedByName = "actionParams")
    @Mapping(target = "readAt", source = "delivery.readAt")
    @Mapping(target = "createdAt", source = "delivery.createdAt")
    @Mapping(target = "attachments", ignore = true)
    SysMessageInboxVO toInboxVO(SysMessageDeliveryDO delivery, SysMessageDO sysMessage);

    /**
     * 站内信详情：在列表字段之外带正文和附件清单，附件的文件信息由业务层批量补齐
     *
     * @param delivery   站内投递
     * @param sysMessage 所属消息，已被清理时为空
     * @return {@link SysMessageInboxVO} 站内信
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @Mapping(target = "id", source = "delivery.id")
    @Mapping(target = "sourceType", source = "delivery.sourceType")
    @Mapping(target = "sceneCode", source = "sysMessage.sceneCode")
    @Mapping(target = "category", source = "sysMessage.category")
    @Mapping(target = "priority", source = "sysMessage.priority")
    @Mapping(target = "title", source = "delivery.title")
    @Mapping(target = "summary", expression = "java(ObjectUtils.getIfNull(delivery.getSummary(), delivery.getContent()))")
    @Mapping(target = "content", source = "delivery.content")
    @Mapping(target = "actionRoute", source = "sysMessage.action", qualifiedByName = "actionRoute")
    @Mapping(target = "actionParams", source = "sysMessage.action", qualifiedByName = "actionParams")
    @Mapping(target = "readAt", source = "delivery.readAt")
    @Mapping(target = "createdAt", source = "delivery.createdAt")
    @Mapping(target = "attachments", expression = "java(attachmentPlaceholders(sysMessage))")
    SysMessageInboxVO toInboxDetailVO(SysMessageDeliveryDO delivery, SysMessageDO sysMessage);

    /**
     * 附件转视图；文件已失效时只保留 ID，标为不可读取
     *
     * @param fileId 文件 ID
     * @param file   文件，已失效时为空
     * @return {@link SysMessageInboxVO.Attachment} 附件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @Mapping(target = "id", source = "fileId")
    @Mapping(target = "name", source = "file.originalName")
    @Mapping(target = "sizeBytes", source = "file.sizeBytes")
    @Mapping(target = "available", expression = "java(file != null)")
    SysMessageInboxVO.Attachment toAttachmentVO(Long fileId, SysFile file);

    /**
     * 消息上的附件清单，去重后先只带 ID，文件信息由业务层批量补齐
     *
     * @param message 所属消息，已被清理时为空
     * @return {@link List} 附件；没有附件时为空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    default List<SysMessageInboxVO.Attachment> attachmentPlaceholders(SysMessageDO message) {
        if (message == null || message.getAttachmentFileIds() == null) {
            return List.of();
        }
        return JsonUtils.fromJsonList(message.getAttachmentFileIds(), Long.class).stream().distinct()
            .map(fileId -> toAttachmentVO(fileId, null)).toList();
    }

    /**
     * 跳转路由
     *
     * @param json 跳转动作 JSON
     * @return {@link String} 路由；没有跳转时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @Named("actionRoute")
    default String actionRoute(String json) {
        MessageAction action = JsonUtils.fromJson(json, MessageAction.class);
        return action == null ? null : action.route();
    }

    /**
     * 跳转参数
     *
     * @param json 跳转动作 JSON
     * @return {@link Map} 参数；没有跳转时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @Named("actionParams")
    default Map<String, Object> actionParams(String json) {
        MessageAction action = JsonUtils.fromJson(json, MessageAction.class);
        return action == null ? null : action.params();
    }
}
