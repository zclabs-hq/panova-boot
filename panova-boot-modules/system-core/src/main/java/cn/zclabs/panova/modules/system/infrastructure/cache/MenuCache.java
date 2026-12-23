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

import cn.zclabs.panova.infrastructure.cache.LocalCacheManager;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.function.Supplier;

/**
 * 缓存启用菜单原始行和各租户开通配置，调用方转换为独立业务对象
 * 缓存键使用 Redis 菜单版本号，先读取版本再查库，避免并发更新污染新版本缓存
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Service
@RequiredArgsConstructor
public class MenuCache {

    /**
     * 全部启用菜单的缓存名称，缓存键是菜单结构版本号
     */
    private static final String ENABLED_MENUS = "sys:menu:enabled";

    /**
     * 租户已开通菜单的缓存名称，缓存键是“版本号:租户 ID”
     */
    private static final String TENANT_ACTIVATIONS = "sys:menu:tenant-activations";

    /**
     * 全部启用菜单最多保留的份数；每个版本号只有一份，版本号变化后旧版本不再被读取，
     * 保留少量容量，旧版本由容量淘汰
     */
    private static final long ENABLED_MENUS_MAX_SIZE = 4L;

    /**
     * 租户已开通菜单最多保留的份数，按常见租户规模取值；超出后淘汰最久未用的租户
     */
    private static final long TENANT_ACTIVATIONS_MAX_SIZE = 512L;

    /**
     * 缓存写入后的过期时间；通过系统修改菜单时由版本号立即生效，
     * 过期时间只覆盖直接修改数据库的情况，最长 10 分钟后重新查库
     */
    private static final Duration EXPIRE_AFTER_WRITE = Duration.ofMinutes(10);

    private final ObjectProvider<UserContextCache> userContextCacheProvider;

    /**
     * 启动时注册两个缓存的容量和过期时间
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    @PostConstruct
    public void registerCaches() {
        LocalCacheManager.register(ENABLED_MENUS, ENABLED_MENUS_MAX_SIZE, EXPIRE_AFTER_WRITE);
        LocalCacheManager.register(TENANT_ACTIVATIONS, TENANT_ACTIVATIONS_MAX_SIZE, EXPIRE_AFTER_WRITE);
    }

    /**
     * 读取全部启用菜单；缓存里没有时调用 {@code loader} 查库，并保存一份不可修改的列表
     *
     * @param loader 缓存里没有时用来查库的函数，返回菜单原始行
     * @param <T>    菜单原始行的类型
     * @return {@link List} 不可修改的启用菜单列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public <T> List<T> getEnabledMenus(Supplier<List<T>> loader) {
        String version = userContextCacheProvider.getObject().currentStructureVersion();
        return LocalCacheManager.getOrLoad(ENABLED_MENUS, version, () -> List.copyOf(loader.get()));
    }

    /**
     * 读取某个租户已开通的菜单及显示配置；缓存里没有时调用 {@code loader} 查库，并保存一份不可修改的列表
     *
     * @param tenantId 租户 ID
     * @param loader   缓存里没有时用来查库的函数，返回该租户的开通记录原始行
     * @param <T>      开通记录原始行的类型
     * @return {@link List} 不可修改的开通记录列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public <T> List<T> getTenantActivations(Long tenantId, Supplier<List<T>> loader) {
        String version = userContextCacheProvider.getObject().currentStructureVersion(tenantId);
        String key = "%s:%s".formatted(version, tenantId);
        return LocalCacheManager.getOrLoad(TENANT_ACTIVATIONS, key, () -> List.copyOf(loader.get()));
    }
}
