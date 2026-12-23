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

import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.modules.log.application.dto.login.LogLoginQueryDTO;
import cn.zclabs.panova.modules.log.application.guard.LogQueryGuard;
import cn.zclabs.panova.modules.log.controller.vo.login.LogLoginVO;
import cn.zclabs.panova.modules.log.domain.model.LogQueryScope;
import cn.zclabs.panova.modules.log.domain.repository.LogLoginRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 租户工作区的登录日志不返回代入会话 ID 和平台排查字段，平台后台原样返回
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-03
 */
@ExtendWith(MockitoExtension.class)
class LogLoginServiceTest {

    /**
     * 代入开始记录的 context
     */
    private static final String CONTEXT = """
        {"instance_id":"host:1","impersonation_session_id":8,"impersonation_expired_at":"2026-10-31T04:00:00Z"}""";

    @Mock
    private LogLoginRepository logLoginRepository;

    @Mock
    private LogQueryGuard logQueryGuard;

    @InjectMocks
    private LogLoginService logLoginService;

    @Test
    void tenantPageHidesImpersonationSessionAndPlatformContext() {
        when(logQueryGuard.currentScope()).thenReturn(LogQueryScope.tenant(9L));
        when(logLoginRepository.findPageLoginVO(any(), any())).thenReturn(RPage.of(1, 20, 1, List.of(started())));

        LogLoginVO vo = logLoginService.page(new LogLoginQueryDTO()).data().getFirst();

        assertNull(vo.getImpersonationSessionId());
        assertEquals("{}", vo.getContext());
    }

    @Test
    void platformPageKeepsImpersonationSessionAndContext() {
        when(logQueryGuard.currentScope()).thenReturn(LogQueryScope.platform());
        when(logLoginRepository.findPageLoginVO(any(), any())).thenReturn(RPage.of(1, 20, 1, List.of(started())));

        LogLoginVO vo = logLoginService.page(new LogLoginQueryDTO()).data().getFirst();

        assertEquals(8L, vo.getImpersonationSessionId());
        assertEquals(CONTEXT, vo.getContext());
    }

    /**
     * 构造一条代入开始的登录日志
     *
     * @return {@link LogLoginVO} 登录日志
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static LogLoginVO started() {
        return LogLoginVO.builder().impersonationSessionId(8L).context(CONTEXT).build();
    }
}
