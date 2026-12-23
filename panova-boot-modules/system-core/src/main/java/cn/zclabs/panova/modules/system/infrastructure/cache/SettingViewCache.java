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

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.cache.VersionedLoadUtils;
import cn.zclabs.panova.infrastructure.transaction.AfterCommitAction;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * 平台默认值变更时所有工作区重新加载，租户修改设置只影响本租户
 * 缓存对象为不可变 record，管理员代管租户的设置页不缓存
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SettingViewCache {

    /**
     * 设置视图的共享版本键；本地缓存键为 {@code platform} 或 {@code tenant:{tenantId}}
     *
     * @since 1.0.0 - 2026-01-31
     */
    private static final String VERSION_KEY = "panova:system:setting-view-version";

    /**
     * 最大缓存条数：平台一条加上每个活跃租户一条，取常规租户规模上限即可
     *
     * @since 1.0.0 - 2026-01-31
     */
    private static final long MAX_SIZE = 512L;

    /**
     * 平台安全策略的最大条数，每个策略设置组一条
     *
     */
    private static final long POLICY_MAX_SIZE = 16L;

    /**
     * 缓存写入后 10 分钟过期，设置提交后通过共享版本立即失效
     *
     * @since 1.0.0 - 2026-01-31
     */
    private static final Duration EXPIRE_AFTER_WRITE = Duration.ofMinutes(10);

    private final RedisClient redisClient;

    /**
     * 每个实例持有独立缓存，容量与过期策略保持原设置视图约定
     */
    private final Cache<String, VersionedView> views = Caffeine.newBuilder()
        .maximumSize(MAX_SIZE).expireAfterWrite(EXPIRE_AFTER_WRITE).build();

    /**
     * 平台安全策略的本机缓存，键是设置组 key（例如登录会话策略、代入策略）
     * 失效方式和设置视图相同，见类说明
     */
    private final Cache<String, VersionedView> policies = Caffeine.newBuilder()
        .maximumSize(POLICY_MAX_SIZE).expireAfterWrite(EXPIRE_AFTER_WRITE).build();

    /**
     * 按工作区隔离的安全策略本机缓存，键为 {@code settingKey:scope}，避免全请求拦截器高频访问数据库
     */
    private final Cache<String, VersionedView> workspacePolicies = Caffeine.newBuilder()
        .maximumSize(MAX_SIZE).expireAfterWrite(EXPIRE_AFTER_WRITE).build();

    /**
     * 租户设置继承平台默认值，任一版本变化都需要重新加载
     *
     * @param tenantId 目标租户 ID，平台传 {@code null}
     * @return {@link String} 当前工作区的设置版本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public String currentVersion(Long tenantId) {
        if (tenantId == null) {
            // 平台没有租户覆盖值，第二段固定为 0，旧版单段缓存会在首次读取时重建
            return Objects.requireNonNullElse(redisClient.get(VERSION_KEY), Chars.ZERO) + Chars.COLON + Chars.ZERO;
        }
        String scope = UserContext.Session.scope(tenantId, Chars.COLON);
        return redisClient.getVersionPair(VERSION_KEY, VERSION_KEY + Chars.COLON + scope);
    }

    /**
     * 读取平台设置缓存；未命中时调用 {@code loader} 加载并保存
     *
     * @param loader 未命中时的加载函数
     * @param <T>    值泛型
     * @return {@code T} 缓存值或加载后的值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public <T> T getPlatform(Supplier<T> loader) {
        return get(views, UserContext.Session.scope(null, Chars.COLON), null, loader);
    }

    /**
     * 读取平台生效的安全策略（登录会话、代入、高级筛选、文件上传等）；未命中或版本号变化时调用 {@code loader} 重新加载
     *
     * @param settingKey 设置组 key
     * @param loader     未命中时的加载函数，返回不可变的策略对象
     * @param <T>        策略类型
     * @return {@code T} 当前版本下的策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public <T> T getPlatformPolicy(String settingKey, Supplier<T> loader) {
        return get(policies, settingKey, null, loader);
    }

    /**
     * 读取按工作区隔离的安全策略（如平台与租户各自独立的 IP 白名单）；未命中或共享版本变化时重新加载
     *
     * @param tenantId   工作区租户 ID，平台后台为 {@code null}
     * @param settingKey 设置组 key
     * @param loader     未命中时的加载函数，返回不可变的策略对象
     * @param <T>        策略类型
     * @return {@code T} 当前版本下的工作区策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public <T> T getWorkspacePolicy(Long tenantId, String settingKey, Supplier<T> loader) {
        String key = settingKey + Chars.COLON + UserContext.Session.scope(tenantId, Chars.COLON);
        return get(workspacePolicies, key, tenantId, loader);
    }

    /**
     * 读取租户管理员自助设置缓存；未命中时调用 {@code loader} 加载并保存
     *
     * @param tenantId 租户 ID
     * @param loader   未命中时的加载函数
     * @param <T>      值泛型
     * @return {@code T} 缓存值或加载后的值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public <T> T getTenantSelf(Long tenantId, Supplier<T> loader) {
        return get(views, UserContext.Session.scope(tenantId, Chars.COLON), tenantId, loader);
    }

    /**
     * 提交后只递增目标租户的版本，各节点下次读取设置和策略时按版本重建
     *
     * @param tenantId 租户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public void evictTenantAfterCommit(Long tenantId) {
        String scope = UserContext.Session.scope(Objects.requireNonNull(tenantId), Chars.COLON);
        AfterCommitAction.run(() -> {
            redisClient.increment(VERSION_KEY + Chars.COLON + scope);
            views.invalidate(scope);
            log.debug("租户设置视图缓存失效, tenantId={}", tenantId);
        });
    }

    /**
     * 事务提交后失效全部设置视图缓存；平台默认值与字段权限是各租户设置页的底层数据，
     * 变更不对应单个租户，需要同时失效平台缓存和全部租户缓存
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public void evictAllAfterCommit() {
        AfterCommitAction.run(() -> {
            redisClient.increment(VERSION_KEY);
            views.invalidateAll();
            policies.invalidateAll();
            workspacePolicies.invalidateAll();
            log.debug("全量设置视图缓存失效");
        });
    }

    /**
     * 按共享版本读取缓存，加载前后版本不一致时丢弃结果重试
     *
     * @param cache    要读写的本机缓存
     * @param key      缓存键
     * @param tenantId 目标租户 ID，平台传 {@code null}
     * @param loader   未命中时的加载器
     * @param <T>      缓存值类型，必须是不可变对象
     * @return {@code T} 和当前版本号一致的缓存值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @SuppressWarnings("unchecked")
    private <T> T get(Cache<String, VersionedView> cache, String key, Long tenantId, Supplier<T> loader) {
        // 1. 本地有结果时只读一次共享版本，匹配才返回
        VersionedView cached = cache.getIfPresent(key);
        if (cached != null && currentVersion(tenantId).equals(cached.version())) {
            return (T) cached.value();
        }

        // 2. 未命中或版本不符时按版本加载；构建或写入期间配置更新则丢弃结果重试，写入时保留构建版本
        return VersionedLoadUtils.loadStable(() -> currentVersion(tenantId), loader, (version, value) -> {
            cache.put(key, new VersionedView(version, value));
            return true;
        });
    }

    /**
     * 设置结果与其构建版本，作为整体保存，禁止旧结果使用新版本标签
     *
     * @param version 构建开始时捕获的共享版本
     * @param value   不可变设置视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private record VersionedView(String version, Object value) {
    }
}
