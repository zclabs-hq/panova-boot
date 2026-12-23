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

package cn.zclabs.panova.infrastructure.security.satoken;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.config.SaTokenConfig;
import cn.dev33.satoken.context.SaTokenContext;
import cn.dev33.satoken.context.SaTokenContextForThreadLocal;
import cn.dev33.satoken.context.SaTokenContextForThreadLocalStaff;
import cn.dev33.satoken.context.model.SaRequest;
import cn.dev33.satoken.context.model.SaResponse;
import cn.dev33.satoken.context.model.SaStorage;
import cn.dev33.satoken.context.model.SaTokenContextModelBox;
import cn.dev33.satoken.dao.SaTokenDao;
import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.listener.SaTokenEventCenter;
import cn.dev33.satoken.listener.SaTokenListener;
import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.session.SaTerminalInfo;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import cn.dev33.satoken.stp.parameter.SaLogoutParameter;
import cn.dev33.satoken.stp.parameter.enums.SaLogoutMode;
import cn.dev33.satoken.stp.StpLogic;
import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.infrastructure.web.mvc.RequestContextInterceptor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 用离线 DAO 验证 JWT Simple 在同一请求中复用令牌查询结果，以及令牌写入后的失效处理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
class RequestScopedJwtStpLogicTest {

    /** 测试前的框架上下文，测试结束后恢复 */
    private SaTokenContext previousContext;
    /** 测试前当前线程的 Sa-Token 模型 */
    private SaTokenContextModelBox previousModelBox;
    /** 测试前默认账号体系的逻辑 */
    private StpLogic previousLoginLogic;
    /** 测试前 other 账号体系的逻辑 */
    private StpLogic previousOtherLogic;

    @BeforeEach
    void bindFrameworkContext() {
        previousContext = SaManager.getSaTokenContext();
        previousModelBox = SaTokenContextForThreadLocalStaff.getModelBoxOrNull();
        previousLoginLogic = SaManager.stpLogicMap.get(StpUtil.TYPE);
        previousOtherLogic = SaManager.stpLogicMap.get("other");
        if (!(previousContext instanceof SaTokenContextForThreadLocal)) {
            SaManager.setSaTokenContext(new SaTokenContextForThreadLocal());
        }
        SaTokenContextForThreadLocalStaff.setModelBox(
            mock(SaRequest.class), mock(SaResponse.class), mock(SaStorage.class));
    }

    @AfterEach
    void clearRequest() {
        RequestScopedJwtStpLogic.clearRequestScope();
        RequestContextHolder.resetRequestAttributes();
        if (previousModelBox == null) {
            SaTokenContextForThreadLocalStaff.clearModelBox();
        } else {
            SaTokenContextForThreadLocalStaff.modelBoxThreadLocal.set(previousModelBox);
        }
        if (previousContext != SaManager.getSaTokenContext()) {
            SaManager.setSaTokenContext(previousContext);
        }
        restoreLogic(StpUtil.TYPE, previousLoginLogic);
        restoreLogic("other", previousOtherLogic);
    }

    /**
     * 恢复本例开始前的账号体系注册状态
     *
     * @param loginType 账号体系
     * @param logic 原有逻辑；原来没有注册时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private static void restoreLogic(String loginType, StpLogic logic) {
        if (logic == null) {
            SaManager.removeStpLogic(loginType);
        } else {
            SaManager.putStpLogic(logic);
        }
    }

    @Test
    void repeatedFrameworkReadsUseOneMappingGet() {
        TestLogic logic = new TestLogic();
        logic.put("token-a", "7");
        openRequest();

        assertEquals("7", logic.getLoginIdNotHandle("token-a"));
        assertEquals(7L, logic.getLoginIdAsLong());
        assertEquals("7", logic.getLoginIdDefaultNull());
        assertEquals("7", logic.getLoginIdByToken("token-a"));
        assertEquals(1, logic.mappingGets.get());
    }

    @Test
    void newRequestOtherTokenAndOtherLoginTypeReadAgain() {
        TestLogic logic = new TestLogic();
        logic.put("token-a", "7");
        logic.put("token-b", "8");
        openRequest();
        assertEquals("7", logic.getLoginIdNotHandle("token-a"));

        logic.token = "token-b";
        assertEquals("8", logic.getLoginIdNotHandle("token-b"));
        assertEquals(2, logic.mappingGets.get());

        TestLogic otherType = new TestLogic();
        otherType.setLoginType("other");
        otherType.put("token-b", "9");
        otherType.token = "token-b";
        assertEquals("9", otherType.getLoginIdNotHandle("token-b"));
        assertEquals("8", logic.getLoginIdNotHandle("token-b"));
        assertEquals(3, logic.mappingGets.get());

        RequestContextHolder.resetRequestAttributes();
        openRequest();
        assertEquals("8", logic.getLoginIdNotHandle("token-b"));
        assertEquals(4, logic.mappingGets.get());
    }

    @Test
    void noServletMissingAbnormalAndReadFailureNeverBecomeSnapshot() {
        TestLogic logic = new TestLogic();
        logic.put("token-a", "7");
        assertEquals("7", logic.getLoginIdNotHandle("token-a"));
        assertEquals("7", logic.getLoginIdNotHandle("token-a"));
        assertEquals(2, logic.mappingGets.get());

        openRequest();
        logic.remove("token-a");
        assertNull(logic.getLoginIdNotHandle("token-a"));
        assertNull(logic.getLoginIdNotHandle("token-a"));
        assertEquals(4, logic.mappingGets.get());

        for (String marker : List.of(NotLoginException.TOKEN_TIMEOUT,
            NotLoginException.KICK_OUT, NotLoginException.BE_REPLACED)) {
            logic.put("token-a", marker);
            assertThrows(NotLoginException.class, logic::getLoginId);
            assertThrows(NotLoginException.class, logic::getLoginId);
        }
        assertEquals(10, logic.mappingGets.get());

        logic.put("token-a", "7");
        logic.failRead = true;
        assertThrows(IllegalStateException.class, () -> logic.getLoginIdNotHandle("token-a"));
        logic.failRead = false;
        assertEquals("7", logic.getLoginIdNotHandle("token-a"));
        assertEquals(12, logic.mappingGets.get());
    }

    @Test
    void frozenTokenStillUsesFrameworkFreezeCheck() {
        TestLogic logic = new TestLogic();
        logic.put("token-a", "7");
        openRequest();
        assertEquals("7", logic.getLoginIdDefaultNull());
        logic.frozen = true;
        assertNull(logic.getLoginIdDefaultNull());
        assertEquals(1, logic.mappingGets.get());
    }

    @Test
    void mappingWritesAndTheirFailuresInvalidateSnapshot() {
        TestLogic logic = new TestLogic();
        logic.put("token-a", "7");
        openRequest();
        assertEquals("7", logic.getLoginIdNotHandle("token-a"));

        logic.saveTokenToIdMapping("token-a", "8", 60);
        assertEquals("8", logic.getLoginIdNotHandle("token-a"));
        logic.updateTokenToIdMapping("token-a", NotLoginException.KICK_OUT);
        assertThrows(NotLoginException.class, logic::getLoginId);
        logic.deleteTokenToIdMapping("token-a");
        assertNull(logic.getLoginIdNotHandle("token-a"));
        assertEquals(4, logic.mappingGets.get());

        logic.put("token-a", "7");
        assertEquals("7", logic.getLoginIdNotHandle("token-a"));
        logic.failWrite = true;
        assertThrows(IllegalStateException.class, () -> logic.updateTokenToIdMapping("token-a", "8"));
        logic.failWrite = false;
        assertEquals("7", logic.getLoginIdNotHandle("token-a"));
        assertEquals(6, logic.mappingGets.get());
    }

    @Test
    void renewalSuccessAndFailureBothRequireFreshMappingGet() {
        TestLogic logic = new TestLogic();
        logic.put("token-a", "7");
        SaSession session = mock(SaSession.class);
        when(session.getTerminal("token-a")).thenReturn(mock(SaTerminalInfo.class));
        logic.session = session;
        openRequest();
        assertEquals("7", logic.getLoginIdNotHandle("token-a"));

        logic.renewTimeout("token-a", 120);
        int afterRenew = logic.mappingGets.get();
        assertEquals("7", logic.getLoginIdNotHandle("token-a"));
        assertEquals(afterRenew + 1, logic.mappingGets.get());

        logic.sessionFailure = new IllegalStateException("session failed");
        assertThrows(IllegalStateException.class, () -> logic.renewTimeout("token-a", 120));
        logic.sessionFailure = null;
        int afterFailure = logic.mappingGets.get();
        assertEquals("7", logic.getLoginIdNotHandle("token-a"));
        assertEquals(afterFailure + 1, logic.mappingGets.get());
    }

    @Test
    void renewalEventReadsActualMappingWhileWriteIsInProgress() {
        TestLogic logic = new TestLogic();
        logic.put("token-a", "7");
        SaSession session = mock(SaSession.class);
        when(session.getTerminal("token-a")).thenReturn(mock(SaTerminalInfo.class));
        logic.session = session;
        // 1. 先缓存用户 ID 7，再让离线 DAO 在续期 timeout=0 时删掉该令牌映射
        logic.expireOnRenew = true;
        openRequest();
        assertEquals("7", logic.getLoginIdNotHandle("token-a"));
        AtomicReference<String> valueSeenByEvent = new AtomicReference<>("not-called");
        SaTokenListener listener = mock(SaTokenListener.class);
        // 2. Sa-Token 续期完成写入后会同步通知监听器，监听器立即读取同一个令牌
        doAnswer(call -> {
            valueSeenByEvent.set(logic.getLoginIdNotHandle("token-a"));
            return null;
        }).when(listener).doRenewTimeout(anyString(), any(), anyString(), anyLong());
        SaTokenEventCenter.registerListener(listener);
        try {
            logic.renewTimeout("token-a", 0);
        } finally {
            SaTokenEventCenter.removeListener(listener);
        }

        // 3. 令牌记录已过期，同步事件和续期返回后都不能再读到用户 ID 7
        assertNull(valueSeenByEvent.get());
        assertNull(logic.getLoginIdNotHandle("token-a"));
    }

    @Test
    void tokenSwitchAndSwitchBackCannotReuseFirstMapping() {
        TestLogic logic = new TestLogic();
        logic.put("token-a", "7");
        openRequest();
        assertEquals("7", logic.getLoginIdNotHandle("token-a"));
        logic.setTokenValueToStorage("token-b");
        logic.token = "token-b";
        logic.setTokenValue("token-a", new SaLoginParameter().setIsWriteHeader(false));
        logic.token = "token-a";
        assertEquals("7", logic.getLoginIdNotHandle("token-a"));
        assertEquals(2, logic.mappingGets.get());
    }

    @Test
    void accountKickoutAndFailedAccountLookupInvalidateSnapshot() {
        TestLogic logic = new TestLogic();
        logic.put("token-a", "7");
        openRequest();
        assertEquals("7", logic.getLoginIdNotHandle("token-a"));
        logic.sessionFailure = new IllegalStateException("session lookup failed");
        assertThrows(IllegalStateException.class,
            () -> logic._logout("7", new SaLogoutParameter().setMode(SaLogoutMode.KICKOUT)));
        logic.sessionFailure = null;
        assertEquals("7", logic.getLoginIdNotHandle("token-a"));

        SaSession session = mock(SaSession.class);
        SaTerminalInfo terminal = mock(SaTerminalInfo.class);
        when(terminal.getTokenValue()).thenReturn("token-a");
        when(session.getLoginId()).thenReturn("7");
        when(session.terminalListCopy()).thenReturn(List.of(terminal));
        logic.session = session;
        logic._logout("7", new SaLogoutParameter().setMode(SaLogoutMode.KICKOUT));
        assertEquals(NotLoginException.KICK_OUT, logic.getLoginIdNotHandle("token-a"));
        assertEquals(3, logic.mappingGets.get());
    }

    @Test
    void tokenLogoutKickoutAndReplacementInvalidateSnapshot() {
        TestLogic logic = new TestLogic();
        logic.put("token-a", "7");
        openRequest();
        assertEquals("7", logic.getLoginIdNotHandle("token-a"));

        logic.logoutByTokenValue("token-a");
        int afterLogout = logic.mappingGets.get();
        assertNull(logic.getLoginIdNotHandle("token-a"));
        assertEquals(afterLogout + 1, logic.mappingGets.get());
        logic.put("token-a", "7");
        assertEquals("7", logic.getLoginIdNotHandle("token-a"));

        logic.kickoutByTokenValue("token-a");
        int afterKickout = logic.mappingGets.get();
        assertEquals(NotLoginException.KICK_OUT, logic.getLoginIdNotHandle("token-a"));
        assertEquals(afterKickout + 1, logic.mappingGets.get());
        logic.put("token-a", "7");
        assertEquals("7", logic.getLoginIdNotHandle("token-a"));

        logic.replacedByTokenValue("token-a");
        int afterReplacement = logic.mappingGets.get();
        assertEquals(NotLoginException.BE_REPLACED, logic.getLoginIdNotHandle("token-a"));
        assertEquals(afterReplacement + 1, logic.mappingGets.get());
    }

    @Test
    void failedSaveDeleteAndTokenStorageWriteDoNotKeepOldSnapshot() {
        TestLogic logic = new TestLogic();
        logic.put("token-a", "7");
        openRequest();
        assertEquals("7", logic.getLoginIdNotHandle("token-a"));

        logic.failSave = true;
        assertThrows(IllegalStateException.class, () -> logic.saveTokenToIdMapping("token-a", "8", 60));
        logic.failSave = false;
        assertEquals("7", logic.getLoginIdNotHandle("token-a"));

        logic.failDelete = true;
        assertThrows(IllegalStateException.class, () -> logic.deleteTokenToIdMapping("token-a"));
        logic.failDelete = false;
        assertEquals("7", logic.getLoginIdNotHandle("token-a"));

        SaStorage failingStorage = mock(SaStorage.class);
        when(failingStorage.set(anyString(), any())).thenThrow(new IllegalStateException("storage failed"));
        SaTokenContextForThreadLocalStaff.setModelBox(
            mock(SaRequest.class), mock(SaResponse.class), failingStorage);
        assertThrows(IllegalStateException.class, () -> logic.setTokenValueToStorage("token-b"));
        assertEquals("7", logic.getLoginIdNotHandle("token-a"));
        assertEquals(4, logic.mappingGets.get());
    }

    @Test
    void oldGetReturningAfterCrossThreadWriteCannotReinstallSnapshot() throws Exception {
        TestLogic logic = new TestLogic();
        logic.put("token-a", "7");
        ServletRequestAttributes attributes = openRequest();
        CountDownLatch readCaptured = new CountDownLatch(1);
        CountDownLatch writeFinished = new CountDownLatch(1);
        logic.readCaptured = readCaptured;
        logic.releaseRead = writeFinished;
        // 1. 主请求线程的 GET 先读到用户 ID 7，但在返回前等待另一个线程写入
        AtomicReference<Throwable> workerFailure = new AtomicReference<>();
        Thread worker = new Thread(() -> {
            RequestContextHolder.setRequestAttributes(attributes);
            try {
                assertTrue(readCaptured.await(5, TimeUnit.SECONDS));
                // 2. 共享同一 Servlet 属性的线程将映射改为用户 ID 8
                logic.updateTokenToIdMapping("token-a", "8");
            } catch (Throwable ex) {
                workerFailure.set(ex);
            } finally {
                writeFinished.countDown();
                RequestContextHolder.resetRequestAttributes();
            }
        });
        worker.start();

        // 3. 刚才暂停的查询仍返回旧值 7，但不能把旧值放进请求缓存，下一次应读到 8
        assertEquals("7", logic.getLoginIdNotHandle("token-a"));
        worker.join(5000);
        assertNull(workerFailure.get());
        assertEquals("8", logic.getLoginIdNotHandle("token-a"));
        assertEquals(2, logic.mappingGets.get());
    }

    @Test
    void otherThreadCannotReadOwnersSnapshotAndLifecycleClearsIt() throws Exception {
        TestLogic logic = new TestLogic();
        logic.put("token-a", "7");
        MockHttpServletRequest request = new MockHttpServletRequest();
        ServletRequestAttributes attributes = bindRequest(request);
        RequestContextInterceptor interceptor = new RequestContextInterceptor();
        MockHttpServletResponse response = new MockHttpServletResponse();
        interceptor.preHandle(request, response, new Object());
        assertEquals("7", logic.getLoginIdNotHandle("token-a"));
        assertEquals("7", logic.getLoginIdNotHandle("token-a"));
        // 另一线程即使绑定同一请求属性，也不是创建记录的线程，必须自行查询
        AtomicReference<Throwable> workerFailure = new AtomicReference<>();
        Thread worker = new Thread(() -> {
            RequestContextHolder.setRequestAttributes(attributes);
            try {
                assertEquals("7", logic.getLoginIdNotHandle("token-a"));
            } catch (Throwable ex) {
                workerFailure.set(ex);
            } finally {
                RequestContextHolder.resetRequestAttributes();
            }
        });
        worker.start();
        worker.join(5000);
        assertNull(workerFailure.get());
        assertEquals(2, logic.mappingGets.get());

        // 异步交接清掉原记录；同一请求再次进入 MVC 后重新建立空记录
        interceptor.afterConcurrentHandlingStarted(request, response, new Object());
        assertEquals("7", logic.getLoginIdNotHandle("token-a"));
        interceptor.preHandle(request, response, new Object());
        assertEquals("7", logic.getLoginIdNotHandle("token-a"));
        interceptor.afterCompletion(request, response, new Object(), null);
        assertEquals("7", logic.getLoginIdNotHandle("token-a"));
        assertEquals(5, logic.mappingGets.get());
    }

    @Test
    void configurationInstallsRequestScopedJwtLogic() {
        assertInstanceOf(RequestScopedJwtStpLogic.class, new AuthTokenConfiguration().stpLogic());
    }

    /**
     * 绑定独立的 Servlet 请求，并为当前线程创建令牌查询记录
     *
     * @return {@link ServletRequestAttributes} 本次请求属性
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private static ServletRequestAttributes openRequest() {
        ServletRequestAttributes attributes = bindRequest(new MockHttpServletRequest());
        RequestScopedJwtStpLogic.beginRequestScope();
        return attributes;
    }

    /**
     * 只绑定请求属性，供生命周期测试交给 MVC 拦截器创建令牌查询记录
     *
     * @param request 测试 Servlet 请求
     * @return {@link ServletRequestAttributes} 绑定结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private static ServletRequestAttributes bindRequest(MockHttpServletRequest request) {
        ServletRequestAttributes attributes = new ServletRequestAttributes(request);
        RequestContextHolder.setRequestAttributes(attributes);
        return attributes;
    }

    /**
     * 将映射读写交给内存 DAO；构造时注册的 SaManager 逻辑由测试结束钩子还原
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private static final class TestLogic extends RequestScopedJwtStpLogic {

        /** 离线 DAO 替身 */
        private final SaTokenDao dao = mock(SaTokenDao.class);
        /** 令牌键与映射值 */
        private final Map<String, String> values = new ConcurrentHashMap<>();
        /** 映射 GET 次数 */
        private final AtomicInteger mappingGets = new AtomicInteger();
        /** Sa-Token 配置只属于此测试对象 */
        private final SaTokenConfig config = new SaTokenConfig().setIsReadCookie(false);
        /** 当前测试令牌 */
        private volatile String token = "token-a";
        /** 模拟冻结状态 */
        private boolean frozen;
        /** 模拟 DAO GET 异常 */
        private boolean failRead;
        /** 模拟映射更新异常 */
        private boolean failWrite;
        /** 模拟映射新增异常 */
        private boolean failSave;
        /** 模拟映射删除异常 */
        private boolean failDelete;
        /** 模拟超时续期使映射立即过期 */
        private boolean expireOnRenew;
        /** 续期或按账号撤销所需会话 */
        private SaSession session;
        /** 模拟读取账号会话异常 */
        private RuntimeException sessionFailure;
        /** 并发测试旧 GET 已捕获数据的信号 */
        private CountDownLatch readCaptured;
        /** 并发写入完成后释放旧 GET */
        private CountDownLatch releaseRead;
        /** 只阻塞并发测试中的第一条映射 GET */
        private final AtomicBoolean blockFirstRead = new AtomicBoolean(true);

        /**
         * 装配内存映射的 DAO 读写行为
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-03-01
         */
        private TestLogic() {
            when(dao.get(anyString())).thenAnswer(call -> {
                String key = call.getArgument(0);
                mappingGets.incrementAndGet();
                if (failRead) {
                    throw new IllegalStateException("dao read failed");
                }
                String value = values.get(key);
                if (readCaptured != null && blockFirstRead.compareAndSet(true, false)) {
                    readCaptured.countDown();
                    assertTrue(releaseRead.await(5, TimeUnit.SECONDS));
                }
                return value;
            });
            doAnswer(call -> {
                if (failSave) {
                    throw new IllegalStateException("dao save failed");
                }
                values.put(call.getArgument(0), call.getArgument(1));
                return null;
            }).when(dao).set(anyString(), anyString(), anyLong());
            doAnswer(call -> {
                if (failWrite) {
                    throw new IllegalStateException("dao write failed");
                }
                values.put(call.getArgument(0), call.getArgument(1));
                return null;
            }).when(dao).update(anyString(), anyString());
            doAnswer(call -> {
                if (failDelete) {
                    throw new IllegalStateException("dao delete failed");
                }
                values.remove(call.getArgument(0));
                return null;
            }).when(dao).delete(anyString());
            doAnswer(call -> {
                if (expireOnRenew && call.<Long>getArgument(1) == 0L) {
                    values.remove(call.getArgument(0));
                }
                return null;
            }).when(dao).updateTimeout(anyString(), anyLong());
        }

        /**
         * 保存一条测试令牌映射
         *
         * @param tokenValue 令牌
         * @param loginId 映射的用户 ID
         * @author payne.zhuang
         * @since 1.0.0 - 2026-03-01
         */
        private void put(String tokenValue, String loginId) {
            values.put(splicingKeyTokenValue(tokenValue), loginId);
        }

        /**
         * 删除一条测试令牌映射
         *
         * @param tokenValue 令牌
         * @author payne.zhuang
         * @since 1.0.0 - 2026-03-01
         */
        private void remove(String tokenValue) {
            values.remove(splicingKeyTokenValue(tokenValue));
        }

        @Override
        public SaTokenDao getSaTokenDao() {
            return dao;
        }

        @Override
        public SaTokenConfig getConfigOrGlobal() {
            return config;
        }

        @Override
        public String getTokenValue() {
            return token;
        }

        @Override
        public String getTokenValue(boolean noPrefixThrowException) {
            return token;
        }

        @Override
        public long getTokenActiveTimeoutByToken(String tokenValue) {
            return frozen ? SaTokenDao.NOT_VALUE_EXPIRE : SaTokenDao.NEVER_EXPIRE;
        }

        @Override
        public SaSession getSessionByLoginId(Object loginId, boolean isCreate, Long timeout) {
            if (sessionFailure != null) {
                throw sessionFailure;
            }
            return session;
        }
    }
}
