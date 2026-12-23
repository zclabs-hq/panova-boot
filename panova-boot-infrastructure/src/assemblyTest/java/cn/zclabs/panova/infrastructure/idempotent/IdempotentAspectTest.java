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

package cn.zclabs.panova.infrastructure.idempotent;

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import jakarta.servlet.http.HttpSession;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

import java.lang.reflect.Method;
import java.security.Principal;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link IdempotentAspect} 防重切面单元测试：并发双击仅放行一次、异常原子释放重试、请求头模式与过期后再次提交
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
class IdempotentAspectTest {

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void concurrentDoubleSubmitOnlyAllowsOneExecution() throws Throwable {
        Map<String, String> store = new ConcurrentHashMap<>();
        RedisClient redisClient = createInMemoryRedis(store);
        IdempotentAspect aspect = new IdempotentAspect(redisClient);
        AtomicInteger executions = new AtomicInteger(0);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Idempotent annotation = sampleAnnotation("submitOrder", Long.class);
        ProceedingJoinPoint firstJoinPoint = mockJoinPoint("submitOrder", new Object[]{88L}, () -> {
            executions.incrementAndGet();
            return "ok";
        });
        ProceedingJoinPoint secondJoinPoint = mockJoinPoint("submitOrder", new Object[]{88L}, () -> {
            executions.incrementAndGet();
            return "ok";
        });

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<String> first = pool.submit(() -> invokeConcurrent(aspect, firstJoinPoint, annotation, ready, start));
            Future<String> second = pool.submit(() -> invokeConcurrent(aspect, secondJoinPoint, annotation, ready, start));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            int succeeded = 0;
            int rejected = 0;
            for (Future<String> future : List.of(first, second)) {
                try {
                    assertThat(future.get(5, TimeUnit.SECONDS)).isEqualTo("ok");
                    succeeded++;
                } catch (Exception ex) {
                    assertThat(ex.getCause()).isInstanceOfSatisfying(BizException.class,
                        biz -> assertThat(biz.getCode()).isEqualTo(ResultCode.REPEAT_SUBMIT.getCode()));
                    rejected++;
                }
            }
            assertThat(succeeded).isEqualTo(1);
            assertThat(rejected).isEqualTo(1);
            assertThat(executions.get()).isEqualTo(1);
        }
    }

    @Test
    void exceptionReleasesKeyAtomicallyAndAllowsImmediateRetry() throws Throwable {
        Map<String, String> store = new ConcurrentHashMap<>();
        RedisClient redisClient = createInMemoryRedis(store);
        IdempotentAspect aspect = new IdempotentAspect(redisClient);
        bindUser(42L);

        ProceedingJoinPoint failingCall = mockJoinPoint("submitOrder", new Object[]{1001L}, () -> {
            throw new IllegalStateException("downstream failed");
        });
        Idempotent annotation = sampleAnnotation("submitOrder", Long.class);

        assertThatThrownBy(() -> aspect.around(failingCall, annotation))
            .isInstanceOf(IllegalStateException.class);
        assertThat(store).isEmpty();

        // 释放后立即可重试成功，未指定 prefix 时键为 panova:idempotent:{userId}:{scope}:{digest}
        ProceedingJoinPoint retryCall = mockJoinPoint("submitOrder", new Object[]{1001L}, () -> "created");
        assertThat(aspect.around(retryCall, annotation)).isEqualTo("created");
        assertThat(store).hasSize(1);
        assertThat(store.keySet().iterator().next()).matches("^panova:idempotent:42:platform:[0-9a-f]{64}$");
    }

    @Test
    void unlockOnExceptionFalseKeepsKeyAfterFailure() throws Throwable {
        RedisClient redisClient = mock(RedisClient.class);
        when(redisClient.setIfAbsent(anyString(), anyString(), eq(Duration.ofSeconds(5)))).thenReturn(Boolean.TRUE);
        IdempotentAspect aspect = new IdempotentAspect(redisClient);

        ProceedingJoinPoint failingCall = mockJoinPoint("lockedOnError", new Object[]{9L}, () -> {
            throw new IllegalArgumentException("bad input");
        });
        Idempotent annotation = sampleAnnotation("lockedOnError", Long.class);

        assertThatThrownBy(() -> aspect.around(failingCall, annotation))
            .isInstanceOf(IllegalArgumentException.class);
        verify(redisClient, never()).deleteIfValueEquals(anyString(), anyString());
    }

    @Test
    void tokenModeUsesHeaderAndAllowsAfterExpiry() throws Throwable {
        Map<String, String> store = new ConcurrentHashMap<>();
        RedisClient redisClient = createInMemoryRedis(store);
        IdempotentAspect aspect = new IdempotentAspect(redisClient);
        Idempotent annotation = sampleAnnotation("tokenSubmit", Long.class);

        bindHeader("req-uuid-1");
        ProceedingJoinPoint call1 = mockJoinPoint("tokenSubmit", new Object[]{1L}, () -> "first");
        assertThat(aspect.around(call1, annotation)).isEqualTo("first");

        // 相同请求头在窗口内被拒，匿名 HTTP 主体按客户端 IP 哈希分段隔离
        assertThat(store.keySet().iterator().next()).matches("^panova:idempotent:anon:[0-9a-f]{16}:[0-9a-f]{64}$");
        ProceedingJoinPoint duplicate = mockJoinPoint("tokenSubmit", new Object[]{2L}, () -> "dup");
        assertThatThrownBy(() -> aspect.around(duplicate, annotation))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getCode()).isEqualTo(ResultCode.REPEAT_SUBMIT.getCode()));

        // 不同请求头允许通过
        bindHeader("req-uuid-2");
        ProceedingJoinPoint differentHeader = mockJoinPoint("tokenSubmit", new Object[]{1L}, () -> "second");
        assertThat(aspect.around(differentHeader, annotation)).isEqualTo("second");

        // 模拟键超期自动过期后，同一请求头允许再次提交
        store.clear();
        bindHeader("req-uuid-1");
        ProceedingJoinPoint afterExpiry = mockJoinPoint("tokenSubmit", new Object[]{1L}, () -> "after-expiry");
        assertThat(aspect.around(afterExpiry, annotation)).isEqualTo("after-expiry");
    }

    @Test
    void customPrefixStaysWithinFixedRootNamespace() throws Throwable {
        Map<String, String> store = new ConcurrentHashMap<>();
        RedisClient redisClient = createInMemoryRedis(store);
        IdempotentAspect aspect = new IdempotentAspect(redisClient);
        bindUser(42L);

        Idempotent customPrefix = sampleAnnotation("customPrefixSubmit", Long.class);
        ProceedingJoinPoint call = mockJoinPoint("customPrefixSubmit", new Object[]{88L}, () -> "ok");
        assertThat(aspect.around(call, customPrefix)).isEqualTo("ok");
        assertThat(store).hasSize(1);
        assertThat(store.keySet().iterator().next())
            .matches("^panova:idempotent:sls:order:submit:42:platform:[0-9a-f]{64}$");

        // 带首尾冒号的自定义分段会被裁剪，不产生空段且始终位于 panova:idempotent: 下
        store.clear();
        Idempotent paddedPrefix = sampleAnnotation("paddedPrefixSubmit", Long.class);
        ProceedingJoinPoint paddedCall = mockJoinPoint("paddedPrefixSubmit", new Object[]{88L}, () -> "ok");
        assertThat(aspect.around(paddedCall, paddedPrefix)).isEqualTo("ok");
        assertThat(store).hasSize(1);
        assertThat(store.keySet().iterator().next())
            .matches("^panova:idempotent:sls:order:submit:42:platform:[0-9a-f]{64}$");
    }

    @Test
    void anonymousCallersAreIsolatedByClientIpAndFallbackWithoutRequest() throws Throwable {
        Map<String, String> store = new ConcurrentHashMap<>();
        RedisClient redisClient = createInMemoryRedis(store);
        IdempotentAspect aspect = new IdempotentAspect(redisClient);
        Idempotent annotation = sampleAnnotation("submitOrder", Long.class);

        // 不同客户端 IP 的匿名请求使用各自 IP 摘要键，彼此不互相误判重复提交
        bindAnonymousRequest("203.0.113.10");
        assertThat(aspect.around(mockJoinPoint("submitOrder", new Object[]{88L}, () -> "first"), annotation))
            .isEqualTo("first");

        bindAnonymousRequest("203.0.113.11");
        assertThat(aspect.around(mockJoinPoint("submitOrder", new Object[]{88L}, () -> "second"), annotation))
            .isEqualTo("second");
        assertThat(store).hasSize(2);
        assertThat(store.keySet()).allMatch(key -> key.matches("^panova:idempotent:anon:[0-9a-f]{16}:[0-9a-f]{64}$"));

        // 同一客户端 IP 携带相同参数再次请求仍被防重拦截
        assertThatThrownBy(() -> aspect.around(
            mockJoinPoint("submitOrder", new Object[]{88L}, () -> "dup"), annotation))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getCode()).isEqualTo(ResultCode.REPEAT_SUBMIT.getCode()));

        // 非 HTTP 上下文没有客户端 IP 时回退至 anon 占位分段
        store.clear();
        RequestContextHolder.resetRequestAttributes();
        assertThat(aspect.around(mockJoinPoint("submitOrder", new Object[]{88L}, () -> "non-http"), annotation))
            .isEqualTo("non-http");
        assertThat(store.keySet()).singleElement()
            .asString().matches("^panova:idempotent:anon:[0-9a-f]{64}$");
    }

    @Test
    void workspaceScopeIsolatesKeysAcrossPlatformAndTenants() throws Throwable {
        Map<String, String> store = new ConcurrentHashMap<>();
        RedisClient redisClient = createInMemoryRedis(store);
        IdempotentAspect aspect = new IdempotentAspect(redisClient);
        Idempotent annotation = sampleAnnotation("submitOrder", Long.class);

        bindUser(42L, UserContext.Session.platform());
        assertThat(aspect.around(mockJoinPoint("submitOrder", new Object[]{88L}, () -> "platform"), annotation))
            .isEqualTo("platform");

        bindUser(42L, UserContext.Session.workspace(101L));
        assertThat(aspect.around(mockJoinPoint("submitOrder", new Object[]{88L}, () -> "tenant-101"), annotation))
            .isEqualTo("tenant-101");

        bindUser(42L, UserContext.Session.workspace(102L));
        assertThat(aspect.around(mockJoinPoint("submitOrder", new Object[]{88L}, () -> "tenant-102"), annotation))
            .isEqualTo("tenant-102");

        assertThat(store).hasSize(3);
        assertThat(store.keySet()).anyMatch(key -> key.startsWith("panova:idempotent:42:platform:"));
        assertThat(store.keySet()).anyMatch(key -> key.startsWith("panova:idempotent:42:tenant:101:"));
        assertThat(store.keySet()).anyMatch(key -> key.startsWith("panova:idempotent:42:tenant:102:"));
    }

    @Test
    void overloadedMethodsWithSameNameDoNotCollide() throws Throwable {
        Map<String, String> store = new ConcurrentHashMap<>();
        RedisClient redisClient = createInMemoryRedis(store);
        IdempotentAspect aspect = new IdempotentAspect(redisClient);
        bindUser(42L);

        Idempotent longOverload = sampleAnnotation("overloadedSubmit", Long.class);
        Idempotent stringOverload = sampleAnnotation("overloadedSubmit", String.class);

        ProceedingJoinPoint longCall = mockJoinPoint("overloadedSubmit",
            new Class<?>[]{Long.class}, new Object[]{null}, () -> "long");
        ProceedingJoinPoint stringCall = mockJoinPoint("overloadedSubmit",
            new Class<?>[]{String.class}, new Object[]{null}, () -> "string");

        assertThat(aspect.around(longCall, longOverload)).isEqualTo("long");
        assertThat(aspect.around(stringCall, stringOverload)).isEqualTo("string");
        assertThat(store).hasSize(2);
    }

    @Test
    void sortedJsonMatchesDifferentMapOrdersAndAvoidsIdentityHashcodeFallbacks() throws Throwable {
        Map<String, String> store = new ConcurrentHashMap<>();
        RedisClient redisClient = createInMemoryRedis(store);
        IdempotentAspect aspect = new IdempotentAspect(redisClient);
        bindUser(42L);
        Idempotent mapAnnotation = sampleAnnotation("submitMap", Map.class);

        Map<String, Object> firstOrder = new LinkedHashMap<>();
        firstOrder.put("a", 1);
        firstOrder.put("b", Map.of("x", 10, "y", 20));
        Map<String, Object> reversedOrder = new LinkedHashMap<>();
        reversedOrder.put("b", Map.of("y", 20, "x", 10));
        reversedOrder.put("a", 1);

        assertThat(aspect.around(mockJoinPoint("submitMap", new Class<?>[]{Map.class},
            new Object[]{firstOrder}, () -> "ok"), mapAnnotation)).isEqualTo("ok");
        assertThatThrownBy(() -> aspect.around(mockJoinPoint("submitMap", new Class<?>[]{Map.class},
            new Object[]{reversedOrder}, () -> "dup"), mapAnnotation))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getCode()).isEqualTo(ResultCode.REPEAT_SUBMIT.getCode()));

        // 不可序列化参数不退化为带对象地址哈希的 Object#toString()，连续提交仍命中防重
        store.clear();
        Idempotent objectAnnotation = sampleAnnotation("submitObject", Object.class);
        assertThat(aspect.around(mockJoinPoint("submitObject", new Class<?>[]{Object.class},
            new Object[]{new UnserializablePayload()}, () -> "first"), objectAnnotation)).isEqualTo("first");
        assertThatThrownBy(() -> aspect.around(mockJoinPoint("submitObject", new Class<?>[]{Object.class},
            new Object[]{new UnserializablePayload()}, () -> "second"), objectAnnotation))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getCode()).isEqualTo(ResultCode.REPEAT_SUBMIT.getCode()));
    }

    @Test
    void skipsMultipartArrayHttpSessionAndPrincipalArguments() throws Throwable {
        Map<String, String> store = new ConcurrentHashMap<>();
        RedisClient redisClient = createInMemoryRedis(store);
        IdempotentAspect aspect = new IdempotentAspect(redisClient);
        bindUser(42L);

        Class<?>[] paramTypes = new Class<?>[]{
            Long.class, MultipartFile[].class, HttpSession.class, Principal.class
        };
        Idempotent annotation = sampleAnnotation("uploadWithSession", paramTypes);
        ProceedingJoinPoint firstCall = mockJoinPoint("uploadWithSession", paramTypes,
            new Object[]{88L, new MultipartFile[]{mock(MultipartFile.class)}, mock(HttpSession.class), mock(Principal.class)},
            () -> "uploaded");
        ProceedingJoinPoint secondCall = mockJoinPoint("uploadWithSession", paramTypes,
            new Object[]{88L, new MultipartFile[]{mock(MultipartFile.class)}, mock(HttpSession.class), mock(Principal.class)},
            () -> "dup");

        assertThat(aspect.around(firstCall, annotation)).isEqualTo("uploaded");
        assertThatThrownBy(() -> aspect.around(secondCall, annotation))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getCode()).isEqualTo(ResultCode.REPEAT_SUBMIT.getCode()));
    }

    private String invokeConcurrent(IdempotentAspect aspect, ProceedingJoinPoint joinPoint, Idempotent annotation,
                                    CountDownLatch ready, CountDownLatch start) throws Exception {
        bindUser(7L);
        try {
            ready.countDown();
            assertThat(start.await(5, TimeUnit.SECONDS)).isTrue();
            return (String) aspect.around(joinPoint, annotation);
        } catch (Exception ex) {
            throw ex;
        } catch (Throwable ex) {
            throw new IllegalStateException(ex);
        } finally {
            UserContextHolder.clear();
        }
    }

    private static RedisClient createInMemoryRedis(Map<String, String> store) {
        RedisClient redisClient = mock(RedisClient.class);
        when(redisClient.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenAnswer(invocation -> {
            String key = invocation.getArgument(0);
            String value = invocation.getArgument(1);
            return store.putIfAbsent(key, value) == null;
        });
        when(redisClient.deleteIfValueEquals(anyString(), anyString())).thenAnswer(invocation -> {
            String key = invocation.getArgument(0);
            String expected = invocation.getArgument(1);
            return store.remove(key, expected);
        });
        return redisClient;
    }

    private static ProceedingJoinPoint mockJoinPoint(String methodName, Object[] args, ThrowingSupplier action) throws Throwable {
        return mockJoinPoint(methodName, new Class<?>[]{Long.class}, args, action);
    }

    private static ProceedingJoinPoint mockJoinPoint(String methodName, Class<?>[] parameterTypes, Object[] args,
                                                     ThrowingSupplier action) throws Throwable {
        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        MethodSignature signature = mock(MethodSignature.class);
        when(joinPoint.getSignature()).thenReturn(signature);
        when(signature.getDeclaringTypeName()).thenReturn(IdempotentAspectTest.class.getName());
        when(signature.getName()).thenReturn(methodName);
        when(signature.getParameterTypes()).thenReturn(parameterTypes);
        when(joinPoint.getArgs()).thenReturn(args);
        when(joinPoint.proceed()).thenAnswer(_ -> action.get());
        return joinPoint;
    }

    private static Idempotent sampleAnnotation(String methodName, Class<?>... parameterTypes) throws NoSuchMethodException {
        Method method = IdempotentAspectTest.class.getDeclaredMethod(methodName, parameterTypes);
        return method.getAnnotation(Idempotent.class);
    }

    private static void bindUser(Long userId) {
        bindUser(userId, UserContext.Session.platform());
    }

    private static void bindUser(Long userId, UserContext.Session session) {
        UserContextHolder.set(UserContext.ofSystem().toBuilder()
            .userId(userId)
            .account("tester")
            .session(session)
            .build());
    }

    private static void bindHeader(String idempotencyKey) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(IdempotentAspect.HEADER_NAME, idempotencyKey);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    private static void bindAnonymousRequest(String remoteAddr) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(remoteAddr);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @Idempotent(timeoutSeconds = 5)
    @SuppressWarnings("unused")
    private String submitOrder(Long orderId) {
        return String.valueOf(orderId);
    }

    @Idempotent(timeoutSeconds = 5, unlockOnException = false)
    @SuppressWarnings("unused")
    private String lockedOnError(Long orderId) {
        return String.valueOf(orderId);
    }

    @Idempotent(timeoutSeconds = 5, mode = IdempotentMode.TOKEN)
    @SuppressWarnings("unused")
    private String tokenSubmit(Long orderId) {
        return String.valueOf(orderId);
    }

    @Idempotent(prefix = "sls:order:submit", timeoutSeconds = 5)
    @SuppressWarnings("unused")
    private String customPrefixSubmit(Long orderId) {
        return String.valueOf(orderId);
    }

    @Idempotent(prefix = ":sls:order:submit:", timeoutSeconds = 5)
    @SuppressWarnings("unused")
    private String paddedPrefixSubmit(Long orderId) {
        return String.valueOf(orderId);
    }

    @Idempotent(timeoutSeconds = 5)
    @SuppressWarnings("unused")
    private String overloadedSubmit(Long orderId) {
        return String.valueOf(orderId);
    }

    @Idempotent(timeoutSeconds = 5)
    @SuppressWarnings("unused")
    private String overloadedSubmit(String orderNo) {
        return orderNo;
    }

    @Idempotent(timeoutSeconds = 5)
    @SuppressWarnings("unused")
    private String submitMap(Map<String, Object> payload) {
        return String.valueOf(payload.size());
    }

    @Idempotent(timeoutSeconds = 5)
    @SuppressWarnings("unused")
    private String submitObject(Object payload) {
        return String.valueOf(payload);
    }

    @Idempotent(timeoutSeconds = 5)
    @SuppressWarnings("unused")
    private String uploadWithSession(Long orderId, MultipartFile[] files, HttpSession session, Principal principal) {
        return String.valueOf(orderId);
    }

    /**
     * 故意触发 Jackson 序列化异常的不可序列化参数夹具
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static final class UnserializablePayload {

        /**
         * 触发序列化异常
         *
         * @return {@link String} 不会正常返回
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-05
         */
        @SuppressWarnings("unused")
        public String getBroken() {
            throw new IllegalStateException("cannot serialize");
        }
    }

    /**
     * 可抛出异常的回调接口
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @FunctionalInterface
    private interface ThrowingSupplier {

        /**
         * 执行并返回结果
         *
         * @return {@link Object} 执行结果
         * @throws Throwable 执行异常
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-05
         */
        Object get() throws Throwable;
    }
}
