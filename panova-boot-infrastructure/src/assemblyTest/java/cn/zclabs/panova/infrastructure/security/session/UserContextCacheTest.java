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

package cn.zclabs.panova.infrastructure.security.session;

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import org.apache.commons.lang3.BooleanUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

/**
 * 用户上下文视图：版本、最长保留时间和按范围删除
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
class UserContextCacheTest {

    /**
     * 测试用户 ID
     */
    private static final Long USER_ID = 7L;

    /**
     * 测试租户 ID
     */
    private static final Long TENANT_ID = 8L;

    /**
     * 内存 Redis 替身
     */
    private RedisClient redis;

    /**
     * 字符串键，含结构版本
     */
    private Map<String, String> values;

    /**
     * Hash 字段，键为 {@code redisKey:field}
     */
    private Map<String, String> hashes;

    /**
     * 当前设置版本，测试中直接改写
     */
    private AtomicReference<String> settings;

    /**
     * 被测缓存
     */
    private UserContextCache cache;

    @BeforeEach
    void setUp() {
        redis = mock(RedisClient.class);
        values = new ConcurrentHashMap<>();
        hashes = new ConcurrentHashMap<>();
        settings = new AtomicReference<>("1");
        when(redis.get(anyString())).thenAnswer(call -> values.get(call.getArgument(0)));
        when(redis.getVersionPair(anyString(), anyString())).thenAnswer(call ->
            values.getOrDefault(call.getArgument(0), "0") + ":" + values.getOrDefault(call.getArgument(1), "0"));
        when(redis.increment(anyString())).thenAnswer(call -> {
            String key = call.getArgument(0);
            long next = Long.parseLong(values.getOrDefault(key, "0")) + 1;
            values.put(key, Long.toString(next));
            return next;
        });
        doAnswer(call -> {
            hashes.put(call.getArgument(0) + ":" + call.getArgument(1), JsonUtils.toJson(call.getArgument(2)));
            return null;
        }).when(redis).hashPutObject(anyString(), anyString(), any());
        when(redis.hashGetObject(anyString(), anyString(), any())).thenAnswer(call -> {
            String json = hashes.get(call.getArgument(0) + ":" + call.getArgument(1));
            return JsonUtils.fromJson(json, call.getArgument(2));
        });
        when(redis.hashGet(anyString(), anyString())).thenAnswer(call ->
            hashes.get(call.getArgument(0) + ":" + call.getArgument(1)));
        when(redis.hashGetPair(anyString(), anyString(), anyString())).thenAnswer(call -> {
            String key = call.getArgument(0);
            return Arrays.asList(hashes.get(key + ":" + call.getArgument(1)),
                hashes.get(key + ":" + call.getArgument(2)));
        });
        when(redis.hashExpireIfFieldsExist(anyString(), anyString(), anyString(), any())).thenAnswer(call -> {
            String key = call.getArgument(0);
            return hashes.containsKey(key + ":" + call.getArgument(1))
                && hashes.containsKey(key + ":" + call.getArgument(2));
        });
        when(redis.hashGetListOptional(anyString(), anyString(), eq(String.class))).thenAnswer(call -> {
            String json = hashes.get(call.getArgument(0) + ":" + call.getArgument(1));
            return json == null ? Optional.empty() : Optional.of(JsonUtils.fromJsonList(json, String.class));
        });
        when(redis.hashHasKey(anyString(), anyString())).thenAnswer(call ->
            hashes.containsKey(call.getArgument(0) + ":" + call.getArgument(1)));
        when(redis.hashPutPairIfUnchanged(anyString(), any(), any(), any()))
            .thenAnswer(call -> {
                String key = call.getArgument(0);
                RedisClient.HashFieldUpdate firstUpdate = call.getArgument(1);
                RedisClient.HashFieldUpdate secondUpdate = call.getArgument(2);
                String first = key + ":" + firstUpdate.field();
                String second = key + ":" + secondUpdate.field();
                if (!Objects.equals(hashes.get(first), firstUpdate.expected())
                    || !Objects.equals(hashes.get(second), secondUpdate.expected())) {
                    return false;
                }
                hashes.put(first, JsonUtils.toJson(firstUpdate.value()));
                hashes.put(second, JsonUtils.toJson(secondUpdate.value()));
                return true;
            });
        doAnswer(call -> {
            String key = call.getArgument(0);
            long removed = 0;
            for (int index = 1; index < call.getArguments().length; index++) {
                if (hashes.remove(key + ":" + call.getArgument(index)) != null) {
                    removed++;
                }
            }
            return removed;
        }).when(redis).hashDelete(anyString(), any(), any(), any());
        cache = new UserContextCache(redis, UserContextCacheTestSupport.settings(Duration.ofDays(30), _ -> settings.get()));
    }

    @Test
    void viewHitsUntilSettingsVersionChanges() {
        AtomicInteger loads = new AtomicInteger();
        assertEquals("menus", cache.loadAndSaveView(USER_ID, TENANT_ID, String.class, () -> {
            loads.incrementAndGet();
            return "menus";
        }, _ -> true));
        assertEquals("menus", cache.getView(USER_ID, TENANT_ID, String.class).orElseThrow());
        assertEquals(1, loads.get());

        settings.set("2");
        assertTrue(cache.getView(USER_ID, TENANT_ID, String.class).isEmpty());
    }

    @Test
    void viewMissesWhenStructureVersionChanges() {
        cache.loadAndSaveView(USER_ID, TENANT_ID, String.class, () -> "menus", _ -> true);
        cache.bumpStructureVersion();
        assertTrue(cache.getView(USER_ID, TENANT_ID, String.class).isEmpty());
    }

    @Test
    void workspaceChangesOnlyInvalidateTheTargetView() {
        cache.loadAndSaveView(USER_ID, null, String.class, () -> "platform", _ -> true);
        cache.loadAndSaveView(USER_ID, 10L, String.class, () -> "A", _ -> true);
        cache.loadAndSaveView(USER_ID, 20L, String.class, () -> "B", _ -> true);
        cache.bumpStructureVersion(10L);

        assertTrue(cache.getView(USER_ID, 10L, String.class).isEmpty());
        assertEquals("B", cache.getView(USER_ID, 20L, String.class).orElseThrow());
        assertEquals("platform", cache.getView(USER_ID, null, String.class).orElseThrow());
        cache.bumpStructureVersion(null);
        assertTrue(cache.getView(USER_ID, null, String.class).isEmpty());
        assertEquals("B", cache.getView(USER_ID, 20L, String.class).orElseThrow());
        cache.bumpStructureVersion();
        assertTrue(cache.getView(USER_ID, 20L, String.class).isEmpty());
    }

    @Test
    void viewMissesAfterMaxAge() {
        redis.hashPutObject("panova:auth:user:" + USER_ID, "view:t" + TENANT_ID,
            new UserContextCache.VersionedView("1", "0:0",
                Instant.now().minus(Duration.ofMinutes(11)).toEpochMilli(), JsonUtils.toJson("stale")));
        assertTrue(cache.getView(USER_ID, TENANT_ID, String.class).isEmpty());
    }

    @Test
    void evictScopeRemovesOnlyThatView() {
        cache.loadAndSaveView(USER_ID, null, String.class, () -> "platform", _ -> true);
        cache.loadAndSaveView(USER_ID, TENANT_ID, String.class, () -> "tenant", _ -> true);

        cache.evict(USER_ID, TENANT_ID);

        assertTrue(cache.getView(USER_ID, TENANT_ID, String.class).isEmpty());
        assertFalse(BooleanUtils.isTrue(redis.hashHasKey("panova:auth:user:" + USER_ID, "view:t" + TENANT_ID)));
        assertEquals("platform", cache.getView(USER_ID, null, String.class).orElseThrow());
    }

    @Test
    void oldFormatViewIsAMissAndIsOverwritten() {
        // 用无法解析的值模拟不能读取的旧缓存
        hashes.put("panova:auth:user:" + USER_ID + ":view:t" + TENANT_ID, "{not-json");

        assertTrue(cache.getView(USER_ID, TENANT_ID, String.class).isEmpty());
        assertEquals("fresh", cache.loadAndSaveView(USER_ID, TENANT_ID, String.class, () -> "fresh", _ -> true));
        assertEquals("fresh", cache.getView(USER_ID, TENANT_ID, String.class).orElseThrow());
    }

    @Test
    void contextMissesAfterSettingsVersionChanges() {
        UserContext context = new UserContext(USER_ID, "user", "用户", null, null,
            List.of(), List.of(), List.of(), null, null, List.of(), null, null, List.of(), List.of(),
            Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null);
        cache.loadAndSave(TENANT_ID, () -> context);
        assertEquals(context, cache.get(USER_ID, TENANT_ID).orElseThrow());
        settings.set("2");
        assertTrue(cache.get(USER_ID, TENANT_ID).isEmpty());
    }

    @Test
    void refreshPermissionFailureLeavesOldPermissionAndContextUntouched() {
        String key = "panova:auth:user:" + USER_ID;
        UserContext oldContext = context("old");
        hashes.put(key + ":ctx:t" + TENANT_ID,
            JsonUtils.toJson(new UserContextCache.VersionedContext("1", oldContext)));
        hashes.put(key + ":perm:t" + TENANT_ID, JsonUtils.toJson(List.of("old:permission")));
        settings.set("2");
        String oldContextJson = hashes.get(key + ":ctx:t" + TENANT_ID);
        String oldPermissionsJson = hashes.get(key + ":perm:t" + TENANT_ID);

        assertThrows(IllegalStateException.class, () -> cache.refreshOrRebuild(USER_ID, TENANT_ID,
            () -> context("new"), ignored -> {
                throw new IllegalStateException("menu unavailable");
            }));

        assertEquals(oldContextJson, hashes.get(key + ":ctx:t" + TENANT_ID));
        assertEquals(oldPermissionsJson, hashes.get(key + ":perm:t" + TENANT_ID));
        verify(redis).hashGetPair(key, "ctx:t" + TENANT_ID, "perm:t" + TENANT_ID);
    }

    @Test
    void refreshCompleteCacheWithEmptyPermissionsOnlyRenewsExistingHash() {
        String key = "panova:auth:user:" + USER_ID;
        hashes.put(key + ":ctx:t" + TENANT_ID,
            JsonUtils.toJson(new UserContextCache.VersionedContext("1", context("warm"))));
        hashes.put(key + ":perm:t" + TENANT_ID, "[]");
        when(redis.hashExpireIfFieldsExist(key, "ctx:t" + TENANT_ID, "perm:t" + TENANT_ID,
            Duration.ofDays(30))).thenReturn(true);

        UserContext result = cache.refreshOrRebuild(USER_ID, TENANT_ID,
            () -> {
                throw new AssertionError("warm cache must not load roles");
            }, ignored -> {
                throw new AssertionError("warm cache must not load permissions");
            });

        assertEquals("warm", result.roleCodes().getFirst());
        verify(redis).hashGetPair(key, "ctx:t" + TENANT_ID, "perm:t" + TENANT_ID);
        verify(redis).hashExpireIfFieldsExist(key, "ctx:t" + TENANT_ID, "perm:t" + TENANT_ID,
            Duration.ofDays(30));
    }

    @Test
    void refreshMissingEitherFieldRebuildsFromOneFieldPairRead() {
        for (boolean contextMissing : new boolean[]{true, false}) {
            String key = "panova:auth:user:" + USER_ID;
            hashes.clear();
            if (contextMissing) {
                hashes.put(key + ":perm:t" + TENANT_ID, "[]");
            } else {
                hashes.put(key + ":ctx:t" + TENANT_ID,
                    JsonUtils.toJson(new UserContextCache.VersionedContext("1", context("old"))));
            }
            AtomicInteger loads = new AtomicInteger();

            cache.refreshOrRebuild(USER_ID, TENANT_ID, () -> {
                loads.incrementAndGet();
                return context("fresh");
            }, ignored -> List.of());

            assertEquals(1, loads.get());
            assertEquals(List.of(), cache.getPermissions(USER_ID, TENANT_ID).orElseThrow());
            verify(redis, times(contextMissing ? 1 : 2)).hashGetPair(key, "ctx:t" + TENANT_ID, "perm:t" + TENANT_ID);
        }
    }

    @Test
    void refreshWrongUserContextRebuildsAndRenewFailureReadsFieldsAgain() {
        String key = "panova:auth:user:" + USER_ID;
        hashes.put(key + ":ctx:t" + TENANT_ID,
            JsonUtils.toJson(new UserContextCache.VersionedContext("1", new UserContext(8L, "other", "其他用户",
                null, null, List.of(), List.of("wrong"), List.of(), null, null, List.of(), null, null,
                List.of(), List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null))));
        hashes.put(key + ":perm:t" + TENANT_ID, "[]");
        cache.refreshOrRebuild(USER_ID, TENANT_ID, () -> context("correct"), ignored -> List.of());
        assertEquals("correct", cache.get(USER_ID, TENANT_ID).orElseThrow().roleCodes().getFirst());

        when(redis.hashExpireIfFieldsExist(key, "ctx:t" + TENANT_ID, "perm:t" + TENANT_ID,
            Duration.ofDays(30))).thenAnswer(call -> {
                hashes.remove(key + ":ctx:t" + TENANT_ID);
                hashes.remove(key + ":perm:t" + TENANT_ID);
                return false;
            });
        AtomicInteger loads = new AtomicInteger();
        cache.refreshOrRebuild(USER_ID, TENANT_ID, () -> {
            loads.incrementAndGet();
            return context("after-delete");
        }, ignored -> List.of("new"));

        assertEquals(1, loads.get());
        assertEquals("after-delete", cache.get(USER_ID, TENANT_ID).orElseThrow().roleCodes().getFirst());
        verify(redis, times(3)).hashGetPair(key, "ctx:t" + TENANT_ID, "perm:t" + TENANT_ID);
    }

    @Test
    void refreshPublishesContextAndPermissionsTogetherAfterOldVersionMiss() {
        String key = "panova:auth:user:" + USER_ID;
        hashes.put(key + ":ctx:t" + TENANT_ID,
            JsonUtils.toJson(new UserContextCache.VersionedContext("0", context("old"))));
        hashes.put(key + ":perm:t" + TENANT_ID, JsonUtils.toJson(List.of("old:permission")));

        UserContext result = cache.refreshOrRebuild(USER_ID, TENANT_ID, () -> context("new"),
            rebuilt -> List.of(rebuilt.roleCodes().getFirst() + ":permission"));

        assertEquals("new", result.roleCodes().getFirst());
        assertEquals(List.of("new:permission"), cache.getPermissions(USER_ID, TENANT_ID).orElseThrow());
        assertEquals(result, cache.get(USER_ID, TENANT_ID).orElseThrow());
        verify(redis).hashGetPair(key, "ctx:t" + TENANT_ID, "perm:t" + TENANT_ID);
    }

    @Test
    void refreshRetriesAfterVersionChangeAndConcurrentEviction() {
        String key = "panova:auth:user:" + USER_ID;
        hashes.put(key + ":ctx:t" + TENANT_ID,
            JsonUtils.toJson(new UserContextCache.VersionedContext("0", context("old"))));
        hashes.put(key + ":perm:t" + TENANT_ID, JsonUtils.toJson(List.of("old:permission")));
        AtomicInteger loads = new AtomicInteger();

        UserContext result = cache.refreshOrRebuild(USER_ID, TENANT_ID, () -> {
            int read = loads.incrementAndGet();
            if (read == 1) {
                settings.set("2");
                return context("before-setting-change");
            }
            if (read == 2) {
                hashes.remove(key + ":ctx:t" + TENANT_ID);
                hashes.remove(key + ":perm:t" + TENANT_ID);
                return context("before-eviction");
            }
            return context("fresh");
        }, rebuilt -> List.of(rebuilt.roleCodes().getFirst() + ":permission"));

        assertEquals(3, loads.get());
        assertEquals("fresh", result.roleCodes().getFirst());
        assertEquals(List.of("fresh:permission"), cache.getPermissions(USER_ID, TENANT_ID).orElseThrow());
        verify(redis, times(3)).hashGetPair(key, "ctx:t" + TENANT_ID, "perm:t" + TENANT_ID);
    }

    private static UserContext context(String role) {
        return new UserContext(USER_ID, "user", "用户", null, null,
            List.of(), List.of(role), List.of(), null, null, List.of(), null, null, List.of(), List.of(),
            Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null);
    }
}
