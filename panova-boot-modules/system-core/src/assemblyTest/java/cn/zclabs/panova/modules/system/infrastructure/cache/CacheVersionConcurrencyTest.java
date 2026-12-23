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

package cn.zclabs.panova.modules.system.infrastructure.cache;

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.cache.LocalCacheManager;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.infrastructure.security.session.UserContextCacheTestSupport;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleDataRule;
import cn.zclabs.panova.modules.system.domain.event.RoleDataRuleChangedEvent;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleDataRuleRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 使用独立本地缓存和共享 Redis 替身复核版本切换；不连接实际 Redis 或数据库
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-25
 */
class CacheVersionConcurrencyTest {

    @Test
    void tenantMenuChangesKeepSharedMenusAndOtherTenantsWarm() {
        RedisClient redis = sharedRedis();
        UserContextCache contexts = new UserContextCache(redis,
            UserContextCacheTestSupport.settings(Duration.ofDays(1), _ -> "0:0"));
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        beans.addBean("userContextCache", contexts);
        MenuCache menus = new MenuCache(beans.getBeanProvider(UserContextCache.class));
        menus.registerCaches();
        try {
            menus.getEnabledMenus(() -> List.of("shared"));
            menus.getTenantActivations(10L, () -> List.of("A"));
            menus.getTenantActivations(20L, () -> List.of("B"));

            contexts.bumpStructureVersion(10L);
            assertEquals(List.of("A2"), menus.getTenantActivations(10L, () -> List.of("A2")));
            assertEquals(List.of("B"), menus.getTenantActivations(20L, () -> List.of("B2")));
            assertEquals(List.of("shared"), menus.getEnabledMenus(() -> List.of("new")));

            contexts.bumpStructureVersion();
            assertEquals(List.of("new"), menus.getEnabledMenus(() -> List.of("new")));
            assertEquals(List.of("B2"), menus.getTenantActivations(20L, () -> List.of("B2")));
        } finally {
            LocalCacheManager.invalidateAll("sys:menu:enabled");
            LocalCacheManager.invalidateAll("sys:menu:tenant-activations");
        }
    }

    @Test
    void tenantSettingChangesLeaveOtherWorkspacesAndPlatformPoliciesWarm() {
        RedisClient redis = sharedRedis();
        SettingViewCache writer = new SettingViewCache(redis);
        SettingViewCache reader = new SettingViewCache(redis);
        UserContextCache contexts = new UserContextCache(redis,
            UserContextCacheTestSupport.settings(Duration.ofDays(30), reader::currentVersion));
        UserContext user = UserContext.ofSystem();
        for (Long tenantId : List.of(10L, 20L)) {
            contexts.loadAndSave(tenantId, () -> user);
            reader.getTenantSelf(tenantId, () -> "old");
            writer.getWorkspacePolicy(tenantId, "ip", () -> "old");
        }
        reader.getPlatformPolicy("login", () -> "old");
        writer.evictTenantAfterCommit(10L);

        assertTrue(contexts.get(user.userId(), 10L).isEmpty());
        assertTrue(contexts.get(user.userId(), 20L).isPresent());
        assertEquals("new", reader.getTenantSelf(10L, () -> "new"));
        assertEquals("old", reader.getTenantSelf(20L, () -> "new"));
        assertEquals("new", writer.getWorkspacePolicy(10L, "ip", () -> "new"));
        assertEquals("old", writer.getWorkspacePolicy(20L, "ip", () -> "new"));
        assertEquals("old", reader.getPlatformPolicy("login", () -> "new"));

        writer.evictAllAfterCommit();
        assertTrue(contexts.get(user.userId(), 20L).isEmpty());
        assertEquals("new", reader.getTenantSelf(20L, () -> "new"));
        assertEquals("new", reader.getPlatformPolicy("login", () -> "new"));
    }

    @Test
    void ruleChangesOnlyInvalidateTheWorkspaceCapturedByTheEvent() {
        RedisClient redis = sharedRedis();
        SysRoleDataRuleRepository repository = mock(SysRoleDataRuleRepository.class);
        DataScopeRuleCache writer = new DataScopeRuleCache(repository, redis);
        DataScopeRuleCache reader = new DataScopeRuleCache(repository, redis);
        Runnable read = () -> {
            for (DataScopeRuleCache cache : List.of(writer, reader)) {
                UserContextHolder.runInWorkspace(10L, () -> cache.list(List.of(1L), "sales.order", "READ"));
                UserContextHolder.runInWorkspace(20L, () -> cache.list(List.of(2L), "sales.order", "READ"));
                UserContextHolder.runInPlatform(() -> cache.list(List.of(3L), "sales.order", "READ"));
            }
        };
        read.run();
        UserContextHolder.runInPlatform(() -> writer.evict(new RoleDataRuleChangedEvent(this, 1L, 10L)));
        read.run();

        verify(repository, times(4)).findByRoleIdsAndResource(List.of(1L), "sales.order", "READ");
        verify(repository, times(2)).findByRoleIdsAndResource(List.of(2L), "sales.order", "READ");
        verify(repository, times(2)).findByRoleIdsAndResource(List.of(3L), "sales.order", "READ");
    }

    @Test
    void oldRuleLoadCannotPopulateNewGenerationForReadOrWrite() throws Exception {
        for (String action : List.of("READ", "WRITE")) {
            RedisClient redis = sharedRedis();
            SysRoleDataRuleRepository repository = mock(SysRoleDataRuleRepository.class);
            SysRoleDataRule all = new SysRoleDataRule();
            all.setScopeType("ALL");
            SysRoleDataRule none = new SysRoleDataRule();
            none.setScopeType("NONE");
            AtomicReference<List<SysRoleDataRule>> committed = new AtomicReference<>(List.of(all));
            CountDownLatch started = new CountDownLatch(1);
            CountDownLatch release = new CountDownLatch(1);
            AtomicInteger calls = new AtomicInteger();
            when(repository.findByRoleIdsAndResource(any(), anyString(), anyString())).thenAnswer(invocation -> {
                List<SysRoleDataRule> captured = committed.get();
                if (calls.incrementAndGet() == 1) {
                    started.countDown();
                    assertTrue(release.await(5, TimeUnit.SECONDS));
                }
                return captured;
            });
            DataScopeRuleCache nodeA = new DataScopeRuleCache(repository, redis);
            DataScopeRuleCache nodeB = new DataScopeRuleCache(repository, redis);
            try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
                var pending = executor.submit(() -> nodeB.list(List.of(1L), "sales.order", action));
                assertTrue(started.await(5, TimeUnit.SECONDS));
                committed.set(List.of(none));
                nodeA.evict(new RoleDataRuleChangedEvent(this, 1L, null));
                assertEquals("NONE", nodeB.list(List.of(1L), "sales.order", action).getFirst().getScopeType());
                release.countDown();
                assertEquals("NONE", pending.get(5, TimeUnit.SECONDS).getFirst().getScopeType());
                assertEquals("NONE", nodeA.list(List.of(1L), "sales.order", action).getFirst().getScopeType());
            } finally {
                release.countDown();
            }
        }
    }

    @Test
    void separateNodesRejectOldSettingsAndSharedContexts() {
        RedisClient redis = sharedRedis();
        SettingViewCache nodeA = new SettingViewCache(redis);
        SettingViewCache nodeB = new SettingViewCache(redis);
        AtomicReference<String> platform = new AtomicReference<>("Asia/Shanghai");
        AtomicReference<String> tenant = new AtomicReference<>("Asia/Tokyo");
        assertEquals("Asia/Shanghai", nodeB.getPlatform(platform::get));
        assertEquals("Asia/Tokyo", nodeB.getTenantSelf(10L, tenant::get));
        UserContextCache contextsA = new UserContextCache(redis,
            UserContextCacheTestSupport.settings(Duration.ofDays(30), nodeA::currentVersion));
        UserContextCache contextsB = new UserContextCache(redis,
            UserContextCacheTestSupport.settings(Duration.ofDays(30), nodeB::currentVersion));
        contextsB.loadAndSave(null, () -> UserContext.ofSystem().withTimeZone(nodeB.getPlatform(platform::get)));
        platform.set("Europe/Paris");
        nodeA.evictAllAfterCommit();
        assertTrue(contextsB.get(UserContext.ofSystem().userId(), null).isEmpty());
        assertEquals("Europe/Paris", contextsB.loadAndSave(null,
            () -> UserContext.ofSystem().withTimeZone(nodeB.getPlatform(platform::get))).timeZone());
        assertEquals("Europe/Paris", contextsA.get(UserContext.ofSystem().userId(), null).orElseThrow().timeZone());
        tenant.set("America/New_York");
        nodeA.evictTenantAfterCommit(10L);
        assertEquals("America/New_York", nodeB.getTenantSelf(10L, tenant::get));
        assertEquals("Europe/Paris", nodeB.getPlatform(platform::get));
        assertEquals("UTC", contextsB.loadAndSave(10L,
            () -> UserContext.ofSystem().withTimeZone("UTC")).timeZone());
    }

    @Test
    void settingAndContextBuildersRetryWhenVersionChangesDuringLoading() {
        RedisClient redis = sharedRedis();
        SettingViewCache settings = new SettingViewCache(redis);
        AtomicInteger loads = new AtomicInteger();
        assertEquals("new", settings.getPlatform(() -> {
            if (loads.incrementAndGet() == 1) {
                settings.evictAllAfterCommit();
                return "old";
            }
            return "new";
        }));
        assertEquals(2, loads.get());
        UserContextCache contexts = new UserContextCache(redis,
            UserContextCacheTestSupport.settings(Duration.ofDays(30), settings::currentVersion));
        loads.set(0);
        assertEquals("UTC", contexts.loadAndSave(null, () -> {
            if (loads.incrementAndGet() == 1) {
                settings.evictAllAfterCommit();
                return UserContext.ofSystem().withTimeZone("Asia/Shanghai");
            }
            return UserContext.ofSystem().withTimeZone("UTC");
        }).timeZone());
        assertEquals(2, loads.get());
    }

    @Test
    void oldContextWriteKeepsOldVersionAndRetriesAfterNewNodePublishes() throws Exception {
        CountDownLatch writingOld = new CountDownLatch(1);
        CountDownLatch allowOld = new CountDownLatch(1);
        AtomicInteger writes = new AtomicInteger();
        RedisClient redis = sharedRedis(value -> {
            if (writes.incrementAndGet() == 1) {
                writingOld.countDown();
                try {
                    assertTrue(allowOld.await(5, TimeUnit.SECONDS));
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(exception);
                }
            }
        });
        SettingViewCache settingsA = new SettingViewCache(redis);
        SettingViewCache settingsB = new SettingViewCache(redis);
        UserContextCache nodeA = new UserContextCache(redis,
            UserContextCacheTestSupport.settings(Duration.ofDays(30), settingsA::currentVersion));
        UserContextCache nodeB = new UserContextCache(redis,
            UserContextCacheTestSupport.settings(Duration.ofDays(30), settingsB::currentVersion));
        AtomicReference<String> zone = new AtomicReference<>("Asia/Shanghai");
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var old = executor.submit(() -> nodeB.loadAndSave(null,
                () -> UserContext.ofSystem().withTimeZone(settingsB.getPlatform(zone::get))));
            assertTrue(writingOld.await(5, TimeUnit.SECONDS));
            zone.set("UTC");
            settingsA.evictAllAfterCommit();
            assertEquals("UTC", nodeA.loadAndSave(null,
                () -> UserContext.ofSystem().withTimeZone(settingsA.getPlatform(zone::get))).timeZone());
            allowOld.countDown();
            assertEquals("UTC", old.get(5, TimeUnit.SECONDS).timeZone());
            assertEquals("UTC", nodeA.get(UserContext.ofSystem().userId(), null).orElseThrow().timeZone());
        } finally {
            allowOld.countDown();
        }
    }

    @Test
    void oldUnversionedContextIsAMissAndVersionedJsonRoundTrips() {
        RedisClient redis = sharedRedis();
        UserContext original = UserContext.ofSystem().withTimeZone("UTC");
        redis.hashPutObject("panova:auth:user:" + original.userId(), "ctx:p", original);
        SettingViewCache settings = new SettingViewCache(redis);
        UserContextCache contexts = new UserContextCache(redis,
            UserContextCacheTestSupport.settings(Duration.ofDays(30), settings::currentVersion));
        assertTrue(contexts.get(original.userId(), null).isEmpty());
        // 升级前写入的平台上下文只带全局版本，首次读取时需要重新校验平台登录资格
        redis.hashPutObject("panova:auth:user:" + original.userId(), "ctx:p", new UserContextCache.VersionedContext("0", original));
        assertTrue(contexts.get(original.userId(), null).isEmpty());
        contexts.loadAndSave(null, () -> original);
        // 用户缓存不保存会话，读回的上下文只差会话字段
        UserContext cached = contexts.get(original.userId(), null).orElseThrow();
        assertNull(cached.session());
        assertEquals(original.withSession(null), cached);
    }

    /**
     * 创建共享版本和用户 Hash 的 Redis 替身，保留真实 JSON 序列化路径
     *
     * @return {@link RedisClient} 仅在内存读写的客户端
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    private static RedisClient sharedRedis() {
        return sharedRedis(value -> { });
    }

    /**
     * 为缓存写入设置时序钩子，模拟旧节点在写回前暂停
     *
     * @param beforeWrite 写入序列化条目前执行的钩子
     * @return {@link RedisClient} 使用真实 JSON 格式的内存替身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    private static RedisClient sharedRedis(Consumer<Object> beforeWrite) {
        RedisClient redis = mock(RedisClient.class);
        Map<String, Long> versions = new ConcurrentHashMap<>();
        Map<String, String> hashes = new ConcurrentHashMap<>();
        when(redis.get(anyString())).thenAnswer(call -> String.valueOf(versions.getOrDefault(call.getArgument(0), 0L)));
        when(redis.getVersionPair(anyString(), anyString())).thenAnswer(call ->
            versions.getOrDefault(call.getArgument(0), 0L) + ":" + versions.getOrDefault(call.getArgument(1), 0L));
        when(redis.increment(anyString())).thenAnswer(call -> versions.merge(call.getArgument(0), 1L, Long::sum));
        doAnswer(call -> {
            beforeWrite.accept(call.getArgument(2));
            hashes.put(call.getArgument(0) + ":" + call.getArgument(1), JsonUtils.toJson(call.getArgument(2)));
            return null;
        }).when(redis).hashPutObject(anyString(), anyString(), any());
        when(redis.hashGetObject(anyString(), anyString(), eq(UserContextCache.VersionedContext.class)))
            .thenAnswer(call -> JsonUtils.fromJson(hashes.get(call.getArgument(0) + ":" + call.getArgument(1)), UserContextCache.VersionedContext.class));
        return redis;
    }
}
