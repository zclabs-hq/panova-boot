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
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.LogDispatcher;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.log.OperationLogTestSupport;
import cn.zclabs.panova.infrastructure.security.session.SessionRevocationManager;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.infrastructure.sensitive.SensitiveType;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.application.assembler.SysUserAssembler;
import cn.zclabs.panova.modules.system.application.dto.user.SysUserUpdateDTO;
import cn.zclabs.panova.modules.system.application.guard.UserGuard;
import cn.zclabs.panova.modules.system.domain.entity.SysIdentity;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.repository.SysIdentityRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import cn.zclabs.panova.plugins.log.storage.api.dto.OperationLogEventDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.support.ResourceBundleMessageSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 管理员修改用户联系方式：改动已验证的邮箱或手机号时解除原身份并记录日志，掩码回显和格式差异不算改动
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-08
 */
@ExtendWith(MockitoExtension.class)
class SysUserServiceContactTest {

    /**
     * 测试用户 ID
     */
    private static final Long USER_ID = 7L;

    /**
     * 已验证的手机号
     */
    private static final String VERIFIED_PHONE = "+8613800138000";

    @Mock
    private SysUserRepository sysUserRepository;

    @Mock
    private SysUserAssembler sysUserAssembler;

    @Mock
    private SysIdentityService sysIdentityService;

    @Mock
    private SysIdentityRepository sysIdentityRepository;

    @Mock
    private SessionRevocationManager sessionRevocationManager;

    @Mock
    private UserContextCache userContextCache;

    /**
     * 接收操作日志的分发器，测试从中读取写入的日志
     */
    private final LogDispatcher logDispatcher = mock(LogDispatcher.class);

    @Spy
    private OperationLogRecorder operationLogRecorder = OperationLogTestSupport.recorder(logDispatcher);

    @Mock
    private UserGuard userGuard;

    @InjectMocks
    private SysUserService sysUserService;

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        messages.setDefaultEncoding("UTF-8");
        new I18nUtils(messages);
        WorkspaceTestSupport.enter(null);
        when(sysUserRepository.findById(USER_ID)).thenReturn(storedUser());
        when(sysUserAssembler.toUpdateEntity(any())).thenReturn(new SysUser());
        when(sysUserRepository.update(any())).thenReturn(true);
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void changedVerifiedPhoneRemovesIdentityAndRecordsLog() {
        when(sysIdentityRepository.findByUserIdAndType(USER_ID, IdentityType.PHONE)).thenReturn(phoneIdentity());

        sysUserService.update(updateDTO("13900139000"));

        verify(sysIdentityService).unbind(USER_ID, IdentityType.PHONE);
        assertThat(OperationLogTestSupport.dispatched(logDispatcher)).anySatisfy(event -> {
            assertThat(event.bizId()).isEqualTo(String.valueOf(USER_ID));
            assertThat(event.bizNo()).isEqualTo("zhangsan");
            assertThat(event.content()).contains("+86 138****8000");
        });
    }

    @Test
    void maskedEchoKeepsStoredPhoneAndIdentity() {
        SysUserUpdateDTO updateDTO = updateDTO(SensitiveType.PHONE.mask(VERIFIED_PHONE));

        sysUserService.update(updateDTO);

        // 掩码原样提交时置空，不覆盖原值，也不检查身份
        assertThat(updateDTO.getPhone()).isNull();
        verify(sysIdentityRepository, never()).findByUserIdAndType(anyLong(), eq(IdentityType.PHONE));
        verify(sysIdentityService, never()).unbind(anyLong(), any());
    }

    @Test
    void samePhoneInAnotherFormatKeepsIdentity() {
        when(sysIdentityRepository.findByUserIdAndType(USER_ID, IdentityType.PHONE)).thenReturn(phoneIdentity());

        sysUserService.update(updateDTO("138 0013 8000"));

        verify(sysIdentityService, never()).unbind(anyLong(), any());
        assertThat(OperationLogTestSupport.dispatched(logDispatcher)).extracting(OperationLogEventDTO::content)
            .containsExactly("修改用户资料");
    }

    /**
     * 修改前的用户，手机号已验证
     *
     * @return {@link SysUser} 用户
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private static SysUser storedUser() {
        SysUser user = new SysUser();
        user.setId(USER_ID);
        user.setAccount("zhangsan");
        user.setPhone(VERIFIED_PHONE);
        return user;
    }

    /**
     * 已验证的手机号身份
     *
     * @return {@link SysIdentity} 身份
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private static SysIdentity phoneIdentity() {
        return SysIdentity.builder().userId(USER_ID).identityType(IdentityType.PHONE).identifier(VERIFIED_PHONE)
            .verifiedFlag(1).build();
    }

    /**
     * 只修改手机号的更新请求
     *
     * @param phone 提交的手机号
     * @return {@link SysUserUpdateDTO} 更新请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private static SysUserUpdateDTO updateDTO(String phone) {
        SysUserUpdateDTO updateDTO = new SysUserUpdateDTO();
        updateDTO.setId(USER_ID);
        updateDTO.setPhone(phone);
        return updateDTO;
    }
}
