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

import cn.zclabs.panova.infrastructure.cache.RedisClient;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 平台安全策略缓存按共享版本号失效：版本号不变时命中本机缓存，任何节点改了设置后立即重新加载
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
class SettingViewCacheTest {

    /** Redis 里设置缓存的共享版本号键 */
    private static final String VERSION_KEY = "panova:system:setting-view-version";

    /** 用来测试的策略设置组 key */
    private static final String POLICY_KEY = "security.login_session_policy";

    @Test
    void policyHitsLocalCacheWhileVersionUnchanged() {
        RedisClient redisClient = mock(RedisClient.class);
        when(redisClient.get(VERSION_KEY)).thenReturn("3");
        SettingViewCache cache = new SettingViewCache(redisClient);
        AtomicInteger loads = new AtomicInteger();

        cache.getPlatformPolicy(POLICY_KEY, () -> "v" + loads.incrementAndGet());
        String second = cache.getPlatformPolicy(POLICY_KEY, () -> "v" + loads.incrementAndGet());

        assertThat(second).isEqualTo("v1");
        assertThat(loads).hasValue(1);
    }

    @Test
    void policyReloadsAfterAnotherNodeBumpsVersion() {
        RedisClient redisClient = mock(RedisClient.class);
        when(redisClient.get(VERSION_KEY)).thenReturn("3");
        SettingViewCache cache = new SettingViewCache(redisClient);
        AtomicInteger loads = new AtomicInteger();
        cache.getPlatformPolicy(POLICY_KEY, () -> "v" + loads.incrementAndGet());

        // 其他节点保存设置后，Redis 里的版本号变了，本机缓存还在也不能再用
        when(redisClient.get(VERSION_KEY)).thenReturn("4");
        String reloaded = cache.getPlatformPolicy(POLICY_KEY, () -> "v" + loads.incrementAndGet());

        assertThat(reloaded).isEqualTo("v2");
        assertThat(loads).hasValue(2);
    }

    @Test
    void policyReloadsAfterLocalSettingWrite() {
        RedisClient redisClient = mock(RedisClient.class);
        when(redisClient.get(VERSION_KEY)).thenReturn("3");
        SettingViewCache cache = new SettingViewCache(redisClient);
        AtomicInteger loads = new AtomicInteger();
        cache.getPlatformPolicy(POLICY_KEY, () -> "v" + loads.incrementAndGet());

        // 没有事务时提交后动作立即执行，版本号加一，本机策略缓存同时清空
        when(redisClient.increment(VERSION_KEY)).thenReturn(4L);
        cache.evictAllAfterCommit();
        when(redisClient.get(VERSION_KEY)).thenReturn("4");
        String reloaded = cache.getPlatformPolicy(POLICY_KEY, () -> "v" + loads.incrementAndGet());

        assertThat(reloaded).isEqualTo("v2");
    }
}
