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

package cn.zclabs.panova.modules.system.api.message.dto;

import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.modules.system.api.message.SysMessageApi;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

import java.time.Instant;
import java.util.*;

/**
 * 场景消息发送参数，通过 {@link #of(MessageSceneDefinition)} 创建，接收人按场景规则计算
 * 额外接收人通过 {@link #user(Long)} 或 {@link #receiver(MessageChannel, String, String)} 追加
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Getter
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
@Accessors(fluent = true)
public final class MessageSendCommandDTO {

    /**
     * 待办类站内信的业务键前缀；这类站内信有变化时，前端刷新待办
     */
    public static final String TODO_BIZ_KEY_PREFIX = "todo:";

    /**
     * 场景编码
     */
    private final String sceneCode;

    /**
     * 业务键，同一场景内唯一
     */
    private String bizKey;

    /**
     * 指定的模板编码，为空时使用场景的默认模板
     */
    private String templateCode;

    /**
     * 来源记录 ID，写入消息的来源字段，供业务按来源查找它发出的消息；为空时不记录
     */
    private Long sourceId;

    /**
     * 模板变量
     */
    private final Map<String, Object> variables = new LinkedHashMap<>();

    /**
     * 人员基准编码到用户 ID 的映射，编码对应场景声明
     */
    private final Map<String, List<Long>> related = new LinkedHashMap<>();

    /**
     * 操作人，为空时取当前登录用户
     */
    private Long operatorId;

    /**
     * 单据所属组织
     */
    private Long anchorOrgId;

    /**
     * 单据所属部门
     */
    private Long anchorDeptId;

    /**
     * 外部联系人，编码对应场景声明
     */
    private final Map<String, Contact> contacts = new LinkedHashMap<>();

    /**
     * 业务追加的用户
     */
    private final List<Long> userIds = new ArrayList<>();

    /**
     * 业务追加的外部地址
     */
    private final List<ExtraReceiver> receivers = new ArrayList<>();

    /**
     * 跳转参数
     */
    private final Map<String, Object> actionParams = new LinkedHashMap<>();

    /**
     * 计划发送时间，为空时立即发送
     */
    private Instant sendAt;

    /**
     * 附件文件 ID
     */
    private final List<Long> attachmentIds = new ArrayList<>();

    /**
     * 本次限定的渠道，为空时使用场景配置
     */
    private final Set<MessageChannel> channels = EnumSet.noneOf(MessageChannel.class);

    /**
     * 按场景定义开始构造一次发送；只接受场景常量，避免手写编码出错
     *
     * @param scene 场景定义
     * @return {@link MessageSendCommandDTO} 发送参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public static MessageSendCommandDTO of(MessageSceneDefinition scene) {
        return new MessageSendCommandDTO(scene.code());
    }

    /**
     * @param value 业务键，同一场景内唯一，用于防止重复发送
     * @return {@link MessageSendCommandDTO} 当前参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public MessageSendCommandDTO bizKey(String value) {
        this.bizKey = value;
        return this;
    }

    /**
     * 指定本次使用的模板；模板不在场景的可用模板中时（已取消关联或已删除）改用默认模板并记录日志，不阻止发送
     *
     * @param templateCode 模板编码，取自 {@link SysMessageApi#listTemplateOptions(String)}；为空时使用场景的默认模板
     * @return {@link MessageSendCommandDTO} 当前参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public MessageSendCommandDTO template(String templateCode) {
        this.templateCode = templateCode;
        return this;
    }

    /**
     * 记录触发这次发送的业务记录，同一来源可以发出多条消息
     *
     * @param recordId 来源记录 ID，如审批记录 ID；为空时不记录
     * @return {@link MessageSendCommandDTO} 当前参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public MessageSendCommandDTO sourceId(Long recordId) {
        this.sourceId = recordId;
        return this;
    }

    /**
     * @param name  变量名
     * @param value 变量值
     * @return {@link MessageSendCommandDTO} 当前参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public MessageSendCommandDTO variable(String name, Object value) {
        variables.put(name, value);
        return this;
    }

    /**
     * @param code    人员基准编码
     * @param userIds 用户 ID
     * @return {@link MessageSendCommandDTO} 当前参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public MessageSendCommandDTO related(String code, Long... userIds) {
        related.computeIfAbsent(code, _ -> new ArrayList<>()).addAll(Arrays.asList(userIds));
        return this;
    }

    /**
     * @param code    人员基准编码
     * @param userIds 用户 ID
     * @return {@link MessageSendCommandDTO} 当前参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public MessageSendCommandDTO related(String code, Collection<Long> userIds) {
        related.computeIfAbsent(code, _ -> new ArrayList<>()).addAll(userIds);
        return this;
    }

    /**
     * @param userId 操作人，未调用时取当前登录用户
     * @return {@link MessageSendCommandDTO} 当前参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public MessageSendCommandDTO operator(Long userId) {
        this.operatorId = userId;
        return this;
    }

    /**
     * @param orgId  单据所属组织
     * @param deptId 单据所属部门
     * @return {@link MessageSendCommandDTO} 当前参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public MessageSendCommandDTO anchor(Long orgId, Long deptId) {
        this.anchorOrgId = orgId;
        this.anchorDeptId = deptId;
        return this;
    }

    /**
     * @param code    外部联系人编码
     * @param contact 联系人
     * @return {@link MessageSendCommandDTO} 当前参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public MessageSendCommandDTO contact(String code, Contact contact) {
        contacts.put(code, contact);
        return this;
    }

    /**
     * @param userId 追加的接收用户
     * @return {@link MessageSendCommandDTO} 当前参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public MessageSendCommandDTO user(Long userId) {
        userIds.add(userId);
        return this;
    }

    /**
     * @param channel 渠道，只支持邮件和短信
     * @param address 邮箱或手机号
     * @param name    收件人姓名
     * @return {@link MessageSendCommandDTO} 当前参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public MessageSendCommandDTO receiver(MessageChannel channel, String address, String name) {
        receivers.add(new ExtraReceiver(channel, address, name));
        return this;
    }

    /**
     * @param name  跳转参数名
     * @param value 参数值
     * @return {@link MessageSendCommandDTO} 当前参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public MessageSendCommandDTO actionParam(String name, Object value) {
        actionParams.put(name, value);
        return this;
    }

    /**
     * @param time 计划发送时间
     * @return {@link MessageSendCommandDTO} 当前参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public MessageSendCommandDTO sendAt(Instant time) {
        this.sendAt = time;
        return this;
    }


    /**
     * @param fileId 附件文件 ID
     * @return {@link MessageSendCommandDTO} 当前参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public MessageSendCommandDTO attachment(Long fileId) {
        attachmentIds.add(fileId);
        return this;
    }

    /**
     * 只发这些渠道；不调用时按场景开启的渠道发送
     *
     * @param values 本次限定的渠道，只能是场景已开启渠道的子集
     * @return {@link MessageSendCommandDTO} 当前参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public MessageSendCommandDTO channels(MessageChannel... values) {
        channels.addAll(Arrays.asList(values));
        return this;
    }

    /**
     * 本次限定的渠道
     *
     * @return {@link Set} 渠道，为空时按场景开启的渠道发送
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public Set<MessageChannel> channels() {
        return channels;
    }

    /**
     * 业务追加的外部地址
     *
     * @param channel 渠道
     * @param address 邮箱或手机号
     * @param name    收件人姓名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public record ExtraReceiver(MessageChannel channel, String address, String name) {
    }

    /**
     * 外部联系人，业务发送时按场景声明的联系人编码传入
     *
     * @param name   姓名
     * @param email  邮箱，没有时为空
     * @param phone  手机号，没有时为空
     * @param locale 语言，例如 {@code zh-CN}；为空时使用工作区默认语言
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    @Builder
    public record Contact(String name, String email, String phone, String locale) {

        /**
         * 创建不指定语言的联系人
         *
         * @param name  姓名
         * @param email 邮箱
         * @param phone 手机号
         * @return {@link Contact} 联系人
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-18
         */
        public static Contact of(String name, String email, String phone) {
            return Contact.builder()
                .name(name)
                .email(email)
                .phone(phone)
                .build();
        }
    }

    /**
     * 业务键或业务键前缀是否属于待办类站内信
     *
     * @param bizKey 业务键或前缀
     * @return {@code true} 待办类
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public static boolean isTodoBizKey(String bizKey) {
        return bizKey != null && bizKey.startsWith(TODO_BIZ_KEY_PREFIX);
    }
}
