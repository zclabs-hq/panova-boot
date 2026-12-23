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

import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.LogDispatcher;
import cn.zclabs.panova.infrastructure.log.OperationLogTestSupport;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.modules.system.application.guard.RoleAssignGuard;
import cn.zclabs.panova.modules.system.application.guard.TenantMemberGuard;
import cn.zclabs.panova.modules.system.application.guard.UserGuard;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.entity.SysUserRole;
import cn.zclabs.panova.modules.system.domain.enums.RoleUserAssignType;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRoleRepository;
import cn.zclabs.panova.plugins.log.storage.api.dto.OperationLogEventDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 权限操作在真实记录器中只生成有效变更，事务回滚不留下成功日志
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
class SysUserRoleOperationLogTest {

    /** 角色关联仓储 */
    private final SysUserRoleRepository repository = mock(SysUserRoleRepository.class);

    /** 用户仓储 */
    private final SysUserRepository userRepository = mock(SysUserRepository.class);

    /** 日志写入入口 */
    private final LogDispatcher writer = mock(LogDispatcher.class);

    /** 最终提交给存储层的日志 */
    private final List<OperationLogEventDTO> events = new ArrayList<>();

    /** 使用实际事务记录器的角色服务 */
    private final SysUserRoleService service = new SysUserRoleService(
        OperationLogTestSupport.recorder(writer), userRepository, repository, mock(SysRoleService.class),
        mock(RoleAssignGuard.class), mock(TenantMemberGuard.class), mock(UserGuard.class),
        mock(IdentifierGenerator.class), mock(UserContextCache.class));

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        source.setDefaultEncoding("UTF-8");
        new I18nUtils(source);
        WorkspaceTestSupport.enter(null);
        doAnswer(call -> events.add(call.getArgument(0))).when(writer).dispatchOperation(any());
        doAnswer(call -> events.addAll(call.<List<OperationLogEventDTO>>getArgument(0)))
            .when(writer).dispatchOperations(any());
    }

    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.clear();
        UserContextHolder.clear();
    }

    @Test
    void unbindingAlreadyAbsentUsersProducesNoOperation() {
        when(repository.findByRoleIdAndUserIds(9L, Set.of(7L))).thenReturn(List.of());

        service.assignRoleUsers(9L, List.of(7L, 7L), RoleUserAssignType.UNBIND);

        assertThat(events).isEmpty();
    }

    @Test
    void bindingExistingUsersIsRejectedWithoutSuccessLog() {
        when(repository.findByRoleIdAndUserIds(9L, Set.of(7L))).thenReturn(List.of(SysUserRole.of(7L, 9L)));

        assertThatThrownBy(() -> service.assignRoleUsers(9L, List.of(7L), RoleUserAssignType.BIND))
            .isInstanceOf(BizException.class);

        assertThat(events).isEmpty();
    }

    @Test
    void platformRoleSaveWithSameSelectionProducesNoOperation() {
        SysUser user = new SysUser();
        user.setVersion(0);
        when(userRepository.findById(7L)).thenReturn(user);
        when(repository.findRoleIdsByUserId(7L)).thenReturn(Set.of(8L, 9L));

        service.replacePlatformRoles(7L, List.of(9L, 8L, 9L), 0);

        assertThat(events).isEmpty();
    }

    @Test
    void unbindingRecordsOnceAfterCommit() {
        when(repository.findByRoleIdAndUserIds(9L, Set.of(7L, 8L)))
            .thenReturn(List.of(SysUserRole.of(7L, 9L)));
        beginTransaction();

        service.assignRoleUsers(9L, List.of(7L, 8L, 7L), RoleUserAssignType.UNBIND);

        assertThat(events).isEmpty();
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        assertThat(events).hasSize(1);
        assertThat(events.getFirst().bizId()).isEqualTo("9");
        verify(repository).removeByRoleIdAndUserIds(9L, Set.of(7L, 8L));
    }

    @Test
    void rollbackDiscardsSuccessfulPermissionChanges() {
        SysUser user = new SysUser();
        user.setVersion(0);
        when(userRepository.findById(7L)).thenReturn(user);
        when(userRepository.incrementVersion(7L, 0)).thenReturn(true);
        when(repository.findRoleIdsByUserId(7L)).thenReturn(Set.of(8L));
        beginTransaction();

        service.replacePlatformRoles(7L, List.of(9L), 0);
        TransactionSynchronizationManager.getSynchronizations().forEach(sync ->
            sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));

        assertThat(events).isEmpty();
    }

    /**
     * 建立实际事务的同步环境，日志在提交回调前只保存在当前事务
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private static void beginTransaction() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
    }
}
