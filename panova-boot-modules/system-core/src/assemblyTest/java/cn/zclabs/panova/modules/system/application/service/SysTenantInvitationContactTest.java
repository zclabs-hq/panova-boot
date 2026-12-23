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

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.api.enums.TenantInvitationStatus;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserVO;
import cn.zclabs.panova.modules.system.domain.entity.SysIdentity;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.domain.entity.SysTenantInvitation;
import cn.zclabs.panova.modules.system.domain.repository.SysIdentityRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantInvitationRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * 核对手机号和邮箱的邀请范围，以及同一用户按不同登录方式提交时的处理结果
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-08
 */
@ExtendWith(MockitoExtension.class)
class SysTenantInvitationContactTest {

    /** 当前租户 */
    private static final long TENANT_ID = 2L;

    /** 具有多个登录方式的测试用户 */
    private static final long INVITEE_ID = 12L;

    /** 用于邮箱查找的测试标识 */
    private static final String EMAIL = "invitee@example.invalid";

    @Mock
    private SysIdentityRepository identities;
    @Mock
    private SysUserService users;
    @Mock
    private SysTenantService tenants;
    @Mock
    private SysTenantInvitationRepository invitations;
    @Mock
    private SysTenantUserRepository members;
    @Mock
    private SysTenantQuotaService quota;
    @Mock
    private SysUserRoleService roles;
    @Mock
    private SysMessageService messages;
    @Mock
    private OperationLogRecorder operationLog;
    @Mock
    private OperationLogRecorder.Builder logEntry;

    @InjectMocks
    private SysTenantUserService tenantUsers;

    /** 使用实际邀请和账号查找逻辑，存储与通知由替身接收 */
    private SysTenantInvitationService service;

    @BeforeEach
    void setUp() {
        UserContextHolder.set(UserContext.ofSystem().toBuilder().userId(7L)
            .session(UserContext.Session.workspace(TENANT_ID)).build());
        service = new SysTenantInvitationService(invitations, members, tenants, tenantUsers, roles,
            messages, operationLog);
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @ParameterizedTest
    @CsvSource({
        "EMAIL, '  INVITEE@EXAMPLE.INVALID  ', invitee@example.invalid, Mixed_Case_Account, i***@example.invalid",
        "PHONE, '00 1 (202) 555-0136', +12025550136, 0012025550136, +12****0136"
    })
    void normalizedContactAndExactAccountUseTheSamePendingInvitation(IdentityType type, String raw, String normalized,
                                                                    String account, String expectedDisplay) {
        when(identities.findVerifiedByTypeAndIdentifier(type, normalized)).thenReturn(enabledIdentity());
        when(identities.findByTypeAndIdentifier(IdentityType.ACCOUNT, account)).thenReturn(enabledIdentity());
        when(users.getById(INVITEE_ID)).thenReturn(SysUserVO.builder().status(CommonStatus.ENABLED.getCode()).build());
        var tenant = new SysTenant();
        tenant.setName("测试租户");
        when(tenants.getTenantOrThrow(TENANT_ID)).thenReturn(tenant);
        when(operationLog.update(INVITEE_ID, null)).thenReturn(logEntry);
        when(invitations.findPendingByTenantIdAndInviteeId(TENANT_ID, INVITEE_ID))
            .thenReturn(null, SysTenantInvitation.builder().build());

        service.inviteByIdentifier(type, raw);
        service.inviteByIdentifier(IdentityType.ACCOUNT, account);

        var saved = ArgumentCaptor.forClass(SysTenantInvitation.class);
        verify(invitations).save(saved.capture());
        SysTenantInvitation pending = saved.getValue();
        assertEquals(INVITEE_ID, pending.getInviteeUserId());
        assertEquals(expectedDisplay, pending.getInviteeIdentifier());
        assertEquals(TENANT_ID, pending.getTenantId());
        assertEquals(TenantInvitationStatus.PENDING.getCode(), pending.getStatus());
        verify(messages).send(argThat(command -> command.userIds().equals(List.of(INVITEE_ID))));
        verify(operationLog).update(INVITEE_ID, null);
        verify(logEntry).record("system.operation.tenant.invite");
        verifyNoMoreInteractions(messages, operationLog);
    }

    @ParameterizedTest
    @CsvSource({
        "a, *",
        "ab, a*",
        "abc, a***c",
        "abcd, a***d",
        "zhangsan, zh***an",
        "Mixed_Case_Account, Mi***nt"
    })
    void accountInvitationStoresMaskedAccountDisplay(String account, String expectedDisplay) {
        when(identities.findByTypeAndIdentifier(IdentityType.ACCOUNT, account)).thenReturn(enabledIdentity());
        when(users.getById(INVITEE_ID)).thenReturn(SysUserVO.builder().status(CommonStatus.ENABLED.getCode()).build());
        var tenant = new SysTenant();
        tenant.setName("测试租户");
        when(tenants.getTenantOrThrow(TENANT_ID)).thenReturn(tenant);
        when(operationLog.update(INVITEE_ID, account)).thenReturn(logEntry);

        service.inviteByIdentifier(IdentityType.ACCOUNT, account);

        var saved = ArgumentCaptor.forClass(SysTenantInvitation.class);
        verify(invitations).save(saved.capture());
        assertEquals(expectedDisplay, saved.getValue().getInviteeIdentifier());
    }

    @Test
    void emailWithoutAVerifiedBindingDoesNotReadProfileOrInvite() {
        service.inviteByIdentifier(IdentityType.EMAIL, EMAIL);

        verify(identities).findVerifiedByTypeAndIdentifier(IdentityType.EMAIL, EMAIL);
        verifyNoMoreInteractions(identities);
        verifyNoInteractions(users, members, invitations, messages, operationLog);
    }

    @Test
    void disabledContactOrAccountDoesNotInvite() {
        when(identities.findVerifiedByTypeAndIdentifier(IdentityType.EMAIL, EMAIL)).thenReturn(
            SysIdentity.builder().userId(INVITEE_ID).status(CommonStatus.DISABLED.getCode()).build(),
            enabledIdentity());
        when(users.getById(INVITEE_ID)).thenReturn(SysUserVO.builder().status(CommonStatus.DISABLED.getCode()).build());

        service.inviteByIdentifier(IdentityType.EMAIL, EMAIL);
        service.inviteByIdentifier(IdentityType.EMAIL, EMAIL);

        verify(users).getById(INVITEE_ID);
        verifyNoInteractions(members, invitations, messages, operationLog);
    }

    @Test
    void platformAccountMatchedByEmailOrAccountSilentlySkipsInvitation() {
        when(identities.findVerifiedByTypeAndIdentifier(IdentityType.EMAIL, EMAIL)).thenReturn(enabledIdentity());
        when(identities.findByTypeAndIdentifier(IdentityType.ACCOUNT, "platform_admin")).thenReturn(enabledIdentity());
        when(users.getById(INVITEE_ID)).thenReturn(SysUserVO.builder().status(CommonStatus.ENABLED.getCode()).build());
        when(roles.hasPlatformRole(INVITEE_ID)).thenReturn(true);

        service.inviteByIdentifier(IdentityType.EMAIL, EMAIL);
        service.inviteByIdentifier(IdentityType.ACCOUNT, "platform_admin");

        verifyNoInteractions(members, invitations, messages, operationLog);
    }

    @Test
    void existingMemberMatchedByEmailDoesNotInvite() {
        when(identities.findVerifiedByTypeAndIdentifier(IdentityType.EMAIL, EMAIL)).thenReturn(enabledIdentity());
        when(users.getById(INVITEE_ID)).thenReturn(SysUserVO.builder().status(CommonStatus.ENABLED.getCode()).build());
        when(members.existsByTenantIdAndUserId(TENANT_ID, INVITEE_ID)).thenReturn(true);

        service.inviteByIdentifier(IdentityType.EMAIL, EMAIL);

        verifyNoInteractions(invitations, messages, operationLog);
    }

    @ParameterizedTest
    @CsvSource({"PHONE, invalid-phone", "EMAIL, invalid-email", "WECOM, fixture-oauth"})
    void invalidIdentifierOrUnsupportedTypeIsRejectedBeforeLookup(IdentityType type, String identifier) {
        assertThrows(BizException.class, () -> service.inviteByIdentifier(type, identifier));

        verifyNoInteractions(identities, users, invitations, messages, operationLog);
    }

    private static SysIdentity enabledIdentity() {
        return SysIdentity.builder().userId(INVITEE_ID).status(CommonStatus.ENABLED.getCode()).build();
    }
}
