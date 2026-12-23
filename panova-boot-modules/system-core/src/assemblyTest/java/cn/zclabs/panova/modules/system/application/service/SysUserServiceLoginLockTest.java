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
import cn.zclabs.panova.infrastructure.security.login.LoginLockManager;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.application.guard.UserGuard;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserLoginLockVO;
import cn.zclabs.panova.modules.system.domain.entity.SysIdentity;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.repository.SysIdentityRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 管理员查看与解除用户登录锁定的测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-15
 */
@ExtendWith(MockitoExtension.class)
class SysUserServiceLoginLockTest {

    /**
     * 测试用户 ID
     */
    private static final Long USER_ID = 7L;

    /**
     * 会计入登录失败的登录方式
     */
    private static final List<IdentityType> LOGIN_TYPES = List.of(IdentityType.ACCOUNT, IdentityType.EMAIL, IdentityType.PHONE);

    @Mock(answer = Answers.RETURNS_MOCKS)
    private OperationLogRecorder operationLogRecorder;

    @Mock
    private SysUserRepository sysUserRepository;

    @Mock
    private SysIdentityRepository sysIdentityRepository;

    @Mock
    private LoginLockManager loginLockManager;

    @Spy
    private UserGuard userGuard;

    @InjectMocks
    private SysUserService sysUserService;

    @BeforeEach
    void setUp() {
        WorkspaceTestSupport.enter(null);
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void listLoginLocksReturnsVerifiedIdentitiesInFixedOrder() {
        when(sysUserRepository.findById(USER_ID)).thenReturn(user("zhang"));
        when(sysIdentityRepository.findVerifiedByUserIds(List.of(USER_ID), LOGIN_TYPES))
            .thenReturn(List.of(identity(IdentityType.EMAIL, "zhang@example.com"), identity(IdentityType.ACCOUNT, "zhang")));
        when(loginLockManager.getFailureCount("ACCOUNT:zhang")).thenReturn(5L);
        when(loginLockManager.getLockRemainingSeconds("ACCOUNT:zhang")).thenReturn(900L);
        when(loginLockManager.getFailureCount("EMAIL:zhang@example.com")).thenReturn(1L);
        when(loginLockManager.getLockRemainingSeconds("EMAIL:zhang@example.com")).thenReturn(0L);

        List<SysUserLoginLockVO> locks = sysUserService.listLoginLocks(USER_ID);

        assertThat(locks).containsExactly(
            new SysUserLoginLockVO(IdentityType.ACCOUNT, 5L, 900L),
            new SysUserLoginLockVO(IdentityType.EMAIL, 1L, 0L));
    }

    @Test
    void listLoginLocksRejectsTenantWorkspace() {
        WorkspaceTestSupport.enter(3L);

        assertThatThrownBy(() -> sysUserService.listLoginLocks(USER_ID))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getResultCode()).isEqualTo(ResultCode.API_PERMISSION_DENIED));
        verify(loginLockManager, never()).getFailureCount(anyString());
    }

    @Test
    void unlockLoginClearsEveryVerifiedIdentity() {
        when(sysUserRepository.findById(USER_ID)).thenReturn(user("zhang"));
        when(sysIdentityRepository.findVerifiedByUserIds(List.of(USER_ID), LOGIN_TYPES))
            .thenReturn(List.of(identity(IdentityType.ACCOUNT, "zhang"), identity(IdentityType.PHONE, "+8613800000000")));

        sysUserService.unlockLogin(USER_ID);

        verify(loginLockManager).unlock("ACCOUNT:zhang");
        verify(loginLockManager).unlock("PHONE:+8613800000000");
        verify(operationLogRecorder).update(USER_ID, "zhang");
    }

    @Test
    void unlockLoginRejectsTenantWorkspace() {
        WorkspaceTestSupport.enter(3L);

        assertThatThrownBy(() -> sysUserService.unlockLogin(USER_ID)).isInstanceOf(BizException.class);
        verify(loginLockManager, never()).unlock(any());
    }

    @Test
    void unlockLoginProtectsBuiltinAdminFromOtherOperators() {
        when(sysUserRepository.findById(USER_ID)).thenReturn(user("admin"));
        doReturn(false).when(userGuard).isCurrentAdminAccount();

        assertThatThrownBy(() -> sysUserService.unlockLogin(USER_ID))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getResultCode()).isEqualTo(ResultCode.API_PERMISSION_DENIED));
        verify(loginLockManager, never()).unlock(any());
    }

    private static SysUser user(String account) {
        SysUser user = new SysUser();
        user.setId(USER_ID);
        user.setAccount(account);
        return user;
    }

    private static SysIdentity identity(IdentityType identityType, String identifier) {
        return SysIdentity.builder().userId(USER_ID).identityType(identityType).identifier(identifier).build();
    }
}
