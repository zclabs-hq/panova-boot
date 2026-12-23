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
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.modules.system.api.enums.*;
import cn.zclabs.panova.modules.system.application.assembler.SysMessageAssembler;
import cn.zclabs.panova.modules.system.application.assembler.SysMessageDeliveryAssembler;
import cn.zclabs.panova.modules.system.domain.entity.SysIdentity;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.domain.entity.SysMessage;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageDelivery;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.enums.MessageReceiverType;
import cn.zclabs.panova.modules.system.domain.model.MessageClaim;
import cn.zclabs.panova.modules.system.domain.model.MessageExternalReceiver;
import cn.zclabs.panova.modules.system.domain.model.MessageReceiverResult;
import cn.zclabs.panova.modules.system.domain.model.MessageSceneConfig;
import cn.zclabs.panova.modules.system.domain.model.MessageSceneChannelState;
import cn.zclabs.panova.modules.system.domain.model.MessageSceneRuntime;
import cn.zclabs.panova.modules.system.domain.repository.*;
import cn.zclabs.panova.modules.system.domain.setting.MessageSetting;
import cn.zclabs.panova.modules.system.domain.setting.UserPreferenceSetting;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageAddress;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageManualContent;
import cn.zclabs.panova.modules.system.infrastructure.message.*;
import cn.zclabs.panova.modules.system.infrastructure.message.scene.SysNoticeMessageSceneProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_MOCKS;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 内部用户的邮件和短信只发到已验证的地址：已验证时使用身份中的地址，未验证或没有地址时跳过并写明原因，
 * 站内信不受影响；外部地址不要求验证；重试按当前的验证状态重新判断
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-05
 */
@ExtendWith(MockitoExtension.class)
class SysMessageServiceVerifiedAddressTest {

    /**
     * 测试使用的工作区
     */
    private static final Long TENANT = 10L;

    /**
     * 测试使用的消息 ID
     */
    private static final Long MESSAGE_ID = 100L;

    /**
     * 测试使用的内部用户 ID
     */
    private static final Long USER_ID = 7L;

    /**
     * 已验证的邮箱
     */
    private static final String VERIFIED_EMAIL = "zhangsan@example.com";

    /**
     * 已验证的手机号
     */
    private static final String VERIFIED_PHONE = "+8613800138000";

    /**
     * 管理员录入、尚未验证的邮箱
     */
    private static final String UNVERIFIED_EMAIL = "lisi@example.com";

    /**
     * 管理员录入、尚未验证的手机号
     */
    private static final String UNVERIFIED_PHONE = "+8613900139000";

    /**
     * 邮件和短信使用的账号
     */
    private static final String EMAIL_ACCOUNT = "smtp";

    /**
     * 短信使用的账号
     */
    private static final String SMS_ACCOUNT = "aliyun";

    @Mock
    private MessageChannelRegistry messageChannelRegistry;

    @Mock
    private MessageSceneRegistry messageSceneRegistry;

    @Mock
    private SysMessageRepository sysMessageRepository;

    @Mock
    private SysMessageDeliveryRepository sysMessageDeliveryRepository;

    @Mock
    private SysMessageSceneRepository sysMessageSceneRepository;

    @Mock
    private SysMessageChannelRepository sysMessageChannelRepository;

    @Mock
    private SysUserRepository sysUserRepository;

    @Mock
    private SysIdentityRepository sysIdentityRepository;

    @Mock
    private SysTenantRepository sysTenantRepository;

    @Mock
    private SysMessageSceneService sysMessageSceneService;

    @Mock
    private SysMessageTemplateService sysMessageTemplateService;

    @Mock
    private SysUserPreferenceService sysUserPreferenceService;

    @Mock
    private SysSettingRuntimeService sysSettingRuntimeService;

    @Mock
    private MessageTemplateRenderer messageTemplateRenderer;

    @Mock
    private MessageTemplateGuard messageTemplateGuard;

    @Mock
    private MessageVariableFormatter messageVariableFormatter;

    @Mock
    private MessageHtmlSanitizer messageHtmlSanitizer;

    @Mock
    private MessageAddressCipher messageAddressCipher;

    @Mock
    private SysSettingValueService sysSettingValueService;

    @Mock
    private SysFileService sysFileService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    /**
     * 测试前的语言，测试后恢复
     */
    private Locale originalLocale;

    /**
     * 被测对象
     */
    private SysMessageService service;

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        messages.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messages.setFallbackToSystemLocale(false);
        new I18nUtils(messages);
        originalLocale = LocaleContextHolder.getLocale();
        LocaleContextHolder.setLocale(Locale.SIMPLIFIED_CHINESE);

        service = new SysMessageService(messageChannelRegistry, messageSceneRegistry,
            mock(OperationLogRecorder.class, RETURNS_MOCKS),
            sysIdentityRepository,
            sysMessageChannelRepository, sysMessageDeliveryRepository, sysMessageRepository, sysMessageSceneRepository,
            sysTenantRepository, sysUserRepository, Mappers.getMapper(SysMessageAssembler.class),
            sysFileService, sysMessageSceneService,
            sysMessageTemplateService, sysSettingRuntimeService, sysSettingValueService, sysUserPreferenceService,
            eventPublisher, messageAddressCipher, messageHtmlSanitizer, messageTemplateRenderer,
            messageVariableFormatter, messageTemplateGuard);

        lenient().when(messageSceneRegistry.findScene(SysNoticeMessageSceneProvider.MANUAL.code()))
            .thenReturn(Optional.of(SysNoticeMessageSceneProvider.MANUAL));
        var config = new MessageSceneConfig(SysNoticeMessageSceneProvider.MANUAL, TENANT, null, null);
        var runtime = new MessageSceneRuntime(true, List.of(
            new MessageSceneChannelState(MessageChannel.IN_APP, null, true),
            new MessageSceneChannelState(MessageChannel.EMAIL, EMAIL_ACCOUNT, true),
            new MessageSceneChannelState(MessageChannel.SMS, SMS_ACCOUNT, true)));
        lenient().when(sysMessageSceneService.getRuntimeScene(SysNoticeMessageSceneProvider.MANUAL.code())).thenReturn(runtime);
        lenient().when(sysMessageSceneService.getConfig(SysNoticeMessageSceneProvider.MANUAL)).thenReturn(config);
        lenient().when(sysMessageSceneService.runtimeFor(config)).thenReturn(runtime);
        lenient().when(sysSettingValueService.getMessageSetting(TENANT)).thenReturn(MessageSetting.defaultSetting());
        lenient().when(sysUserPreferenceService.getCurrentBaseline()).thenReturn(UserPreferenceSetting.defaultSetting());
        lenient().when(sysUserPreferenceService.getEffectiveSetting(any(), any()))
            .thenReturn(UserPreferenceSetting.defaultSetting());
        lenient().when(messageAddressCipher.encrypt(anyString()))
            .thenAnswer(invocation -> "enc:%s".formatted(invocation.<String>getArgument(0)));
    }

    @AfterEach
    void tearDown() {
        LocaleContextHolder.setLocale(originalLocale);
    }

    @Test
    void verifiedInternalUserReceivesEmailAndSmsAtIdentityAddresses() {
        // 联系方式与身份正常情况下一致，这里故意不同，确认发送以验证过的地址为准
        givenReceivers(List.of(user(USER_ID, "old@example.com", "+8613700137000")), List.of());
        givenVerified(identity(USER_ID, IdentityType.EMAIL, VERIFIED_EMAIL),
            identity(USER_ID, IdentityType.PHONE, VERIFIED_PHONE));

        List<SysMessageDelivery> deliveries = prepare(MessageChannel.IN_APP, MessageChannel.EMAIL, MessageChannel.SMS);

        assertThat(find(deliveries, MessageChannel.IN_APP).getStatus()).isEqualTo(MessageDeliveryStatus.SUCCEEDED);
        assertThat(find(deliveries, MessageChannel.EMAIL))
            .extracting(SysMessageDelivery::getStatus, SysMessageDelivery::getAddressCipher)
            .containsExactly(MessageDeliveryStatus.PENDING, "enc:%s".formatted(VERIFIED_EMAIL));
        assertThat(find(deliveries, MessageChannel.SMS))
            .extracting(SysMessageDelivery::getStatus, SysMessageDelivery::getAddressCipher)
            .containsExactly(MessageDeliveryStatus.PENDING, "enc:%s".formatted(VERIFIED_PHONE));
    }

    @Test
    void unverifiedChannelIsSkippedWhileOtherChannelsAreSent() {
        givenReceivers(List.of(user(USER_ID, VERIFIED_EMAIL, UNVERIFIED_PHONE)), List.of());
        givenVerified(identity(USER_ID, IdentityType.EMAIL, VERIFIED_EMAIL));

        List<SysMessageDelivery> deliveries = prepare(MessageChannel.IN_APP, MessageChannel.EMAIL, MessageChannel.SMS);

        assertThat(find(deliveries, MessageChannel.IN_APP).getStatus()).isEqualTo(MessageDeliveryStatus.SUCCEEDED);
        assertThat(find(deliveries, MessageChannel.EMAIL).getStatus()).isEqualTo(MessageDeliveryStatus.PENDING);
        SysMessageDelivery sms = find(deliveries, MessageChannel.SMS);
        assertThat(sms.getStatus()).isEqualTo(MessageDeliveryStatus.SKIPPED);
        assertThat(sms.getLastError()).isEqualTo("接收人的短信地址未验证，需本人在个人中心完成验证");
        var assembler = Mappers.getMapper(SysMessageDeliveryAssembler.class);
        LocaleContextHolder.setLocale(Locale.US);
        assertThat(assembler.toVO(assembler.toDO(sms)).lastError()).isEqualTo(sms.getLastError());
        assertThat(sms.getAddressCipher()).isNull();
    }

    @Test
    void userWithoutContactIsSkippedAsMissingRatherThanUnverified() {
        givenReceivers(List.of(user(USER_ID, null, null)), List.of());

        List<SysMessageDelivery> deliveries = prepare(MessageChannel.EMAIL);

        assertThat(find(deliveries, MessageChannel.EMAIL))
            .extracting(SysMessageDelivery::getStatus, SysMessageDelivery::getLastError)
            .containsExactly(MessageDeliveryStatus.SKIPPED, "接收人没有邮件地址");
    }

    @Test
    void externalAddressIsSentEvenWhenAnInternalUserHasItUnverified() {
        // 外部地址不要求验证；内部用户未验证的同一地址被跳过，不占用去重名额
        givenReceivers(List.of(user(USER_ID, UNVERIFIED_EMAIL, null)), List.of(
            new MessageExternalReceiver(MessageAddress.of(MessageChannel.EMAIL, UNVERIFIED_EMAIL), "外部联系人", 1)));

        List<SysMessageDelivery> deliveries = prepare(MessageChannel.EMAIL);

        assertThat(deliveries).hasSize(2);
        assertThat(deliveries).filteredOn(delivery -> delivery.getReceiverType() == MessageReceiverType.USER)
            .singleElement()
            .extracting(SysMessageDelivery::getStatus, SysMessageDelivery::getLastError)
            .containsExactly(MessageDeliveryStatus.SKIPPED, "接收人的邮件地址未验证，需本人在个人中心完成验证");
        assertThat(deliveries).filteredOn(delivery -> delivery.getReceiverType() == MessageReceiverType.EXTERNAL)
            .singleElement()
            .extracting(SysMessageDelivery::getStatus, SysMessageDelivery::getAddressCipher)
            .containsExactly(MessageDeliveryStatus.PENDING, "enc:%s".formatted(UNVERIFIED_EMAIL));
    }

    @Test
    void emailAttachmentsUseTheSameWorkspaceSettingsAsDelivery() {
        givenReceivers(List.of(user(USER_ID, VERIFIED_EMAIL, UNVERIFIED_PHONE)), List.of());
        givenVerified(identity(USER_ID, IdentityType.EMAIL, VERIFIED_EMAIL));
        SysMessage message = manualMessage(MessageChannel.EMAIL);
        message.setAttachmentFileIds(List.of(12L));
        when(sysMessageRepository.findClaimed(MESSAGE_ID)).thenReturn(message);
        when(sysMessageRepository.update(any())).thenReturn(true);
        when(sysFileService.getInternalFileMap(List.of(12L), TENANT))
            .thenReturn(Map.of(12L, SysFile.builder().id(12L).sizeBytes(10L).build()));

        service.prepareMessage(new MessageClaim(MESSAGE_ID, TENANT, Instant.now()));

        verify(sysSettingValueService).getMessageSetting(TENANT);
        verify(sysFileService).getInternalFileMap(List.of(12L), TENANT);
    }

    @Test
    void inAppOnlyMessageDoesNotReadIdentities() {
        givenReceivers(List.of(user(USER_ID, UNVERIFIED_EMAIL, UNVERIFIED_PHONE)), List.of());

        List<SysMessageDelivery> deliveries = prepare(MessageChannel.IN_APP);

        assertThat(find(deliveries, MessageChannel.IN_APP).getStatus()).isEqualTo(MessageDeliveryStatus.SUCCEEDED);
        verify(sysIdentityRepository, never()).findVerifiedByUserIds(anyCollection(), anyCollection());
    }

    @Test
    void prepareResultIsWrittenBackByVersion() {
        givenReceivers(List.of(user(USER_ID, UNVERIFIED_EMAIL, UNVERIFIED_PHONE)), List.of());
        when(sysMessageRepository.findClaimed(MESSAGE_ID)).thenReturn(manualMessage(MessageChannel.IN_APP));
        when(sysMessageRepository.update(any())).thenReturn(false);

        assertThatThrownBy(() -> service.prepareMessage(new MessageClaim(MESSAGE_ID, TENANT, Instant.now())))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getCode()).isEqualTo(ResultCode.CONCURRENT_UPDATE.getCode()));
        ArgumentCaptor<SysMessage> written = ArgumentCaptor.forClass(SysMessage.class);
        verify(sysMessageRepository).update(written.capture());
        assertThat(written.getValue())
            .extracting(SysMessage::getStatus, SysMessage::getSuccessCount, SysMessage::getLastError)
            .containsExactly(MessageStatus.COMPLETED, 1, null);
    }

    @Test
    void retryUsesCurrentVerificationState() {
        // 失败时邮箱还是已验证的，重试前身份已被解除，联系方式保留为未验证
        when(sysUserRepository.findByIds(List.of(USER_ID))).thenReturn(List.of(user(USER_ID, VERIFIED_EMAIL, null)));
        SysMessageDelivery failed = SysMessageDelivery.of(TENANT, MESSAGE_ID, MessageSourceType.MANUAL, MessageChannel.EMAIL);
        failed.setId(200L);
        failed.setReceiverType(MessageReceiverType.USER);
        failed.setUserId(USER_ID);
        failed.fail("timeout");

        SysMessageDelivery retried = service.rerenderDelivery(manualMessage(MessageChannel.EMAIL), failed);

        assertThat(retried)
            .extracting(SysMessageDelivery::getId, SysMessageDelivery::getStatus, SysMessageDelivery::getLastError)
            .containsExactly(200L, MessageDeliveryStatus.SKIPPED, "接收人的邮件地址未验证，需本人在个人中心完成验证");
    }

    /**
     * 准备一条手动消息并取回写入的投递
     *
     * @param channels 本次发送的渠道
     * @return {@link List} 写入的投递
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    @SuppressWarnings("unchecked")
    private List<SysMessageDelivery> prepare(MessageChannel... channels) {
        when(sysMessageRepository.findClaimed(MESSAGE_ID)).thenReturn(manualMessage(channels));
        when(sysMessageRepository.update(any())).thenReturn(true);

        service.prepareMessage(new MessageClaim(MESSAGE_ID, TENANT, Instant.now()));

        ArgumentCaptor<List<SysMessageDelivery>> captor = ArgumentCaptor.forClass(List.class);
        verify(sysMessageDeliveryRepository).saveAll(captor.capture());
        return captor.getValue();
    }

    /**
     * 手动消息：只用保存的正文，不依赖模板渲染
     *
     * @param channels 本次发送的渠道
     * @return {@link SysMessage} 消息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    private static SysMessage manualMessage(MessageChannel... channels) {
        return SysMessage.builder()
            .id(MESSAGE_ID)
            .tenantId(TENANT)
            .sourceType(MessageSourceType.MANUAL)
            .sceneCode(SysNoticeMessageSceneProvider.MANUAL.code())
            .receiverRulesOverride(List.of())
            .requestedChannels(List.of(channels))
            .manualContent(new MessageManualContent("标题", "<p>正文</p>", "正文",
                new MessageManualContent.Sms(SMS_ACCOUNT, "SMS_001", "签名", Map.of("code", "1234"))))
            .build();
    }

    /**
     * 让接收人展开为指定的内部用户和外部地址
     *
     * @param users     内部用户
     * @param externals 外部地址
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    private void givenReceivers(List<SysUser> users, List<MessageExternalReceiver> externals) {
        List<Long> userIds = users.stream().map(SysUser::getId).toList();
        when(sysMessageSceneService.listReceivers(eq(SysNoticeMessageSceneProvider.MANUAL), any(), any(), any(), any(), any()))
            .thenReturn(new MessageReceiverResult(userIds, externals, List.of()));
        when(sysUserRepository.findByIds(userIds)).thenReturn(users);
    }

    /**
     * 让这些身份作为已验证的身份返回
     *
     * @param identities 已验证的身份
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    private void givenVerified(SysIdentity... identities) {
        when(sysIdentityRepository.findVerifiedByUserIds(anyCollection(), anyCollection()))
            .thenReturn(List.of(identities));
    }

    /**
     * 内部用户，邮箱和手机号是管理员录入的联系方式
     *
     * @param id    用户 ID
     * @param email 邮箱，可为空
     * @param phone 手机号，可为空
     * @return {@link SysUser} 用户
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    private static SysUser user(Long id, String email, String phone) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setAccount("user%d".formatted(id));
        user.setEmail(email);
        user.setPhone(phone);
        return user;
    }

    /**
     * 已验证的邮箱或手机号身份
     *
     * @param userId       用户 ID
     * @param identityType 邮箱或手机号
     * @param identifier   验证过的地址
     * @return {@link SysIdentity} 身份
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    private static SysIdentity identity(Long userId, IdentityType identityType, String identifier) {
        return SysIdentity.builder().userId(userId).identityType(identityType).identifier(identifier)
            .verifiedFlag(1).build();
    }

    /**
     * 取指定渠道的唯一一条投递
     *
     * @param deliveries 投递
     * @param channel    渠道
     * @return {@link SysMessageDelivery} 投递
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    private static SysMessageDelivery find(List<SysMessageDelivery> deliveries, MessageChannel channel) {
        return deliveries.stream().filter(delivery -> delivery.getChannel() == channel).findFirst().orElseThrow();
    }
}
