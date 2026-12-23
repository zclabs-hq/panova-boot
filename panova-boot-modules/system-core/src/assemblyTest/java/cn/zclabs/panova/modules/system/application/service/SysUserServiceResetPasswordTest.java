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
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.modules.system.api.enums.LoginSessionRevokeReason;
import cn.zclabs.panova.modules.system.application.guard.UserGuard;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import cn.zclabs.panova.modules.system.domain.setting.PasswordSetting;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 平台侧只有平台管理员能重置特权账号的密码
 * 重置成功后撤销该用户的登录会话与刷新令牌，并终止以该用户为目标的代入会话
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-15
 */
@ExtendWith(MockitoExtension.class)
class SysUserServiceResetPasswordTest {
    @Mock(answer = Answers.RETURNS_MOCKS)
    private OperationLogRecorder operationLogRecorder;

    /**
     * 目标用户 ID
     */
    private static final Long TARGET_USER_ID = 7L;

    @Mock
    private SysUserRepository sysUserRepository;

    @Mock
    private SysRoleRepository sysRoleRepository;

    @Mock
    private SysIdentityService sysIdentityService;

    @Mock
    private SysLoginSessionService sysLoginSessionService;

    @Mock
    private SysImpersonationSessionService sysImpersonationSessionService;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private UserGuard userGuard;

    @Mock
    private SysSettingRuntimeService sysSettingRuntimeService;

    @InjectMocks
    private SysUserService sysUserService;

    @AfterEach
    void clearContext() {
        UserContextHolder.clear();
    }

    @Test
    void platformNonAdminCannotResetPrivilegedAccount() {
        WorkspaceTestSupport.enter(null);
        when(userGuard.isCurrentPlatformAdmin()).thenReturn(false);
        when(sysRoleRepository.existsPlatformRoleByUserId(TARGET_USER_ID)).thenReturn(true);

        assertThatThrownBy(() -> sysUserService.resetPassword(TARGET_USER_ID, "new-hash"))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getResultCode()).isEqualTo(ResultCode.API_PERMISSION_DENIED));

        verify(sysIdentityService, never()).updateAccountCredential(TARGET_USER_ID, "new-hash");
        verify(sysUserRepository, never()).update(any(SysUser.class));
        verify(sysLoginSessionService, never()).revokeAllByUser(TARGET_USER_ID, LoginSessionRevokeReason.PASSWORD_CHANGED);
    }

    @Test
    void platformAdminCanResetPrivilegedAccount() {
        WorkspaceTestSupport.enter(null);
        when(userGuard.isCurrentPlatformAdmin()).thenReturn(true);
        SysUser user = new SysUser();
        user.setId(TARGET_USER_ID);
        user.setAccount("target");
        when(sysUserRepository.findById(TARGET_USER_ID)).thenReturn(user);
        when(passwordEncoder.encode("new-hash")).thenReturn("encoded");
        when(sysUserRepository.update(user)).thenReturn(true);

        sysUserService.resetPassword(TARGET_USER_ID, "new-hash");

        verify(sysIdentityService).updateAccountCredential(TARGET_USER_ID, "encoded");
        verify(sysUserRepository).update(user);
        verify(sysLoginSessionService).revokeAllByUser(TARGET_USER_ID, LoginSessionRevokeReason.PASSWORD_CHANGED);
        verify(sysImpersonationSessionService).terminateAllByTargetUser(TARGET_USER_ID);
    }

    @Test
    void platformNonAdminCanResetPlainMember() {
        WorkspaceTestSupport.enter(null);
        when(userGuard.isCurrentPlatformAdmin()).thenReturn(false);
        when(sysRoleRepository.existsPlatformRoleByUserId(TARGET_USER_ID)).thenReturn(false);
        SysUser user = new SysUser();
        user.setId(TARGET_USER_ID);
        user.setAccount("target");
        when(sysUserRepository.findById(TARGET_USER_ID)).thenReturn(user);
        when(passwordEncoder.encode("new-hash")).thenReturn("encoded");
        when(sysUserRepository.update(user)).thenReturn(true);

        sysUserService.resetPassword(TARGET_USER_ID, "new-hash");

        verify(sysIdentityService).updateAccountCredential(TARGET_USER_ID, "encoded");
        verify(sysLoginSessionService).revokeAllByUser(TARGET_USER_ID, LoginSessionRevokeReason.PASSWORD_CHANGED);
    }

    @Test
    void resetMarksPasswordChangeRequiredWhenPolicyEnabled() {
        WorkspaceTestSupport.enter(null);
        when(userGuard.isCurrentPlatformAdmin()).thenReturn(true);
        when(sysSettingRuntimeService.getPasswordPolicy())
            .thenReturn(new PasswordSetting(8, true, true, true, false, 90, 7, true));
        SysUser user = new SysUser();
        user.setId(TARGET_USER_ID);
        user.setAccount("target");
        when(sysUserRepository.findById(TARGET_USER_ID)).thenReturn(user);
        when(passwordEncoder.encode("new-hash")).thenReturn("encoded");
        when(sysUserRepository.update(user)).thenReturn(true);

        sysUserService.resetPassword(TARGET_USER_ID, "new-hash");

        assertThat(user.isPasswordChangeRequired()).isTrue();
    }

    @Test
    void resetKeepsPasswordChangeFlagWhenPolicyDisabled() {
        WorkspaceTestSupport.enter(null);
        when(userGuard.isCurrentPlatformAdmin()).thenReturn(true);
        when(sysSettingRuntimeService.getPasswordPolicy()).thenReturn(PasswordSetting.defaultSetting());
        SysUser user = new SysUser();
        user.setId(TARGET_USER_ID);
        user.setAccount("target");
        when(sysUserRepository.findById(TARGET_USER_ID)).thenReturn(user);
        when(passwordEncoder.encode("new-hash")).thenReturn("encoded");
        when(sysUserRepository.update(user)).thenReturn(true);

        sysUserService.resetPassword(TARGET_USER_ID, "new-hash");

        assertThat(user.isPasswordChangeRequired()).isFalse();
    }
}
