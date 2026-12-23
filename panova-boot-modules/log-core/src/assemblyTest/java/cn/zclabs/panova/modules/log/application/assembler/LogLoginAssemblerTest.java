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

package cn.zclabs.panova.modules.log.application.assembler;

import cn.zclabs.panova.modules.log.controller.vo.login.LogLoginVO;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogLoginDTO;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 登录日志中用户要看的 context 字段作为单独字段返回
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-03
 */
class LogLoginAssemblerTest {

    /** 存储记录转接口响应 */
    private final LogLoginAssembler logins = Mappers.getMapper(LogLoginAssembler.class);

    @Test
    void replacedSessionFieldsComeFromContext() {
        LogLoginVO vo = logins.toVO(record("REVOKE", """
            {"instance_id":"host:1","revoke_reason":"REPLACED","replaced_by_session_id":"77",
            "replaced_session_client_ip":"10.0.0.8","replaced_session_created_at":"2026-10-30T01:00:00Z"}"""));

        assertThat(vo.getRevokeReason()).isEqualTo("REPLACED");
        assertThat(vo.getReplacedBySessionId()).isEqualTo("77");
        assertThat(vo.getReplacedSessionClientIp()).isEqualTo("10.0.0.8");
        assertThat(vo.getReplacedSessionCreatedAt()).isEqualTo(Instant.parse("2026-10-30T01:00:00Z"));
        assertThat(vo.getSessionExpiredAt()).isNull();
    }

    @Test
    void sessionAndImpersonationFieldsComeFromContext() {
        assertThat(logins.toVO(record("EXPIRE", "{\"expired_at\":\"2026-10-31T02:00:00Z\"}")).getSessionExpiredAt())
            .isEqualTo(Instant.parse("2026-10-31T02:00:00Z"));
        assertThat(logins.toVO(record("TOKEN_REUSE", "{\"revoked_session_count\":2}")).getRevokedSessionCount())
            .isEqualTo(2);

        LogLoginVO ended = logins.toVO(record("IMPERSONATE_END", """
            {"effective_user_id":7,"effective_user_name":"张三","impersonation_session_id":8,"end_status":3,
            "impersonation_expired_at":"2026-10-31T04:00:00Z"}"""));
        assertThat(ended.getEffectiveUserName()).isEqualTo("张三");
        assertThat(ended.getImpersonationEndStatus()).isEqualTo(3);
        assertThat(ended.getImpersonationExpiredAt()).isEqualTo(Instant.parse("2026-10-31T04:00:00Z"));
        assertThat(ended.getImpersonationSessionId()).isEqualTo(8L);
    }

    /**
     * 构造登录日志存储记录
     *
     * @param action  登录事件
     * @param context context 原文
     * @return {@link LogLoginDTO} 存储记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static LogLoginDTO record(String action, String context) {
        Instant now = Instant.parse("2026-10-31T01:00:00Z");
        return new LogLoginDTO(UUID.randomUUID(), now, now, "trace", 9L, 42L, "平台管理员", "WEB", "10.0.0.1",
            null, 5L, 7L, "zhangsan", action, "SUCCESS", null, null, "WEB", 8L, context);
    }
}
