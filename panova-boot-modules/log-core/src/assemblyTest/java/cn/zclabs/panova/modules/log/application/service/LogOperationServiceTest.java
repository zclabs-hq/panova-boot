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

package cn.zclabs.panova.modules.log.application.service;

import cn.zclabs.panova.modules.log.application.guard.LogQueryGuard;
import cn.zclabs.panova.modules.log.controller.vo.operation.LogOperationDetailVO;
import cn.zclabs.panova.modules.log.domain.model.LogQueryScope;
import cn.zclabs.panova.modules.log.domain.repository.LogOperationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 租户工作区的操作日志详情不返回平台排查字段，代入成员由单独字段返回
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
@ExtendWith(MockitoExtension.class)
class LogOperationServiceTest {

    /**
     * 代入时写入的操作日志 context
     */
    private static final String CONTEXT = """
        {"instance_id":"host:1","effective_user_id":7,"effective_user_name":"张三","impersonation_session_id":8}""";

    @Mock
    private LogOperationRepository logOperationRepository;

    @Mock
    private LogQueryGuard logQueryGuard;

    @InjectMocks
    private LogOperationService logOperationService;

    @Test
    void tenantDetailHidesPlatformContext() {
        when(logQueryGuard.currentScope()).thenReturn(LogQueryScope.tenant(9L));
        when(logOperationRepository.findOperationDetailVO(any(), any())).thenReturn(Optional.of(detail()));

        LogOperationDetailVO vo = logOperationService.getDetail(UUID.randomUUID());

        assertEquals("{}", vo.getContext());
        assertEquals("张三", vo.getEffectiveUserName());
    }

    @Test
    void platformDetailKeepsContext() {
        when(logQueryGuard.currentScope()).thenReturn(LogQueryScope.platform());
        when(logOperationRepository.findOperationDetailVO(any(), any())).thenReturn(Optional.of(detail()));

        assertEquals(CONTEXT, logOperationService.getDetail(UUID.randomUUID()).getContext());
    }

    /**
     * 构造仓储返回的详情，代入成员已由装配器取出
     *
     * @return {@link LogOperationDetailVO} 操作日志详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private static LogOperationDetailVO detail() {
        return LogOperationDetailVO.builder().effectiveUserName("张三").context(CONTEXT).build();
    }
}
