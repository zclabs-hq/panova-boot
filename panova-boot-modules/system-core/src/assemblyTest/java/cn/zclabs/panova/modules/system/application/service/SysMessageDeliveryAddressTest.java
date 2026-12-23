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

package cn.zclabs.panova.modules.system.application.service;

import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.enums.OperationType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.LogDispatcher;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.log.OperationLogTestSupport;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageDelivery;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageDeliveryRepository;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageAddressCipher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.support.ResourceBundleMessageSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 查看投递的完整地址：返回解密后的地址并记入操作日志；投递不属于该消息或没有地址时拒绝，也不记日志
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-19
 */
@ExtendWith(MockitoExtension.class)
class SysMessageDeliveryAddressTest {

    /**
     * 消息 ID
     */
    private static final Long MESSAGE_ID = 10L;

    /**
     * 投递 ID
     */
    private static final Long DELIVERY_ID = 20L;

    /**
     * 地址密文
     */
    private static final String CIPHER = "cipher";

    @Mock
    private SysMessageDeliveryRepository sysMessageDeliveryRepository;

    @Mock
    private SysMessageService sysMessageService;

    @Mock
    private MessageAddressCipher messageAddressCipher;

    /**
     * 接收操作日志的分发器，测试从中读取写入的日志
     */
    private final LogDispatcher logDispatcher = mock(LogDispatcher.class);

    @Spy
    private OperationLogRecorder operationLogRecorder = OperationLogTestSupport.recorder(logDispatcher);

    /**
     * 被测对象，其余依赖本用例不使用
     */
    @InjectMocks
    private SysMessageDeliveryService service;

    @BeforeEach
    void setUp() {
        when(sysMessageService.getReadableRecord(MESSAGE_ID)).thenReturn(
            cn.zclabs.panova.modules.system.domain.entity.SysMessage.builder().id(MESSAGE_ID).build());
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        messages.setDefaultEncoding("UTF-8");
        new I18nUtils(messages);
    }

    @Test
    void returnsTheDecryptedAddressAndRecordsTheView() {
        when(sysMessageDeliveryRepository.findById(null, DELIVERY_ID))
            .thenReturn(delivery(MESSAGE_ID, MessageChannel.EMAIL, CIPHER));
        when(messageAddressCipher.decrypt(CIPHER)).thenReturn("zhangsan@example.com");

        assertThat(service.getDeliveryAddress(MESSAGE_ID, DELIVERY_ID).value()).isEqualTo("zhangsan@example.com");
        assertThat(OperationLogTestSupport.dispatched(logDispatcher)).singleElement().satisfies(event -> {
            assertThat(event.operationType()).isEqualTo(OperationType.EXPORT);
            assertThat(event.bizId()).isEqualTo(String.valueOf(DELIVERY_ID));
            assertThat(event.content()).contains("邮件");
        });
    }

    @Test
    void rejectsADeliveryOfAnotherMessage() {
        when(sysMessageDeliveryRepository.findById(null, DELIVERY_ID))
            .thenReturn(delivery(99L, MessageChannel.EMAIL, CIPHER));

        assertThatThrownBy(() -> service.getDeliveryAddress(MESSAGE_ID, DELIVERY_ID))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("message.delivery.not-found"));
        verify(messageAddressCipher, never()).decrypt(any());
        assertThat(OperationLogTestSupport.dispatched(logDispatcher)).isEmpty();
    }

    @Test
    void rejectsAnInAppDeliveryWithoutAddress() {
        when(sysMessageDeliveryRepository.findById(null, DELIVERY_ID))
            .thenReturn(delivery(MESSAGE_ID, MessageChannel.IN_APP, null));

        assertThatThrownBy(() -> service.getDeliveryAddress(MESSAGE_ID, DELIVERY_ID))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("message.delivery.address-unavailable"));
        assertThat(OperationLogTestSupport.dispatched(logDispatcher)).isEmpty();
    }

    /**
     * 构造投递
     *
     * @param messageId 所属消息
     * @param channel   渠道
     * @param cipher    地址密文，站内信为空
     * @return {@link SysMessageDelivery} 投递
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private static SysMessageDelivery delivery(Long messageId, MessageChannel channel, String cipher) {
        SysMessageDelivery delivery = new SysMessageDelivery();
        delivery.setId(DELIVERY_ID);
        delivery.setMessageId(messageId);
        delivery.setChannel(channel);
        delivery.setAddressCipher(cipher);
        return delivery;
    }
}
