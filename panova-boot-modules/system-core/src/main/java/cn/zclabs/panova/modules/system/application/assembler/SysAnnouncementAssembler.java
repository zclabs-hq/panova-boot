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
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.scaffold.Assembler;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.IgnoreAuditFields;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.IgnoreDeletedField;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.modules.system.api.enums.AnnouncementDisplayMode;
import cn.zclabs.panova.modules.system.controller.vo.announcement.SysAnnouncementAttachmentVO;
import cn.zclabs.panova.modules.system.controller.vo.announcement.SysAnnouncementBoardVO;
import cn.zclabs.panova.modules.system.controller.vo.announcement.SysAnnouncementVO;
import cn.zclabs.panova.modules.system.domain.entity.SysAnnouncement;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageReceiverRule;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysAnnouncementDO;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.time.Instant;
import java.util.List;

/**
 * 公告转换器，JSON 列在数据对象中以字符串保存
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */
@Mapper(config = MapStructConfiguration.class, imports = FlagUtils.class)
public interface SysAnnouncementAssembler extends Assembler<SysAnnouncement, SysAnnouncementVO, SysAnnouncementDO> {

    /**
     * 数据对象转实体
     *
     * @param dataObject 数据对象
     * @return {@link SysAnnouncement} 实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Override
    @Mapping(target = "lockReceiver", expression = "java(FlagUtils.isTrue(dataObject.getLockReceiverFlag()))")
    @Mapping(target = "top", expression = "java(FlagUtils.isTrue(dataObject.getTopFlag()))")
    SysAnnouncement toEntity(SysAnnouncementDO dataObject);

    /**
     * 实体转数据对象
     *
     * @param entity 实体
     * @return {@link SysAnnouncementDO} 数据对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Override
    @IgnoreAuditFields
    @IgnoreDeletedField
    @Mapping(target = "attachmentFileIds", source = "attachmentFileIds", qualifiedByName = "toJson")
    @Mapping(target = "receiverScope", source = "receiverScope", qualifiedByName = "toJson")
    @Mapping(target = "lockReceiverFlag", expression = "java(FlagUtils.toValue(entity.isLockReceiver()))")
    @Mapping(target = "targetTenantIds", source = "targetTenantIds", qualifiedByName = "toJson")
    @Mapping(target = "displayModes", source = "displayModes", qualifiedByName = "toJson")
    @Mapping(target = "topFlag", expression = "java(FlagUtils.toValue(entity.isTop()))")
    @Mapping(target = "notifyChannels", source = "notifyChannels", qualifiedByName = "toJson")
    SysAnnouncementDO toDO(SysAnnouncement entity);

    /**
     * 数据对象转视图，附件明细由服务另行补充
     *
     * @param dataObject 数据对象
     * @return {@link SysAnnouncementVO} 视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Override
    @Mapping(target = "attachments", ignore = true)
    @Mapping(target = "lockReceiverFlag", expression = "java(FlagUtils.isTrue(dataObject.getLockReceiverFlag()))")
    @Mapping(target = "topFlag", expression = "java(FlagUtils.isTrue(dataObject.getTopFlag()))")
    SysAnnouncementVO toVO(SysAnnouncementDO dataObject);

    /**
     * 再次发布的新草稿：复制内容、范围和展示设置；编号、发布记录和已经过去的时间不沿用
     *
     * @param source            已过期或已撤回的公告
     * @param attachmentFileIds 仍然可以读取的附件
     * @param now               当前时间
     * @return {@link SysAnnouncement} 未保存的草稿
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "tenantId", source = "source.tenantId")
    @Mapping(target = "title", source = "source.title")
    @Mapping(target = "summary", source = "source.summary")
    @Mapping(target = "sectionCode", source = "source.sectionCode")
    @Mapping(target = "urgency", source = "source.urgency")
    @Mapping(target = "publishDeptId", source = "source.publishDeptId")
    @Mapping(target = "publishDeptName", source = "source.publishDeptName")
    @Mapping(target = "content", source = "source.content")
    @Mapping(target = "attachmentFileIds", source = "attachmentFileIds")
    @Mapping(target = "receiverScope", source = "source.receiverScope")
    @Mapping(target = "lockReceiver", source = "source.lockReceiver")
    @Mapping(target = "targetTenantMode", source = "source.targetTenantMode")
    @Mapping(target = "targetTenantIds", source = "source.targetTenantIds")
    @Mapping(target = "targetMemberType", source = "source.targetMemberType")
    @Mapping(target = "readRequirement", source = "source.readRequirement")
    @Mapping(target = "receiptDeadline", expression = "java(future(source.getReceiptDeadline(), now))")
    @Mapping(target = "displayModes", source = "source.displayModes")
    @Mapping(target = "top", expression = "java(source.toppedAt(now))")
    @Mapping(target = "topUntil", expression = "java(source.toppedAt(now) ? source.getTopUntil() : null)")
    @Mapping(target = "notifyChannels", source = "source.notifyChannels")
    @Mapping(target = "expireAt", expression = "java(future(source.getExpireAt(), now))")
    @Mapping(target = "status", constant = "DRAFT")
    SysAnnouncement toRepublishDraft(SysAnnouncement source, List<Long> attachmentFileIds, Instant now);

    /**
     * 公告转个人视图，列表不含正文和附件
     *
     * @param announcement 公告
     * @param readAt       本人的已读时间
     * @param receiptAt    本人的回执时间
     * @param topped       当前是否置顶
     * @param platform     是否为平台下发到租户的公告
     * @return {@link SysAnnouncementBoardVO} 视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Mapping(target = "top", source = "topped")
    @Mapping(target = "content", ignore = true)
    @Mapping(target = "attachments", ignore = true)
    SysAnnouncementBoardVO toBoardVO(SysAnnouncement announcement, Instant readAt, Instant receiptAt, boolean topped,
                                     boolean platform);

    /**
     * 公告转个人详情，带正文和附件
     *
     * @param announcement 公告
     * @param readAt       本人的已读时间
     * @param receiptAt    本人的回执时间
     * @param topped       当前是否置顶
     * @param platform     是否为平台下发到租户的公告
     * @param attachments  附件明细
     * @return {@link SysAnnouncementBoardVO} 视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Mapping(target = "top", source = "topped")
    SysAnnouncementBoardVO toBoardDetailVO(SysAnnouncement announcement, Instant readAt, Instant receiptAt,
                                           boolean topped, boolean platform,
                                           List<SysAnnouncementAttachmentVO> attachments);

    /**
     * 附件转视图；文件已失效时只保留 ID，标为不可读取
     *
     * @param fileId 文件 ID
     * @param file   文件，已失效时为空
     * @return {@link SysAnnouncementAttachmentVO} 附件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Mapping(target = "id", source = "fileId")
    @Mapping(target = "name", source = "file.originalName")
    @Mapping(target = "mimeType", source = "file.mimeType")
    @Mapping(target = "sizeBytes", source = "file.sizeBytes")
    @Mapping(target = "available", expression = "java(file != null)")
    SysAnnouncementAttachmentVO toAttachmentVO(Long fileId, SysFile file);

    /**
     * 发布范围规则转视图
     *
     * @param rule 规则
     * @return {@link SysAnnouncementVO.Scope} 视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    SysAnnouncementVO.Scope toScopeVO(MessageReceiverRule rule);

    /**
     * 已经过去的时间不再沿用
     *
     * @param time 原时间
     * @param now  当前时间
     * @return {@link Instant} 仍在将来时为原时间，否则为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    default Instant future(Instant time, Instant now) {
        return time != null && time.isAfter(now) ? time : null;
    }

    /**
     * 对象转 JSON
     *
     * @param value 对象
     * @return {@link String} JSON，对象为空时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Named("toJson")
    default String toJson(Object value) {
        return JsonUtils.toJson(value);
    }

    /**
     * JSON 数组转 ID 列表
     *
     * @param json JSON 数组
     * @return {@link List} ID，JSON 为空时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    default List<Long> longsFromJson(String json) {
        return json == null ? null : JsonUtils.fromJsonList(json, Long.class);
    }

    /**
     * JSON 数组转字符串列表
     *
     * @param json JSON 数组
     * @return {@link List} 字符串，JSON 为空时为空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    default List<String> stringsFromJson(String json) {
        return json == null ? List.of() : JsonUtils.fromJsonList(json, String.class);
    }

    /**
     * JSON 数组转发布范围规则
     *
     * @param json JSON 数组
     * @return {@link List} 规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    default List<MessageReceiverRule> rulesFromJson(String json) {
        return json == null ? List.of() : JsonUtils.fromJsonList(json, MessageReceiverRule.class);
    }

    /**
     * JSON 数组转发布范围视图
     *
     * @param json JSON 数组
     * @return {@link List} 规则视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    default List<SysAnnouncementVO.Scope> scopeFromJson(String json) {
        return rulesFromJson(json).stream().map(this::toScopeVO).toList();
    }

    /**
     * JSON 数组转展示方式
     *
     * @param json JSON 数组
     * @return {@link List} 展示方式
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    default List<AnnouncementDisplayMode> modesFromJson(String json) {
        return json == null ? List.of() : JsonUtils.fromJsonList(json, AnnouncementDisplayMode.class);
    }

    /**
     * JSON 数组转渠道
     *
     * @param json JSON 数组
     * @return {@link List} 渠道
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    default List<MessageChannel> channelsFromJson(String json) {
        return json == null ? List.of() : JsonUtils.fromJsonList(json, MessageChannel.class);
    }
}
