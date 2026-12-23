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

package cn.zclabs.panova.plugins.log.storage.api.event;

import cn.zclabs.panova.common.context.OriginContext;
import cn.zclabs.panova.common.context.ThreadContext;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.enums.LogSource;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogHeaderDTO;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

/**
 * 日志头从线程上下文取操作人、租户和来源，代入时记真实操作人，公共 context 补上生效身份
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
class LogHeaderTest {

    /**
     * 日志发生时间
     */
    private static final Instant OCCURRED_AT = Instant.parse("2026-10-31T02:00:00Z");

    @Test
    void emptyContextIsRecordedAsSystemWithoutActorOrTenant() {
        LogHeaderDTO header = LogHeaderDTO.capture(new ThreadContext(null, null, null, null, null), OCCURRED_AT, null);

        assertThat(header.source()).isEqualTo(LogSource.SYSTEM);
        assertThat(header.actorId()).isNull();
        assertThat(header.actorName()).isNull();
        assertThat(header.tenantId()).isNull();
        assertThat(header.id()).isNotNull();
        assertThat(header.occurredAt()).isEqualTo(OCCURRED_AT);
    }

    @Test
    void tenantUserIsTheActorAndPlatformIdentityHasNoTenant() {
        ThreadContext tenant = new ThreadContext("trace-1",
            user(1L, "张三").withSession(UserContext.Session.workspace(9L)), null, OriginContext.web(), null);

        LogHeaderDTO header = LogHeaderDTO.capture(tenant, OCCURRED_AT, "1.1.1.1");

        assertThat(header.tenantId()).isEqualTo(9L);
        assertThat(header.actorId()).isEqualTo(1L);
        assertThat(header.actorName()).isEqualTo("张三");
        assertThat(header.source()).isEqualTo(LogSource.WEB);
        assertThat(header.traceId()).isEqualTo("trace-1");
        assertThat(header.clientIp()).isEqualTo("1.1.1.1");
        ThreadContext platform = new ThreadContext(null, user(1L, "张三").withSession(UserContext.Session.platform()), null, null,
            null);
        assertThat(LogHeaderDTO.capture(platform, OCCURRED_AT, null).tenantId()).isNull();
    }

    @Test
    void impersonationRecordsTheRealOperatorAndKeepsTheEffectiveUserInContext() {
        ThreadContext context = new ThreadContext("trace-1",
            user(1L, "被代入用户").withSession(UserContext.Session.workspace(9L)), null,
            OriginContext.web().withImpersonator(new OriginContext.Impersonator(8L, 42L, "平台管理员")), null);

        LogHeaderDTO header = LogHeaderDTO.capture(context, OCCURRED_AT, null);

        assertThat(header.actorId()).isEqualTo(42L);
        assertThat(header.actorName()).isEqualTo("平台管理员");
        assertThat(header.tenantId()).isEqualTo(9L);
        assertThat(LogHeaderDTO.commonContext(context, "host:1")).containsExactly(entry("instance_id", "host:1"),
            entry("effective_user_id", 1L), entry("effective_user_name", "被代入用户"),
            entry("impersonation_session_id", 8L));
    }

    @Test
    void jobContextAddsTheJobName() {
        ThreadContext context = new ThreadContext(null, null, null, OriginContext.job("nightly"), null);

        assertThat(LogHeaderDTO.capture(context, OCCURRED_AT, null).source()).isEqualTo(LogSource.JOB);
        assertThat(LogHeaderDTO.commonContext(context, "host:1"))
            .containsExactly(entry("instance_id", "host:1"), entry("job_name", "nightly"));
    }

    /**
     * 构造当前用户
     *
     * @param userId 用户 ID
     * @param realName 姓名
     * @return {@link UserContext} 用户上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private static UserContext user(Long userId, String realName) {
        return new UserContext(userId, "account", realName, null, null, List.of(), List.of(), List.of(), null, null,
            List.of(), null, null, List.of(), List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null);
    }
}
