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

package cn.zclabs.panova.modules.log.domain.policy;

import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.modules.log.domain.model.LogQueryScope;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 日志 context 的字段读取，以及租户工作区移除平台排查字段
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
class LogContextPolicyTest {

    /**
     * 代入时写入的数据变更 context，带数据库连接身份和实例标识
     */
    private static final String IMPERSONATED = """
        {"instance_id":"host:1","job_name":"nightly","effective_user_id":7,"effective_user_name":"张三",
        "impersonation_session_id":8,"from_tenant_id":3,"dbUser":"panova","dbSessionUser":"panova",
        "dbApplication":"panova-boot","order_no":"SO-1"}
        """;

    @Test
    void tenantScopeKeepsOnlyBusinessKeys() {
        assertEquals("{\"order_no\":\"SO-1\"}", LogContextPolicy.visibleContext(IMPERSONATED, LogQueryScope.tenant(9L)));
        assertEquals("{}", LogContextPolicy.visibleContext("{\"instance_id\":\"host:1\"}", LogQueryScope.tenant(9L)));
    }

    @Test
    void platformScopeReturnsTheOriginalText() {
        assertEquals(IMPERSONATED, LogContextPolicy.visibleContext(IMPERSONATED, LogQueryScope.platform()));
        assertEquals("not-json", LogContextPolicy.visibleContext("not-json", LogQueryScope.platform()));
    }

    /**
     * 租户工作区不返回无法解析的原文，免得把平台排查字段原样带出去
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Test
    void unparsableContextIsHiddenFromTenants() {
        assertNull(LogContextPolicy.visibleContext("not-json", LogQueryScope.tenant(9L)));
        assertNull(LogContextPolicy.visibleContext("[1,2]", LogQueryScope.tenant(9L)));
    }

    @ParameterizedTest
    @NullAndEmptySource
    void blankContextStaysBlank(String context) {
        assertEquals(context, LogContextPolicy.visibleContext(context, LogQueryScope.tenant(9L)));
        assertNull(LogContextPolicy.textOf(context, LogContextPolicy.EFFECTIVE_USER_NAME));
    }

    @Test
    void readsTypedFieldsAndIgnoresMalformedValues() {
        var context = JsonUtils.toStringMap("""
            {"effective_user_name":"张三","revoked_session_count":3,"impersonation_expired_at":"2026-10-31T02:00:00Z",
            "replaced_session_created_at":"昨天","end_status":""}
            """);

        assertEquals("张三", LogContextPolicy.textOf(context, LogContextPolicy.EFFECTIVE_USER_NAME));
        assertEquals("3", LogContextPolicy.textOf(context, LogContextPolicy.REVOKED_SESSION_COUNT));
        assertEquals(3, LogContextPolicy.integerOf(context, LogContextPolicy.REVOKED_SESSION_COUNT));
        assertNull(LogContextPolicy.integerOf(context, LogContextPolicy.EFFECTIVE_USER_NAME));
        assertEquals(Instant.parse("2026-10-31T02:00:00Z"),
            LogContextPolicy.instantOf(context, LogContextPolicy.IMPERSONATION_EXPIRED_AT));
        assertNull(LogContextPolicy.instantOf(context, LogContextPolicy.REPLACED_SESSION_CREATED_AT));
        assertNull(LogContextPolicy.textOf(context, LogContextPolicy.END_STATUS));
        assertNull(LogContextPolicy.textOf("not-json", LogContextPolicy.EFFECTIVE_USER_NAME));
    }

    /**
     * 登录和刷新记新会话的到期时间，过期记录记会话原本的到期时间，两者都返回为会话到期时间
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Test
    void sessionExpiryPrefersTheNewSessionThenTheExpiredOne() {
        assertEquals(Instant.parse("2026-11-07T02:00:00Z"), LogContextPolicy.sessionExpiredAtOf(
            JsonUtils.toStringMap("{\"session_expired_at\":\"2026-11-07T02:00:00Z\",\"expired_at\":\"2026-10-31T02:00:00Z\"}")));
        assertEquals(Instant.parse("2026-10-31T02:00:00Z"),
            LogContextPolicy.sessionExpiredAtOf(JsonUtils.toStringMap("{\"expired_at\":\"2026-10-31T02:00:00Z\"}")));
        assertNull(LogContextPolicy.sessionExpiredAtOf(JsonUtils.toStringMap("{}")));
    }
}
