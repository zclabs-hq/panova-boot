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

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.modules.system.api.enums.*;
import cn.zclabs.panova.modules.system.domain.entity.*;
import cn.zclabs.panova.modules.system.domain.model.*;
import cn.zclabs.panova.modules.system.domain.repository.*;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageAddressCipher;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageChannelRegistry;
import cn.zclabs.panova.plugins.message.channel.api.MessageSender;
import cn.zclabs.panova.plugins.message.channel.api.dto.MessageSendResultDTO;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Instant;
import java.time.YearMonth;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 验证成功才累计用量，失败与重复结果不重复累计
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-19
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SysMessageDeliveryQuotaTest {
    @Mock private SysMessageDeliveryRepository sysMessageDeliveryRepository;
    @Mock private SysMessageRepository sysMessageRepository;
    @Mock private SysMessageSceneService sysMessageSceneService;
    @Mock private SysTenantQuotaService sysTenantQuotaService;
    @Mock private MessageChannelRegistry messageChannelRegistry;
    @Mock private MessageAddressCipher messageAddressCipher;
    @Mock private TransactionTemplate transactionTemplate;
    @Mock private MessageSender sender;
    @InjectMocks private SysMessageDeliveryService service;
    /** 每个用例独立的投递状态 */
    private SysMessageDelivery delivery;

    @BeforeEach
    void setUp() {
        WorkspaceTestSupport.enter(10L);
        new I18nUtils(I18nUtils.fallbackMessageSource());
        delivery = new SysMessageDelivery();
        delivery.setId(20L);
        delivery.setMessageId(30L);
        delivery.setTenantId(10L);
        delivery.setChannel(MessageChannel.SMS);
        delivery.setChannelCode("sms");
        delivery.setSourceType(MessageSourceType.MANUAL);
        delivery.setStatus(MessageDeliveryStatus.SENDING);
        delivery.setAttemptCount(0);
        delivery.setAddressCipher("cipher");
        when(sysMessageDeliveryRepository.updateSendStart(eq(20L), any(), any())).thenReturn(true);
        when(sysMessageDeliveryRepository.findById(10L, 20L)).thenReturn(delivery);
        when(sysMessageDeliveryRepository.updateSendResult(any())).thenReturn(true);
        when(sysMessageRepository.findById(10L, 30L)).thenReturn(SysMessage.builder().id(30L).sceneCode("scene").build());
        MessageSceneRuntime scene = mock(MessageSceneRuntime.class);
        when(scene.enabled()).thenReturn(true);
        when(scene.findChannel(MessageChannel.SMS)).thenReturn(Optional.of(new MessageSceneChannelState(MessageChannel.SMS, "sms", true)));
        when(sysMessageSceneService.getRuntimeScene("scene")).thenReturn(scene);
        when(messageChannelRegistry.sender("sms")).thenReturn(new MessageChannelRegistry.ChannelSender("sms", sender, true, 0));
        when(messageChannelRegistry.tryAcquire("sms", 0)).thenReturn(true);
        when(messageAddressCipher.decrypt("cipher")).thenReturn("13800000000");
        doAnswer(invocation -> {
            Consumer<TransactionStatus> action = invocation.getArgument(0);
            action.accept(mock(TransactionStatus.class));
            return null;
        }).when(transactionTemplate).executeWithoutResult(any());
    }

    @AfterEach
    void clearContext() {
        UserContextHolder.clear();
    }

    @Test
    void acceptedDeliveryIsCountedOnceEvenWhenTheResultIsReplayed() {
        when(sender.send(any())).thenReturn(MessageSendResultDTO.accepted("provider-id"));
        when(sysMessageDeliveryRepository.updateSendResult(any())).thenReturn(true, false);
        service.sendClaimed(new MessageClaim(20L, 10L, Instant.now()));
        assertThat(delivery.getStatus()).isEqualTo(MessageDeliveryStatus.SUCCEEDED);
        verify(sysTenantQuotaService).assertMessageCapacity(10L, TenantQuotaType.SMS_MONTHLY);
        delivery.setStatus(MessageDeliveryStatus.SENDING);
        service.sendClaimed(new MessageClaim(20L, 10L, Instant.now()));
        verify(sysTenantQuotaService, times(1)).recordMessageAccepted(eq(10L), eq(TenantQuotaType.SMS_MONTHLY), any());
    }

    @Test
    void retryableFailureIsNotCounted() {
        when(sender.send(any())).thenReturn(MessageSendResultDTO.retryable("message.send.empty"));
        service.sendClaimed(new MessageClaim(20L, 10L, Instant.now()));
        assertThat(delivery.getStatus()).isEqualTo(MessageDeliveryStatus.PENDING);
        assertThat(delivery.getNextAttemptAt()).isNotNull();
        verify(sysTenantQuotaService, never()).recordMessageAccepted(any(), any(), any());
    }

    @Test
    void testFailureIsRecordedWithoutAutomaticRetry() {
        delivery.setSourceType(MessageSourceType.TEST);
        when(sender.send(any())).thenReturn(MessageSendResultDTO.retryable("message.send.empty"));
        I18nUtils.callWithLocale(Locale.CHINA, () -> {
            service.sendClaimed(new MessageClaim(20L, 10L, Instant.now()));
            return null;
        });
        assertThat(delivery.getStatus()).isEqualTo(MessageDeliveryStatus.FAILED);
        assertThat(delivery.getNextAttemptAt()).isNull();
        assertThat(delivery.getLastError()).isEqualTo("发送渠道未返回结果，请稍后重试");
        verify(sysTenantQuotaService, never()).recordMessageAccepted(any(), any(), any());
    }

    @Test
    void pluginExceptionKeepsTheExistingRetryBehavior() {
        when(sender.send(any())).thenThrow(new IllegalStateException("provider unavailable"));
        I18nUtils.callWithLocale(Locale.US, () -> {
            service.sendClaimed(new MessageClaim(20L, 10L, Instant.now()));
            return null;
        });
        assertThat(delivery.getLastError()).doesNotContain("provider unavailable");
        assertThat(delivery.getLastError()).startsWith("Message delivery failed");
        assertThat(delivery.getStatus()).isEqualTo(MessageDeliveryStatus.PENDING);
        verify(sysTenantQuotaService, never()).recordMessageAccepted(any(), any(), any());
    }

    @Test
    void quotaFailureDoesNotCallTheProvider() {
        doThrow(BizException.i18n("system.tenant-quota.exceeded"))
            .when(sysTenantQuotaService).assertMessageCapacity(any(), any());
        service.sendClaimed(new MessageClaim(20L, 10L, Instant.now()));
        verifyNoInteractions(sender);
        assertThat(delivery.getStatus()).isEqualTo(MessageDeliveryStatus.FAILED);
        verify(sysTenantQuotaService, never()).recordMessageAccepted(any(), any(), any());
    }

    @Test
    void lostClaimDoesNotCallTheProviderOrCountUsage() {
        when(sysMessageDeliveryRepository.updateSendStart(eq(20L), any(), any())).thenReturn(false);
        service.sendClaimed(new MessageClaim(20L, 10L, Instant.now()));
        verifyNoInteractions(sender, sysTenantQuotaService);
    }

    @Test
    void acceptedUsageIsCountedWithoutAccessCheckInTheDeliveryMonth() {
        SysTenantUsageRepository usages = mock(SysTenantUsageRepository.class);
        SysTenantQuotaService quota = new SysTenantQuotaService(mock(SysFileRepository.class),
            mock(SysTenantRepository.class), usages, mock(SysTenantUserRepository.class));
        WorkspaceTestSupport.enter(99L);
        assertThatCode(() -> quota.recordMessageAccepted(10L, TenantQuotaType.SMS_MONTHLY,
            Instant.parse("2026-10-31T16:30:00Z"))).doesNotThrowAnyException();
        verify(usages).increment(10L, TenantQuotaType.SMS_MONTHLY.getCode(), "2026-11");
    }

    @Test
    void acceptedUsageWithoutTimeUsesTheCurrentMonthAndPlatformSendIsSkipped() {
        SysTenantUsageRepository usages = mock(SysTenantUsageRepository.class);
        SysTenantQuotaService quota = new SysTenantQuotaService(mock(SysFileRepository.class),
            mock(SysTenantRepository.class), usages, mock(SysTenantUserRepository.class));
        WorkspaceTestSupport.enter(null);
        quota.recordMessageAccepted(null, TenantQuotaType.EMAIL_MONTHLY, null);
        verifyNoInteractions(usages);
        quota.recordMessageAccepted(10L, TenantQuotaType.EMAIL_MONTHLY, null);
        verify(usages).increment(eq(10L), eq(TenantQuotaType.EMAIL_MONTHLY.getCode()),
            eq(YearMonth.now(SysTenantQuotaService.USAGE_PERIOD_ZONE).toString()));
    }

    @Test
    void nullSendResultFallsBackToRetryableWithoutThrowingNpe() {
        when(sender.send(any())).thenReturn(null);

        service.sendClaimed(new MessageClaim(20L, 10L, Instant.now()));

        assertThat(delivery.getStatus()).isEqualTo(MessageDeliveryStatus.PENDING);
        assertThat(delivery.getNextAttemptAt()).isNotNull();
        verify(sysTenantQuotaService, never()).recordMessageAccepted(any(), any(), any());
    }
}
