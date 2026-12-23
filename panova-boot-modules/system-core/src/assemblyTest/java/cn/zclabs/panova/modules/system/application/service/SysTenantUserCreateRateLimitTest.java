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
import cn.zclabs.panova.modules.system.application.guard.TenantMemberGuard;
import cn.zclabs.panova.modules.system.controller.SysUserController;
import cn.zclabs.panova.modules.system.domain.entity.SysIdentity;
import cn.zclabs.panova.modules.system.domain.repository.SysIdentityRepository;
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
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 租户工作区创建成员按操作人与租户双重限流，超限时在开启事务和查重前返回 429
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
class SysTenantUserCreateRateLimitTest {

    /**
     * 合法的 64 位十六进制密码摘要夹具
     */
    private static final String PASSWORD_HASH = "a".repeat(64);

    /**
     * 执行限流脚本的 Redis 客户端
     */
    private final RedisClient redis = mock(RedisClient.class);

    /**
     * 用于校验限流拦截时不会查询登录身份
     */
    private final SysIdentityRepository identities = mock(SysIdentityRepository.class);

    /**
     * 用于校验限流拦截时不会写入用户
     */
    private final SysUserService users = mock(SysUserService.class);

    /**
     * 用于核对开启事务的时机
     */
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);

    /**
     * 超限请求不应写入异常记录
     */
    private final ExceptionLogRecorder exceptionLog = mock(ExceptionLogRecorder.class);

    /**
     * 为租户成员服务装配限流与事务切面
     */
    private AnnotationConfigApplicationContext context;

    /**
     * 通过实际 MVC 路由和异常处理器发送测试请求
     */
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        context = RateLimitTestSupport.startProxyContext(redis, transactions, SysTenantUserService.class, () ->
            new SysTenantUserService(mock(SysLoginSessionService.class), mock(SysRoleService.class),
                mock(SysTenantService.class), mock(SysTenantQuotaService.class), mock(SysUserRoleService.class),
                users, identities, mock(SysTenantUserRepository.class), mock(OperationLogRecorder.class),
                mock(TenantMemberGuard.class)));

        SysTenantUserService service = context.getBean(SysTenantUserService.class);
        var userController = new SysUserController(mock(SysIdentityBindingService.class),
            mock(SysTenantInvitationService.class), service, mock(SysUserPreferenceService.class), users);
        mvc = RateLimitTestSupport.buildMockMvc(exceptionLog, userController);
    }

    @AfterEach
    void tearDown() {
        RateLimitTestSupport.tearDown(context);
    }

    @Test
    void existingAccountAttemptConsumesBudgetAndSubsequentCallReturns429() throws Exception {
        var transaction = new SimpleTransactionStatus();
        when(transactions.getTransaction(any())).thenReturn(transaction);
        when(identities.findByTypeAndIdentifier(IdentityType.ACCOUNT, "existing_user"))
            .thenReturn(SysIdentity.builder().userId(99L).build());
        when(redis.incrementWithinLimits(anyList())).thenReturn(WindowLimit.Result.PASSED,
            new WindowLimit.Result(0, 59_000L));

        String payload = """
            {"account":"existing_user","password":"%s"}
            """.formatted(PASSWORD_HASH);

        mvc.perform(post("/sys/user").contentType(MediaType.APPLICATION_JSON).content(payload))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(ResultCode.ACCOUNT_EXISTS_INVITABLE.getCode()));
        clearInvocations(exceptionLog);

        mvc.perform(post("/sys/user").contentType(MediaType.APPLICATION_JSON).content(payload))
            .andExpect(status().isTooManyRequests())
            .andExpect(jsonPath("$.code").value(ResultCode.RATE_LIMIT_EXCEEDED.getCode()));

        List<WindowLimit> limits = List.of(
            new WindowLimit(RateLimitTestSupport.rateKey("tenant-member-create:actor:7"), 10, Duration.ofMinutes(1)),
            new WindowLimit(RateLimitTestSupport.rateKey("tenant-member-create:tenant:2"), 30, Duration.ofMinutes(1)));
        InOrder order = inOrder(redis, transactions, identities);
        order.verify(redis).incrementWithinLimits(limits);
        order.verify(transactions).getTransaction(any());
        order.verify(identities).findByTypeAndIdentifier(IdentityType.ACCOUNT, "existing_user");
        order.verify(transactions).rollback(transaction);
        order.verify(redis).incrementWithinLimits(limits);
        order.verifyNoMoreInteractions();
        verifyNoInteractions(users, exceptionLog);
    }

    @Test
    void tenantLimitBlocksMemberCreationBeforeTransactionAndLookup() throws Exception {
        when(redis.incrementWithinLimits(anyList())).thenReturn(new WindowLimit.Result(1, 30_000L));

        mvc.perform(post("/sys/user").contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"account":"probe_user","password":"%s"}
                """.formatted(PASSWORD_HASH)))
            .andExpect(status().isTooManyRequests())
            .andExpect(jsonPath("$.code").value(ResultCode.RATE_LIMIT_EXCEEDED.getCode()));

        verifyNoInteractions(transactions, identities, users, exceptionLog);
    }
}
