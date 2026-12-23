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
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.cache.WindowLimit;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.log.exception.ExceptionLogRecorder;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.controller.SysTenantInvitationController;
import cn.zclabs.panova.modules.system.controller.SysUserController;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantInvitationRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.Duration;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 两个发起邀请的入口共用操作者和租户的限额，超限时在读取目标账号前截断
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-08
 */
class SysTenantInvitationRateLimitTest {

    /** 执行限流脚本的 Redis 客户端 */
    private final RedisClient redis = mock(RedisClient.class);

    /** 按登录标识定位受邀账号的服务 */
    private final SysTenantUserService tenantUsers = mock(SysTenantUserService.class);

    /** 记录实际发出的邀请 */
    private final SysTenantInvitationRepository invitations = mock(SysTenantInvitationRepository.class);

    /** 邀请写入后登记的通知 */
    private final SysMessageService messages = mock(SysMessageService.class);

    /** 用于核对开启事务的时机 */
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);

    /** 超限请求不应写入异常记录 */
    private final ExceptionLogRecorder exceptionLog = mock(ExceptionLogRecorder.class);

    /** 为邀请服务装配限流与事务切面 */
    private AnnotationConfigApplicationContext context;

    /** 通过实际 MVC 路由和异常处理器发送测试请求 */
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        context = RateLimitTestSupport.startProxyContext(redis, transactions, SysTenantInvitationService.class, () ->
            new SysTenantInvitationService(invitations, mock(SysTenantUserRepository.class),
                mock(SysTenantService.class), tenantUsers,
                mock(SysUserRoleService.class), messages, mock(OperationLogRecorder.class)));

        SysTenantInvitationService service = context.getBean(SysTenantInvitationService.class);
        var invitationController = new SysTenantInvitationController(service);
        var userController = new SysUserController(mock(SysIdentityBindingService.class), service, tenantUsers,
            mock(SysUserPreferenceService.class), mock(SysUserService.class));
        mvc = RateLimitTestSupport.buildMockMvc(exceptionLog, invitationController, userController);
    }

    @AfterEach
    void tearDown() {
        RateLimitTestSupport.tearDown(context);
    }

    @Test
    void unmatchedEmailUsesTheSameBudgetAsAccountInvitations() throws Exception {
        var transaction = new SimpleTransactionStatus();
        when(transactions.getTransaction(any())).thenReturn(transaction);
        when(tenantUsers.getUserIdByInvitationIdentifier(IdentityType.EMAIL, "  INVITEE@EXAMPLE.INVALID  "))
            .thenReturn(null);
        when(redis.incrementWithinLimits(anyList())).thenReturn(WindowLimit.Result.PASSED,
            new WindowLimit.Result(0, 59_000L));

        mvc.perform(post("/sys/tenant-invitation").contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"identityType":"EMAIL","identifier":"  INVITEE@EXAMPLE.INVALID  "}
                """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(ResultCode.SUCCESS.getCode()));
        mvc.perform(post("/sys/user/join").contentType(MediaType.APPLICATION_JSON)
            .content("{\"account\":\"fixture_other\"}"))
            .andExpect(status().isTooManyRequests())
            .andExpect(jsonPath("$.code").value(ResultCode.RATE_LIMIT_EXCEEDED.getCode()));

        List<WindowLimit> limits = List.of(
            new WindowLimit(RateLimitTestSupport.rateKey("tenant-invitation:actor:7"), 10, Duration.ofMinutes(1)),
            new WindowLimit(RateLimitTestSupport.rateKey("tenant-invitation:tenant:2"), 60, Duration.ofMinutes(1)));
        InOrder order = inOrder(redis, transactions, tenantUsers);
        order.verify(redis).incrementWithinLimits(limits);
        order.verify(transactions).getTransaction(any());
        order.verify(tenantUsers).getUserIdByInvitationIdentifier(IdentityType.EMAIL, "  INVITEE@EXAMPLE.INVALID  ");
        order.verify(transactions).commit(transaction);
        order.verify(redis).incrementWithinLimits(limits);
        order.verifyNoMoreInteractions();
        verifyNoInteractions(invitations, messages, exceptionLog);
    }

    @Test
    void tenantLimitBlocksPhoneInvitationBeforeTransactionAndLookup() throws Exception {
        when(redis.incrementWithinLimits(anyList())).thenReturn(new WindowLimit.Result(1, 30_000L));

        mvc.perform(post("/sys/tenant-invitation").contentType(MediaType.APPLICATION_JSON)
            .content("{\"identityType\":\"PHONE\",\"identifier\":\"+12025550136\"}"))
            .andExpect(status().isTooManyRequests())
            .andExpect(jsonPath("$.code").value(ResultCode.RATE_LIMIT_EXCEEDED.getCode()));

        verifyNoInteractions(transactions, tenantUsers, invitations, messages, exceptionLog);
    }
}
