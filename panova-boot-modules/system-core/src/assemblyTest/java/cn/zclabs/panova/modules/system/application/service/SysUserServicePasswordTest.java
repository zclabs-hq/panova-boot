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

import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.security.session.SessionRevocationManager;
import cn.zclabs.panova.modules.system.api.enums.LoginSessionRevokeReason;
import cn.zclabs.panova.modules.system.application.dto.user.SysUserPasswordUpdateDTO;
import cn.zclabs.panova.modules.system.domain.entity.SysIdentity;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 修改密码：用户记录并发修改未写入时报错，让事务回滚已换的凭据，且不撤销登录态
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-15
 */
@ExtendWith(MockitoExtension.class)
class SysUserServicePasswordTest {
    @Mock(answer = Answers.RETURNS_MOCKS)
    private OperationLogRecorder operationLogRecorder;

    /**
     * 测试用户 ID
     */
    private static final Long USER_ID = 7L;

    @Mock
    private SysUserRepository sysUserRepository;

    @Mock
    private SysIdentityService sysIdentityService;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private SessionRevocationManager sessionRevocationManager;

    @Mock
    private SysLoginSessionService sysLoginSessionService;

    @Mock
    private SysImpersonationSessionService sysImpersonationSessionService;

    @InjectMocks
    private SysUserService sysUserService;

    @Test
    void updatePasswordConflictFailsAndKeepsSessions() {
        SysUser user = new SysUser();
        user.setId(USER_ID);
        SysIdentity identity = SysIdentity.builder().credential("stored-hash").build();
        when(sysUserRepository.findById(USER_ID)).thenReturn(user);
        when(sysIdentityService.getAccountByUserId(USER_ID)).thenReturn(identity);
        when(passwordEncoder.matches("old", "stored-hash")).thenReturn(true);
        when(passwordEncoder.matches("new", "stored-hash")).thenReturn(false);
        when(passwordEncoder.encode("new")).thenReturn("new-hash");
        when(sysUserRepository.update(user)).thenReturn(false);

        assertThatThrownBy(() -> sysUserService.updatePassword(USER_ID, passwordDTO()))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getResultCode()).isEqualTo(ResultCode.CONCURRENT_UPDATE));

        // 凭据先于用户资料写入，抛出版本冲突异常使外层事务能够回滚凭据写入
        verify(sysIdentityService).updateAccountCredential(USER_ID, "new-hash");
        verify(sessionRevocationManager, never()).revokeUserSessions(anyLong());
    }

    /**
     * 用户修改密码后清除强制改密标记并记录修改时间
     * 由登录会话服务撤销该用户的会话和刷新令牌，另外终止以该用户为目标的代入会话
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    @Test
    void updatePasswordClearsRequiredFlagAndRevokesSessions() {
        SysUser user = new SysUser();
        user.setId(USER_ID);
        user.setAccount("u");
        user.setPasswordChangeRequired(1);
        SysIdentity identity = SysIdentity.builder().credential("stored-hash").build();
        when(sysUserRepository.findById(USER_ID)).thenReturn(user);
        when(sysIdentityService.getAccountByUserId(USER_ID)).thenReturn(identity);
        when(passwordEncoder.matches("old", "stored-hash")).thenReturn(true);
        when(passwordEncoder.matches("new", "stored-hash")).thenReturn(false);
        when(passwordEncoder.encode("new")).thenReturn("new-hash");
        when(sysUserRepository.update(user)).thenReturn(true);

        sysUserService.updatePassword(USER_ID, passwordDTO());

        assertThat(user.getPasswordChangeRequired()).isEqualTo(0);
        assertThat(user.getLastPasswordUpdateTime()).isNotNull();
        verify(sysLoginSessionService).revokeAllByUser(USER_ID, LoginSessionRevokeReason.PASSWORD_CHANGED);
        verify(sysImpersonationSessionService).terminateAllByTargetUser(USER_ID);
    }

    /**
     * 构造旧密码为 old、新密码为 new 的修改请求
     *
     * @return {@link SysUserPasswordUpdateDTO} 密码修改请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    private static SysUserPasswordUpdateDTO passwordDTO() {
        SysUserPasswordUpdateDTO dto = new SysUserPasswordUpdateDTO();
        dto.setOldPassword("old");
        dto.setNewPassword("new");
        dto.setConfirmPassword("new");
        return dto;
    }
}
