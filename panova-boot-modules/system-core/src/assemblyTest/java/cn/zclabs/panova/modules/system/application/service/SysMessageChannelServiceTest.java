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
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.security.secret.SecretCipher;
import cn.zclabs.panova.modules.system.application.assembler.SysMessageChannelAssemblerImpl;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageChannel;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageChannelRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageDeliveryRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageSceneRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageTemplateRepository;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageChannelRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.support.StaticMessageSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_MOCKS;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 停用渠道账号时保留默认账号，并检查引用待停用账号的平台安全场景是否仍可投递
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-05
 */
@ExtendWith(MockitoExtension.class)
class SysMessageChannelServiceTest {

    /** 账号 ID */
    private static final Long ID = 11L;

    @Mock
    private SysMessageChannelRepository sysMessageChannelRepository;
    @Mock
    private SysMessageDeliveryRepository sysMessageDeliveryRepository;
    @Mock
    private SysMessageSceneRepository sysMessageSceneRepository;
    @Mock
    private SysMessageTemplateRepository sysMessageTemplateRepository;
    @Mock
    private SysMessageSceneService sysMessageSceneService;
    @Mock
    private MessageChannelRegistry messageChannelRegistry;
    @Mock
    private SecretCipher secretCipher;

    /** 手工装配的消息渠道服务 */
    private SysMessageChannelService service;

    @BeforeEach
    void setUp() {
        StaticMessageSource source = new StaticMessageSource();
        source.setUseCodeAsDefaultMessage(true);
        new I18nUtils(source);
        WorkspaceTestSupport.enter(null);
        service = new SysMessageChannelService(sysMessageChannelRepository, sysMessageDeliveryRepository,
            sysMessageSceneRepository, sysMessageTemplateRepository, sysMessageSceneService,
            mock(OperationLogRecorder.class, RETURNS_MOCKS), new SysMessageChannelAssemblerImpl(),
            messageChannelRegistry, secretCipher);
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void disablingADefaultAccountIsRejected() {
        SysMessageChannel channel = account("smtp-main", true);
        when(sysMessageChannelRepository.findById(ID)).thenReturn(channel);

        BizException ex = assertThrows(BizException.class,
            () -> service.updateStatus(ID, CommonStatus.DISABLED.getCode()));

        assertEquals("message.channel.default.disable", ex.getMessageKey());
        verify(sysMessageChannelRepository, never()).updateStatus(any(), any());
    }

    @Test
    void disablingTheOnlyUsableSecurityAccountIsRejected() {
        SysMessageChannel channel = account("smtp-main", false);
        when(sysMessageChannelRepository.findById(ID)).thenReturn(channel);
        doThrow(BizException.i18n("message.channel.security.undeliverable", "验证码", "smtp-main"))
            .when(sysMessageSceneService).assertSecurityDeliverableWithout(channel);

        BizException ex = assertThrows(BizException.class,
            () -> service.updateStatus(ID, CommonStatus.DISABLED.getCode()));

        assertEquals("message.channel.security.undeliverable", ex.getMessageKey());
        verify(sysMessageChannelRepository, never()).updateStatus(any(), any());
    }

    @Test
    void disablingAnUnreferencedAccountPasses() {
        SysMessageChannel channel = account("smtp-backup", false);
        when(sysMessageChannelRepository.findById(ID)).thenReturn(channel);
        when(sysMessageChannelRepository.updateStatus(ID, CommonStatus.DISABLED.getCode())).thenReturn(1);

        service.updateStatus(ID, CommonStatus.DISABLED.getCode());

        verify(sysMessageSceneService).assertSecurityDeliverableWithout(channel);
        verify(sysMessageChannelRepository).updateStatus(ID, CommonStatus.DISABLED.getCode());
    }

    @Test
    void enablingAnAccountDoesNotCheckScenes() {
        SysMessageChannel channel = account("smtp-main", false);
        channel.setStatus(CommonStatus.DISABLED.getCode());
        when(sysMessageChannelRepository.findById(ID)).thenReturn(channel);
        when(sysMessageChannelRepository.updateStatus(ID, CommonStatus.ENABLED.getCode())).thenReturn(1);

        service.updateStatus(ID, CommonStatus.ENABLED.getCode());

        verify(sysMessageSceneService, never()).assertSecurityDeliverableWithout(any());
        verify(sysMessageChannelRepository).updateStatus(ID, CommonStatus.ENABLED.getCode());
    }

    private static SysMessageChannel account(String code, boolean defaultAccount) {
        SysMessageChannel account = new SysMessageChannel();
        account.setCode(code);
        account.setChannelType(MessageChannel.EMAIL.name());
        account.setStatus(CommonStatus.ENABLED.getCode());
        account.setIsDefault(defaultAccount ? 1 : 0);
        return account;
    }
}
