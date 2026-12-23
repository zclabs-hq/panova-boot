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
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.security.verifycode.VerifyCodeManager;
import cn.zclabs.panova.infrastructure.security.verifycode.VerifyCodeManager.IssueResult;
import cn.zclabs.panova.infrastructure.security.verifycode.VerifyCodeManager.IssueStatus;
import cn.zclabs.panova.infrastructure.security.verifycode.VerifyCodePurpose;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.application.assembler.SysSettingAssembler;
import cn.zclabs.panova.modules.system.domain.model.MessageSceneChannelState;
import cn.zclabs.panova.modules.system.domain.model.MessageSceneRuntime;
import cn.zclabs.panova.modules.system.domain.setting.VerifyCodeSetting;
import cn.zclabs.panova.modules.system.infrastructure.message.scene.SysAuthMessageSceneProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.MessageSourceResolvable;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证码发送的拒绝提示：上限提示带登录方式名称和向上取整的小时数，渠道不可用时按渠道取提示且不签发
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-05
 */
@ExtendWith(MockitoExtension.class)
class SysVerifyCodeServiceTest {

    /**
     * 测试使用的接收地址
     */
    private static final String ADDRESS = "zhangsan@example.com";

    @Mock
    private VerifyCodeManager verifyCodeManager;

    @Mock
    private SysSettingValueService sysSettingValueService;

    @Mock
    private SysMessageService sysMessageService;

    @Mock
    private SysMessageSceneService sysMessageSceneService;

    /**
     * 被测对象
     */
    private SysVerifyCodeService service;

    @BeforeEach
    void setUp() {
        service = new SysVerifyCodeService(verifyCodeManager, sysMessageSceneService, sysMessageService,
            sysSettingValueService, Mappers.getMapper(SysSettingAssembler.class));
    }

    @Test
    void targetLimitNamesTheIdentityTypeAndRoundsHoursUp() {
        givenUsable(MessageChannel.EMAIL);
        when(sysSettingValueService.getPlatformVerifyCodeSetting()).thenReturn(VerifyCodeSetting.defaultSetting());
        when(verifyCodeManager.issue(any(), nullable(String.class), any()))
            .thenReturn(new IssueResult(IssueStatus.TARGET_LIMITED, null, 3_601L));

        assertThatThrownBy(() -> service.send(VerifyCodePurpose.BIND, IdentityType.EMAIL, ADDRESS, 7L))
            .isInstanceOfSatisfying(BizException.class, ex -> {
                assertThat(ex.getMessageKey()).isEqualTo("auth.verify-code.target-limited");
                assertThat(((MessageSourceResolvable) ex.getMessageArgs()[0]).getCodes())
                    .containsExactly("system.identity.type.EMAIL");
                assertThat(ex.getMessageArgs()[1]).isEqualTo(2L);
            });
    }

    @Test
    void ipLimitShowsAtLeastOneHour() {
        givenUsable(MessageChannel.EMAIL);
        when(sysSettingValueService.getPlatformVerifyCodeSetting()).thenReturn(VerifyCodeSetting.defaultSetting());
        when(verifyCodeManager.issue(any(), nullable(String.class), any()))
            .thenReturn(new IssueResult(IssueStatus.IP_LIMITED, null, 1L));

        assertThatThrownBy(() -> service.sendLoginCode(IdentityType.EMAIL, ADDRESS, true))
            .isInstanceOfSatisfying(BizException.class, ex -> {
                assertThat(ex.getMessageKey()).isEqualTo("auth.verify-code.ip-limited");
                assertThat(ex.getMessageArgs()).containsExactly(1L);
            });
    }

    @Test
    void unavailableChannelIsNamedByChannelAndIssuesNothing() {
        givenUsable(MessageChannel.EMAIL);

        assertThatThrownBy(() -> service.sendLoginCode(IdentityType.PHONE, "+8613800138000", true))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("auth.verify-code.unavailable.SMS"));
        verify(verifyCodeManager, never()).issue(any(), any(), any());
    }

    /**
     * 让验证码场景只开放指定渠道
     *
     * @param channel 可以发送的渠道
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    private void givenUsable(MessageChannel channel) {
        when(sysMessageSceneService.getRuntimeScene(SysAuthMessageSceneProvider.VERIFY_CODE.code()))
            .thenReturn(new MessageSceneRuntime(true, List.of(new MessageSceneChannelState(channel, "account", true))));
    }
}
