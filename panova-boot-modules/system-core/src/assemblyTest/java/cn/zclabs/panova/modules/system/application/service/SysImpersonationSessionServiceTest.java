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

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.config.SaTokenConfig;
import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.context.OriginContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.ipregion.IpRegionLookup;
import cn.zclabs.panova.infrastructure.log.login.LoginLogRecorder;
import cn.zclabs.panova.infrastructure.security.session.RequestPermissionCache;
import cn.zclabs.panova.infrastructure.security.session.SessionContextCache;
import cn.zclabs.panova.infrastructure.security.session.SessionRevocationManager;
import cn.zclabs.panova.infrastructure.security.token.TokenHasher;
import cn.zclabs.panova.infrastructure.web.IpUtils;
import cn.zclabs.panova.modules.system.api.enums.ImpersonationStatus;
import cn.zclabs.panova.modules.system.application.assembler.SysImpersonationSessionAssemblerImpl;
import cn.zclabs.panova.modules.system.application.dto.auth.SysImpersonationStartDTO;
import cn.zclabs.panova.modules.system.domain.entity.SysImpersonationSession;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.domain.entity.SysTenantUser;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.repository.SysImpersonationSessionRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantUserRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import cn.zclabs.panova.modules.system.domain.setting.ImpersonationSetting;
import cn.zclabs.panova.modules.system.support.EmptyIpRegionLookupContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 核对代入会话的发起、审计、事务补偿与并发结束后的状态
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-22
 */
@ExtendWith(MockitoExtension.class)
class SysImpersonationSessionServiceTest {

    /**
     * 发起代入的测试用户 ID
     */
    private static final Long ACTOR_USER_ID = 1L;

    /**
     * 代入目标用户 ID
     */
    private static final Long TARGET_USER_ID = 2L;

    /**
     * 代入目标所属的测试租户 ID
     */
    private static final Long TARGET_TENANT_ID = 10L;

    /**
     * 发起者会话使用的测试令牌
     */
    private static final String ACTOR_TOKEN = "actor-token";

    /**
     * 代入会话使用的测试令牌
     */
    private static final String IMPERSONATION_TOKEN = "impersonation-token";

    @Mock
    private SysImpersonationSessionRepository sysImpersonationSessionRepository;

    @Mock
    private SysUserRepository sysUserRepository;

    @Mock
    private SysTenantRepository sysTenantRepository;

    @Mock
    private SysTenantUserRepository sysTenantUserRepository;

    @Mock
    private SessionContextCache sessionContextCache;

    @Mock
    private SessionRevocationManager sessionRevocationManager;

    @Mock
    private SysSettingValueService sysSettingValueService;

    @Mock
    private LoginLogRecorder loginLogRecorder;

    /**
     * 不装配 IP 实现插件的测试上下文
     */
    private EmptyIpRegionLookupContext ipContext;

    /**
     * 手工装配的代入服务，用于验证会话生命周期
     */
    private SysImpersonationSessionService service;

    @BeforeEach
    void setUp() {
        ipContext = new EmptyIpRegionLookupContext();
        service = createService(ipContext.lookup());
    }

    private SysImpersonationSessionService createService(IpRegionLookup lookup) {
        return new SysImpersonationSessionService(
            sysImpersonationSessionRepository,
            sysTenantRepository,
            sysTenantUserRepository,
            sysUserRepository,
            new SysImpersonationSessionAssemblerImpl(),
            sysSettingValueService,
            loginLogRecorder,
            lookup,
            sessionContextCache,
            sessionRevocationManager);
    }

    @AfterEach
    void tearDown() {
        if (ipContext != null) {
            ipContext.close();
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
        TransactionSynchronizationManager.setActualTransactionActive(false);
        UserContextHolder.clear();
        RequestPermissionCache.clear();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void auditKeepsKnownOperatorWhenActivityUpdateFails() {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        RequestPermissionCache.bind(IMPERSONATION_TOKEN, TARGET_USER_ID, TARGET_TENANT_ID);
        SysImpersonationSession session = activeSession(101L,
            cn.zclabs.panova.infrastructure.security.token.TokenHasher.sha256Hex(IMPERSONATION_TOKEN));
        when(sysImpersonationSessionRepository.findByTokenValueHash(any())).thenReturn(session);
        doThrow(new IllegalStateException("touch failed"))
            .when(sysImpersonationSessionRepository).touchLastAudited(any(), any());

        Optional<OriginContext.Impersonator> impersonator = service.audit(IMPERSONATION_TOKEN, "/test");

        assertEquals(101L, impersonator.orElseThrow().sessionId());
        assertEquals(session.getActorUserId(), impersonator.orElseThrow().operatorUserId());
    }

    @Test
    void concurrentEndRejectsWithoutClearingToken() {
        SysImpersonationSession session = activeSession(103L,
            cn.zclabs.panova.infrastructure.security.token.TokenHasher.sha256Hex(IMPERSONATION_TOKEN));
        when(sysImpersonationSessionRepository.findByTokenValueHash(any())).thenReturn(session);
        when(sysImpersonationSessionRepository.terminateById(any(), any(), any())).thenReturn(0);

        try (MockedStatic<StpUtil> stp = org.mockito.Mockito.mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getTokenValue).thenReturn(IMPERSONATION_TOKEN);
            assertThrows(RuntimeException.class, service::end);
            stp.verify(() -> StpUtil.logoutByTokenValue(IMPERSONATION_TOKEN), never());
        }

        verify(sessionContextCache, never()).evict(IMPERSONATION_TOKEN);
    }

    @Test
    void startPersistsIpAndEmptyRegionWhenProviderMissing() {
        verifyStoredRegion(service, Chars.EMPTY);
    }

    @Test
    void startPreservesLongRegion() {
        String region = "Netherlands|North Holland|Amsterdam|"
            + "CIRA Canadian Internet Registration Authority Autorit Canadienne pour les enregistrements Internet";
        IpRegionLookup lookup = mock(IpRegionLookup.class);
        when(lookup.searchFormatted("127.0.0.1")).thenReturn(region);
        verifyStoredRegion(createService(lookup), region);
    }

    private void verifyStoredRegion(SysImpersonationSessionService sessionService, String region) {
        when(sysImpersonationSessionRepository.findActiveByTokenHashOrActorUserId(any(), eq(ACTOR_USER_ID)))
            .thenReturn(List.of());
        prepareStartDependencies();

        try (MockedStatic<StpUtil> _ = mockStpForStart();
             MockedStatic<IpUtils> _ = mockIp();
             MockedStatic<SaManager> saManager = org.mockito.Mockito.mockStatic(SaManager.class)) {
            saManager.when(SaManager::getConfig).thenReturn(new SaTokenConfig());

            sessionService.start(startRequest());

            ArgumentCaptor<SysImpersonationSession> captor = ArgumentCaptor.forClass(SysImpersonationSession.class);
            verify(sysImpersonationSessionRepository).save(captor.capture());
            SysImpersonationSession saved = captor.getValue();
            assertEquals("127.0.0.1", saved.getClientIp());
            assertEquals(region, saved.getClientRegion());
            assertEquals("test-agent", saved.getUserAgent());
            assertEquals(ACTOR_USER_ID, saved.getActorUserId());
            assertEquals(TARGET_USER_ID, saved.getTargetUserId());
            assertEquals(TARGET_TENANT_ID, saved.getTargetTenantId());
        }
    }

    @Test
    void startRejectsWhenCurrentTokenIsActiveImpersonation() {
        SysImpersonationSession current = activeSession(80L, TokenHasher.sha256Hex(ACTOR_TOKEN));
        when(sysImpersonationSessionRepository.findActiveByTokenHashOrActorUserId(
            TokenHasher.sha256Hex(ACTOR_TOKEN), ACTOR_USER_ID)).thenReturn(List.of(current));

        try (MockedStatic<StpUtil> stp = mockStpForStart()) {
            BizException exception = assertThrows(BizException.class, () -> service.start(startRequest()));
            assertEquals(ResultCode.BAD_REQUEST, exception.getResultCode());
            assertEquals("system.impersonation.already-active", exception.getMessageKey());
            verify(sysImpersonationSessionRepository, never()).terminateById(any(), any(), any());
            stp.verify(() -> StpUtil.createLoginSession(any(), any()), never());
        }
    }

    @Test
    void startRejectsMissingTarget() {
        try (MockedStatic<StpUtil> _ = mockStpForStart()) {
            BizException exception = assertThrows(BizException.class, () -> service.start(startRequest()));
            assertEquals(ResultCode.NOT_FOUND, exception.getResultCode());
            assertEquals("system.impersonation.target.not-found", exception.getMessageKey());
            verify(sysImpersonationSessionRepository, never()).save(any());
        }
    }

    @Test
    void startRejectsDisabledTarget() {
        SysUser target = user(TARGET_USER_ID, "target");
        target.setStatus(0);
        when(sysUserRepository.findById(TARGET_USER_ID)).thenReturn(target);
        try (MockedStatic<StpUtil> _ = mockStpForStart()) {
            BizException exception = assertThrows(BizException.class, () -> service.start(startRequest()));
            assertEquals(ResultCode.BAD_REQUEST, exception.getResultCode());
            assertEquals("system.impersonation.target.disabled", exception.getMessageKey());
            verify(sysImpersonationSessionRepository, never()).save(any());
        }
    }

    @Test
    void startFailureCleansNewTokenAndRollbackKeepsOldToken() {
        beginTransaction();
        SysImpersonationSession oldSession = activeSession(90L, "old-token-hash");
        when(sysImpersonationSessionRepository.findActiveByTokenHashOrActorUserId(any(), eq(ACTOR_USER_ID)))
            .thenReturn(List.of(oldSession));
        when(sysImpersonationSessionRepository.terminateById(any(), any(), any())).thenReturn(1);
        prepareStartDependencies();
        doThrow(new IllegalStateException("database write failed"))
            .when(sysImpersonationSessionRepository).save(any());

        try (MockedStatic<StpUtil> stp = mockStpForStart();
             MockedStatic<IpUtils> _ = mockIp()) {
            assertThrows(IllegalStateException.class, () -> service.start(startRequest()));
            verify(sessionContextCache).evict(IMPERSONATION_TOKEN);
            stp.verify(() -> StpUtil.logoutByTokenValue(IMPERSONATION_TOKEN));

            completeTransaction(TransactionSynchronization.STATUS_ROLLED_BACK);
            verify(sessionContextCache).evict(IMPERSONATION_TOKEN);
            stp.verify(() -> StpUtil.logoutByTokenValue(IMPERSONATION_TOKEN));
            verify(sessionRevocationManager, never()).revokeSessionByAccessTokenHash(
                oldSession.getTargetUserId(), oldSession.getTokenValueHash());
        }
    }

    @Test
    void endRollbackKeepsTokenActive() {
        beginTransaction();
        SysImpersonationSession session = activeSession(100L, "token-hash");
        when(sysImpersonationSessionRepository.findByTokenValueHash(any())).thenReturn(session);
        when(sysImpersonationSessionRepository.terminateById(any(), any(), any())).thenReturn(1);

        try (MockedStatic<StpUtil> stp = org.mockito.Mockito.mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getTokenValue).thenReturn(IMPERSONATION_TOKEN);
            service.end();
            verify(sessionContextCache, never()).evict(IMPERSONATION_TOKEN);
            stp.verify(() -> StpUtil.logoutByTokenValue(IMPERSONATION_TOKEN), never());

            completeTransaction(TransactionSynchronization.STATUS_ROLLED_BACK);
            verify(sessionContextCache, never()).evict(IMPERSONATION_TOKEN);
            stp.verify(() -> StpUtil.logoutByTokenValue(IMPERSONATION_TOKEN), never());
        }
    }

    @Test
    void endCommitRevokesTokenAfterCommit() {
        beginTransaction();
        SysImpersonationSession session = activeSession(101L, "token-hash");
        when(sysImpersonationSessionRepository.findByTokenValueHash(any())).thenReturn(session);
        when(sysImpersonationSessionRepository.terminateById(any(), any(), any())).thenReturn(1);

        try (MockedStatic<StpUtil> stp = org.mockito.Mockito.mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getTokenValue).thenReturn(IMPERSONATION_TOKEN);
            service.end();
            for (TransactionSynchronization synchronization
                : List.copyOf(TransactionSynchronizationManager.getSynchronizations())) {
                synchronization.afterCommit();
            }
            verify(sessionContextCache).evict(IMPERSONATION_TOKEN);
            stp.verify(() -> StpUtil.logoutByTokenValue(IMPERSONATION_TOKEN));
        }
    }

    private void prepareStartDependencies() {
        SysUser actor = user(ACTOR_USER_ID, "admin");
        SysUser target = user(TARGET_USER_ID, "target");
        when(sysUserRepository.findById(ACTOR_USER_ID)).thenReturn(actor);
        when(sysUserRepository.findById(TARGET_USER_ID)).thenReturn(target);

        SysTenant tenant = new SysTenant();
        tenant.setId(TARGET_TENANT_ID);
        tenant.setName("示例租户");
        tenant.setStatus(1);
        when(sysTenantRepository.findById(TARGET_TENANT_ID)).thenReturn(tenant);

        SysTenantUser membership = SysTenantUser.builder()
            .id(20L).tenantId(TARGET_TENANT_ID).userId(TARGET_USER_ID).status(1)
            .currentOrgId(30L).currentDeptId(40L).currentPositionId(50L).build();
        when(sysTenantUserRepository.findByTenantIdAndUserId(TARGET_TENANT_ID, TARGET_USER_ID))
            .thenReturn(membership);
        when(sysSettingValueService.getPlatformImpersonationSetting()).thenReturn(ImpersonationSetting.defaultSetting());
    }

    private MockedStatic<StpUtil> mockStpForStart() {
        MockedStatic<StpUtil> stp = org.mockito.Mockito.mockStatic(StpUtil.class);
        stp.when(StpUtil::getLoginIdAsLong).thenReturn(ACTOR_USER_ID);
        stp.when(StpUtil::getLoginDeviceType).thenReturn("default");
        stp.when(StpUtil::getTokenValue).thenReturn(ACTOR_TOKEN);
        stp.when(() -> StpUtil.createLoginSession(any(), any())).thenReturn(IMPERSONATION_TOKEN);
        return stp;
    }

    private static MockedStatic<IpUtils> mockIp() {
        MockedStatic<IpUtils> ip = org.mockito.Mockito.mockStatic(IpUtils.class);
        ip.when(IpUtils::getClientIp).thenReturn("127.0.0.1");
        ip.when(IpUtils::getUserAgent).thenReturn("test-agent");
        ip.when(() -> IpUtils.truncateUserAgent("test-agent")).thenReturn("test-agent");
        return ip;
    }

    private static SysImpersonationStartDTO startRequest() {
        SysImpersonationStartDTO request = new SysImpersonationStartDTO();
        request.setTargetTenantId(TARGET_TENANT_ID);
        request.setTargetUserId(TARGET_USER_ID);
        request.setReason("排查问题");
        return request;
    }

    private static SysUser user(Long id, String account) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setAccount(account);
        user.setRealName(account);
        user.setStatus(1);
        return user;
    }

    private static SysImpersonationSession activeSession(Long id, String tokenValueHash) {
        return SysImpersonationSession.builder()
            .id(id).tokenValueHash(tokenValueHash).actorUserId(ACTOR_USER_ID)
            .targetUserId(TARGET_USER_ID).targetTenantId(TARGET_TENANT_ID)
            .status(ImpersonationStatus.ACTIVE.getCode()).build();
    }

    private static void beginTransaction() {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();
    }

    private static void completeTransaction(int status) {
        for (TransactionSynchronization synchronization
            : List.copyOf(TransactionSynchronizationManager.getSynchronizations())) {
            synchronization.afterCompletion(status);
        }
    }
}
