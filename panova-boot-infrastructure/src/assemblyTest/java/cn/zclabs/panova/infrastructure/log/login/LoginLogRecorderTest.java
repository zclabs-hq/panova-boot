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

package cn.zclabs.panova.infrastructure.log.login;

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.infrastructure.log.LogDispatcher;
import cn.zclabs.panova.infrastructure.log.LogInstance;
import cn.zclabs.panova.plugins.log.storage.api.dto.LoginLogEventDTO;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogLoginAction;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

/**
 * 登录事件组装：认证类事件用本次认证的用户作操作人，吊销、到期等保留线程上下文中的发起人
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-03
 */
@ExtendWith(MockitoExtension.class)
class LoginLogRecorderTest {

    @Mock
    private LogDispatcher logDispatcher;

    /**
     * 被测登录事件记录器，验证登录结果写入
     */
    private LoginLogRecorder recorder;

    @BeforeEach
    void setUp() {
        recorder = new LoginLogRecorder(logDispatcher);
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void loginSucceededReplacesActorAndKeepsBaseContext() {
        Instant expiredAt = Instant.parse("2026-09-11T14:30:00Z");
        recorder.loginSucceeded(session(10L, 7L, "alice", 9L), expiredAt);

        LoginLogEventDTO event = dispatched();
        assertEquals(LogLoginAction.LOGIN, event.action());
        assertEquals(LogResult.SUCCESS, event.result());
        assertEquals(7L, event.header().actorId());
        assertEquals("alice", event.header().actorName());
        assertEquals(9L, event.header().tenantId());
        assertEquals(LogInstance.ID, event.context().get("instance_id"));
        assertEquals(expiredAt.toString(), event.context().get("session_expired_at"));
    }

    @Test
    void tokenReuseDetectedKeepsContextActorAndSubjectUser() {
        signInAsAdmin();
        recorder.tokenReuseDetected(7L, "alice", 3);

        LoginLogEventDTO event = dispatched();
        assertEquals(LogLoginAction.TOKEN_REUSE, event.action());
        assertEquals(LogResult.REJECTED, event.result());
        assertEquals(7L, event.userId());
        assertEquals("alice", event.account());
        assertEquals(99L, event.header().actorId());
        assertEquals("admin", event.header().actorName());
        assertEquals(3, event.context().get("revoked_session_count"));
    }

    @Test
    void tokenReuseDetectedDoesNotInventActorWhenContextEmpty() {
        recorder.tokenReuseDetected(7L, "alice", 1);

        LoginLogEventDTO event = dispatched();
        assertEquals(7L, event.userId());
        assertNull(event.header().actorId());
        assertNull(event.header().actorName());
    }

    @Test
    void revokedKeepsContextActorAndSubjectUser() {
        signInAsAdmin();
        recorder.revoked(session(10L, 42L, "bob", 9L), "KICKED");

        LoginLogEventDTO event = dispatched();
        assertEquals(LogLoginAction.REVOKE, event.action());
        assertEquals(42L, event.userId());
        assertEquals("bob", event.account());
        assertEquals(10L, event.sessionId());
        assertEquals(99L, event.header().actorId());
        assertEquals("admin", event.header().actorName());
        assertEquals(9L, event.header().tenantId());
        assertEquals("KICKED", event.context().get("revoke_reason"));
    }

    @Test
    void replacedKeepsExtraReplacementContext() {
        recorder.replaced(session(10L, 42L, "bob", 9L), "REPLACED", 42L,
            Map.of("replaced_by_session_id", "888", "replaced_session_client_ip", "1.2.3.4"));

        LoginLogEventDTO event = dispatched();
        assertEquals("REPLACED", event.context().get("revoke_reason"));
        assertEquals("888", event.context().get("replaced_by_session_id"));
        assertEquals("1.2.3.4", event.context().get("replaced_session_client_ip"));
        assertEquals(LogInstance.ID, event.context().get("instance_id"));
    }

    @Test
    void replacedDuringLoginUsesNewLoginUserAsActor() {
        recorder.replaced(session(10L, 42L, null, 9L), "REPLACED", 43L, Map.of());

        LoginLogEventDTO event = dispatched();
        assertEquals(42L, event.userId());
        assertEquals(43L, event.header().actorId());
        assertNull(event.header().actorName());
        assertEquals(9L, event.header().tenantId());
    }

    @Test
    void loginSucceededSwallowsRecorderFailure() {
        doThrow(new RuntimeException("write failed")).when(logDispatcher).dispatchLogin(any());
        assertDoesNotThrow(() -> recorder.loginSucceeded(session(10L, 7L, "alice", 9L), Instant.now()));
    }

    @Test
    void expiredWritesSessionFieldsOnceAndKeepsContextActor() {
        signInAsAdmin();
        Instant expiredAt = Instant.parse("2026-09-11T02:00:00Z");
        recorder.expired(session(10L, 7L, "alice", 9L), expiredAt);

        LoginLogEventDTO event = dispatched();
        assertEquals(LogLoginAction.EXPIRE, event.action());
        assertEquals(LogResult.SUCCESS, event.result());
        assertEquals(7L, event.userId());
        assertEquals(99L, event.header().actorId());
        assertEquals("admin", event.header().actorName());
        assertEquals(9L, event.header().tenantId());
        // 会话 ID 和登录端已有对应列，context 不再重复保存
        assertEquals(10L, event.sessionId());
        assertEquals("WEB", event.loginDevice());
        assertFalse(event.context().containsKey("session_id"));
        assertFalse(event.context().containsKey("login_device"));
        assertEquals(expiredAt.toString(), event.context().get("expired_at"));
    }

    /**
     * 构造 WEB 端的登录日志会话
     *
     * @param sessionId 会话 ID
     * @param userId    用户 ID
     * @param account   账号，可为空
     * @param tenantId  租户 ID
     * @return {@link LoginLogRecorder.Session} 登录日志会话
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static LoginLogRecorder.Session session(Long sessionId, Long userId, String account, Long tenantId) {
        return new LoginLogRecorder.Session(sessionId, userId, account, tenantId, "WEB");
    }

    /**
     * 取分发器收到的唯一一条登录日志
     *
     * @return {@link LoginLogEventDTO} 登录日志
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private LoginLogEventDTO dispatched() {
        ArgumentCaptor<LoginLogEventDTO> captor = ArgumentCaptor.forClass(LoginLogEventDTO.class);
        verify(logDispatcher).dispatchLogin(captor.capture());
        return captor.getValue();
    }

    /**
     * 模拟管理员已登录的请求，线程上下文中的发起人为 admin
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static void signInAsAdmin() {
        WorkspaceTestSupport.bindUser(new UserContext(99L, "admin", "admin", null, null, List.of(), List.of(), List.of(),
            null, null, List.of(), null, null, List.of(), List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null));
        WorkspaceTestSupport.enter(1L);
    }
}
