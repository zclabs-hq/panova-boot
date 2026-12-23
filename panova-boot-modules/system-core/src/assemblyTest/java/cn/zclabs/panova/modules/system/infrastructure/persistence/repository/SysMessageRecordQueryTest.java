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

package cn.zclabs.panova.modules.system.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import cn.zclabs.panova.modules.system.application.assembler.SysMessageAssembler;
import cn.zclabs.panova.modules.system.application.assembler.SysMessageAssemblerImpl;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageQueryDTO;
import cn.zclabs.panova.modules.system.domain.entity.SysMessage;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageDelivery;
import cn.zclabs.panova.modules.system.api.enums.MessageDeliveryStatus;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysMessageDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysMessageMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * 消息主表标题查询、字段映射和实际发送时间，避免重新引入读取时补查
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-19
 */
class SysMessageRecordQueryTest {

    /** 发布时刻，后续投递以此为时间基准 */
    private static final Instant PUBLISHED_AT = Instant.parse("2026-10-15T01:00:00Z");

    @BeforeAll
    static void initializeTableMetadata() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "record-title-query"),
            SysMessageDO.class);
    }

    @Test
    void titleSearchUsesMessageColumnAndBindsUserText() {
        SysMessageMapper mapper = mock(SysMessageMapper.class);
        doReturn(new Page<SysMessageDO>(1, 20)).when(mapper).selectPage(any(), any());
        SysMessageRepositoryImpl repository = new SysMessageRepositoryImpl(mapper, mock(SysMessageAssembler.class));
        SysMessageQueryDTO query = new SysMessageQueryDTO();
        query.setTitle("门禁' OR 1=1 --");
        repository.findPage(null, query);

        ArgumentCaptor<LambdaQueryWrapper<SysMessageDO>> captor = queryCaptor();
        verify(mapper).selectPage(any(), captor.capture());
        LambdaQueryWrapper<SysMessageDO> wrapper = captor.getValue();
        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("title LIKE"));
        assertTrue(sql.contains("tenant_id IS NULL"));
        assertFalse(sql.contains(query.getTitle()));
        assertTrue(wrapper.getParamNameValuePairs().containsValue("%门禁' OR 1=1 --%"));
        assertFalse(sql.contains("manual_content"));
        assertFalse(sql.contains("variables"));
        assertFalse(sql.contains("sys_message_delivery"));
    }

    @Test
    void persistedTitleAndTimeDoNotDependOnLegacyJson() {
        SysMessageDO dataObject = new SysMessageDO();
        dataObject.setTitle("已保存的原始标题");
        dataObject.setSentAt(PUBLISHED_AT);
        dataObject.setManualContent("{\"title\":\"另一份旧标题\"}");
        dataObject.setVariables("{\"title\":\"变量中的标题\"}");
        SysMessageAssembler assembler = new SysMessageAssemblerImpl();

        SysMessage message = assembler.toEntity(dataObject);
        assertEquals("已保存的原始标题", message.getTitle());
        assertEquals(PUBLISHED_AT, message.getSentAt());
        assertEquals(message.getTitle(), assembler.toVO(dataObject).getTitle());
        assertEquals(message.getSentAt(), assembler.toVO(dataObject).getSentAt());
        assertEquals(message.getTitle(), assembler.toDO(message).getTitle());
        assertEquals(message.getSentAt(), assembler.toDO(message).getSentAt());
    }

    @Test
    void preparingContentSavesTitleWithoutInventingSendTime() {
        SysMessage message = new SysMessage();
        message.setSendAt(PUBLISHED_AT.plusSeconds(3600));
        message.recordDelivery(delivery("  ", MessageDeliveryStatus.FAILED, null));
        assertNull(message.getTitle());
        assertNull(message.getSentAt());

        message.recordDelivery(delivery("订单已审核", MessageDeliveryStatus.PENDING, null));
        assertEquals("订单已审核", message.getTitle());
        assertNull(message.getSentAt());
    }

    @Test
    void latestSuccessfulDeliveryKeepsOriginalTitleAndNeverMovesTimeBack() {
        SysMessage message = new SysMessage();
        message.setTitle("公告原始标题");
        message.setSentAt(PUBLISHED_AT);
        message.recordDelivery(delivery("邮件主题", MessageDeliveryStatus.SUCCEEDED, PUBLISHED_AT.plusSeconds(20)));
        message.recordDelivery(delivery("较早投递", MessageDeliveryStatus.SUCCEEDED, PUBLISHED_AT.plusSeconds(10)));
        message.recordDelivery(delivery("失败投递", MessageDeliveryStatus.FAILED, PUBLISHED_AT.plusSeconds(30)));
        assertEquals("公告原始标题", message.getTitle());
        assertEquals(PUBLISHED_AT.plusSeconds(20), message.getSentAt());
    }

    /**
     * 构造一条投递结果
     *
     * @param title 标题
     * @param status 投递状态
     * @param sentAt 实际发送时间
     * @return {@link SysMessageDelivery} 投递
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private static SysMessageDelivery delivery(String title, MessageDeliveryStatus status, Instant sentAt) {
        SysMessageDelivery delivery = new SysMessageDelivery();
        delivery.setTitle(title);
        delivery.setStatus(status);
        delivery.setSentAt(sentAt);
        return delivery;
    }

    /**
     * 为 Lambda 查询捕获器保留字段类型
     *
     * @return {@link ArgumentCaptor} 发送记录查询
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static ArgumentCaptor<LambdaQueryWrapper<SysMessageDO>> queryCaptor() {
        return (ArgumentCaptor) ArgumentCaptor.forClass(LambdaQueryWrapper.class);
    }
}
