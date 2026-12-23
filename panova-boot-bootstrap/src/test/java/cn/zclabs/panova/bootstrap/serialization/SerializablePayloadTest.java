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

package cn.zclabs.panova.bootstrap.serialization;

import cn.zclabs.panova.common.core.FilterPageQuery;
import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.enums.ReceiverRuleMode;
import cn.zclabs.panova.common.enums.ReceiverRuleType;
import cn.zclabs.panova.common.filter.TableSort;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.modules.system.api.enums.CodeSegmentType;
import cn.zclabs.panova.modules.system.api.message.dto.MessageMoneyDTO;
import cn.zclabs.panova.modules.system.api.message.dto.MessageTableDTO;
import cn.zclabs.panova.modules.system.controller.vo.announcement.SysAnnouncementAttachmentVO;
import cn.zclabs.panova.modules.system.controller.vo.announcement.SysAnnouncementVO;
import cn.zclabs.panova.modules.system.domain.entity.SysAnnouncement;
import cn.zclabs.panova.modules.system.domain.entity.SysCodeRule;
import cn.zclabs.panova.modules.system.domain.entity.SysMessage;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageDelivery;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageScene;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageTemplate;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageAction;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageDeliveryPayload;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageExtraReceivers;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageManualContent;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageReceiverRule;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageSceneChannel;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageStoredContact;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageTemplateContent;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 已声明可序列化的请求、视图和实体应保留嵌套值对象，往返后 JSON 内容保持一致
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-11
 */
class SerializablePayloadTest {

    @ParameterizedTest(name = "{0}")
    @MethodSource("payloads")
    void roundTripRetainsNestedData(Serializable payload) throws IOException, ClassNotFoundException {
        String originalJson = JsonUtils.toJson(payload);
        assertThat(originalJson).isNotBlank();
        byte[] serialized;
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream();
             ObjectOutputStream output = new ObjectOutputStream(bytes)) {
            output.writeObject(payload);
            output.flush();
            serialized = bytes.toByteArray();
        }

        Object restored;
        try (ObjectInputStream input = new ObjectInputStream(new ByteArrayInputStream(serialized))) {
            restored = input.readObject();
        }

        assertThat(restored).isExactlyInstanceOf(payload.getClass());
        assertThat(restored).usingRecursiveComparison().isEqualTo(payload);
        assertThat(JsonUtils.toJson(restored)).isEqualTo(originalJson);
    }

    static Stream<Arguments> payloads() {
        FilterPageQuery query = new FilterPageQuery();
        query.setSorting(List.of(new TableSort("createdAt", TableSort.Direction.DESC)));

        MessageReceiverRule rule = new MessageReceiverRule(ReceiverRuleMode.INCLUDE, ReceiverRuleType.EXTERNAL,
            List.of(), null, null, null, null, null, MessageChannel.EMAIL, List.of(),
            List.of(new MessageReceiverRule.ExternalAddress("contact-1", "cipher", "a***@example.com")));

        SysMessage message = SysMessage.builder()
            .variables(Map.of("order", Map.of("id", 42L)))
            .contacts(Map.of("customer", new MessageStoredContact("客户", "cipher", "a***@example.com",
                null, null, "zh-CN")))
            .extraReceivers(new MessageExtraReceivers(List.of(7L), List.of(
                new MessageExtraReceivers.Address(MessageChannel.EMAIL, "cipher", "a***@example.com", "客户"))))
            .receiverRulesOverride(List.of(rule))
            .manualContent(new MessageManualContent("订单通知", "<p>订单已创建</p>", "订单已创建",
                new MessageManualContent.Sms("sms", "order-created", "测试签名", Map.of("orderNo", "SO-42"))))
            .action(new MessageAction("/sales/order", Map.of("id", 42L)))
            .build();

        SysMessageDelivery delivery = new SysMessageDelivery();
        delivery.setPayloadSnapshot(MessageDeliveryPayload.builder().attachmentFileIds(List.of(11L, 12L))
            .logoFileId(13L).templateCode("order-created").signName("测试签名")
            .params(Map.of("orderNo", "SO-42")).build());

        SysMessageScene scene = SysMessageScene.builder()
            .channels(List.of(new MessageSceneChannel(MessageChannel.EMAIL, "mail")))
            .receiverRules(List.of(rule)).templateCodes(List.of("order-created")).build();

        SysMessageTemplate template = SysMessageTemplate.builder()
            .contents(Map.of(MessageChannel.EMAIL, Map.of("zh-CN", new MessageTemplateContent("订单通知",
                "<p>订单已创建</p>", Map.of("type", "doc", "content", List.of(Map.of("type", "paragraph"))),
                null, null, null, Map.of("orderNo", "orderNo")))))
            .build();

        SysAnnouncement announcement = new SysAnnouncement();
        announcement.setReceiverScope(List.of(new MessageReceiverRule(ReceiverRuleMode.INCLUDE, ReceiverRuleType.USER,
            List.of(7L), null, null, null, null, null, null, List.of(), List.of())));

        SysAnnouncementVO announcementView = new SysAnnouncementVO();
        announcementView.setAttachments(List.of(new SysAnnouncementAttachmentVO(11L, "通知.pdf",
            "application/pdf", 256L, true)));
        announcementView.setReceiverScope(List.of(new SysAnnouncementVO.Scope(ReceiverRuleMode.INCLUDE,
            ReceiverRuleType.USER, List.of(7L), false)));

        SysCodeRule codeRule = SysCodeRule.builder()
            .variables(List.of(new SysCodeRule.Variable("region", "区域")))
            .segments(List.of(SysCodeRule.Segment.builder().type(CodeSegmentType.MAPPING)
                .variable("region").mapping(Map.of("north", "N")).build()))
            .build();

        MessageMoneyDTO amount = MessageMoneyDTO.of(new BigDecimal("128.50"), "CNY");
        SysMessage moneyMessage = SysMessage.builder().variables(Map.of("total", amount)).build();
        SysMessage tableMessage = SysMessage.builder().variables(Map.of("items",
            MessageTableDTO.of(List.of("商品", "金额"), List.of(List.of("测试商品", amount))))).build();

        return Stream.of(
            Arguments.of(Named.of("分页排序", query)),
            Arguments.of(Named.of("消息及嵌套内容", message)),
            Arguments.of(Named.of("消息投递快照", delivery)),
            Arguments.of(Named.of("消息场景", scene)),
            Arguments.of(Named.of("消息模板", template)),
            Arguments.of(Named.of("公告实体", announcement)),
            Arguments.of(Named.of("公告视图", announcementView)),
            Arguments.of(Named.of("编码规则", codeRule)),
            Arguments.of(Named.of("金额变量", moneyMessage)),
            Arguments.of(Named.of("表格变量及金额单元格", tableMessage)));
    }
}
