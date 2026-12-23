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
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.LogDispatcher;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.log.OperationLogTestSupport;
import cn.zclabs.panova.infrastructure.security.session.SessionRevocationManager;
import cn.zclabs.panova.modules.system.application.guard.UserGuard;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 平台删除用户时同步释放其全部登录身份、记录删除日志并撤销登录会话
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@ExtendWith(MockitoExtension.class)
class SysUserServiceRemoveTest {

    @Mock
    private SysUserRepository sysUserRepository;

    @Mock
    private SysIdentityService sysIdentityService;

    @Mock
    private SessionRevocationManager sessionRevocationManager;

    @Mock
    private UserGuard userGuard;

    /**
     * 接收操作日志的分发器，测试从中核对删除日志
     */
    private final LogDispatcher logDispatcher = mock(LogDispatcher.class);

    @Spy
    private OperationLogRecorder operationLogRecorder = OperationLogTestSupport.recorder(logDispatcher);

    @InjectMocks
    private SysUserService sysUserService;

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        messages.setDefaultEncoding("UTF-8");
        new I18nUtils(messages);
        WorkspaceTestSupport.enter(null);
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void removeDeletesUsersAndReleasesAllIdentities() {
        SysUser alice = user(7L, "alice");
        SysUser bob = user(8L, "bob");
        List<Long> ids = List.of(7L, 8L);
        when(sysUserRepository.findByIds(ids)).thenReturn(List.of(alice, bob));

        sysUserService.remove(ids);

        InOrder order = inOrder(sysUserRepository, sysIdentityService);
        order.verify(sysUserRepository).removeByIds(ids);
        order.verify(sysIdentityService).removeByUserIds(ids);
        verify(sessionRevocationManager).revokeUserSessions(Set.of(7L, 8L));
        assertThat(OperationLogTestSupport.dispatched(logDispatcher)).hasSize(2);
    }

    @Test
    void removeStopsBeforeDeletingIdentitiesWhenBuiltinAdminIncluded() {
        SysUser admin = user(1L, "admin");
        List<Long> ids = List.of(1L);
        when(sysUserRepository.findByIds(ids)).thenReturn(List.of(admin));

        assertThatThrownBy(() -> sysUserService.remove(ids))
            .isInstanceOf(BizException.class);

        verify(sysUserRepository, never()).removeByIds(any());
        verify(sysIdentityService, never()).removeByUserIds(any());
        verify(sessionRevocationManager, never()).revokeUserSessions(anyCollection());
    }

    /**
     * 构造测试用户实体
     *
     * @param id      用户 ID
     * @param account 登录账号
     * @return {@link SysUser} 用户实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private static SysUser user(Long id, String account) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setAccount(account);
        return user;
    }
}
