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
import cn.zclabs.panova.infrastructure.transaction.AfterCommitAction;
import cn.zclabs.panova.modules.system.domain.entity.SysUserTableView;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.function.Supplier;

/**
 * 按用户、租户和表格缓存个人视图列表
 * <p>
 * 缓存存放在 Redis，写入提交后的精确驱逐会同步作用于所有应用实例
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-20
 */
@Service
@RequiredArgsConstructor
public class UserTableViewCache {

    /**
     * 个人已保存筛选缓存的 Redis key 模板
     */
    private static final String KEY_TEMPLATE = "panova:system:user-table-view:user:%d:%s:table:%s";

    /**
     * 限制非正常写入导致的陈旧数据保留时间
     */
    private static final Duration CACHE_TIMEOUT = Duration.ofMinutes(10);

    private final RedisClient redisClient;

    /**
     * 读取一个用户访问范围内的表格视图
     *
     * @param userId   当前用户 ID
     * @param tenantId 当前租户 ID，平台后台为 {@code null}
     * @param tableKey 表格标识
     * @param loader   缓存未命中时的加载函数
     * @return {@link List} 缓存值或加载后的值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-20
     */
    public List<SysUserTableView> get(Long userId, Long tenantId, String tableKey,
                                      Supplier<List<SysUserTableView>> loader) {
        String key = cacheKey(userId, tenantId, tableKey);
        return redisClient.getListOrLoad(key, SysUserTableView.class, CACHE_TIMEOUT, loader);
    }

    /**
     * 在事务提交后清除指定用户访问范围的表格视图
     *
     * @param userId   当前用户 ID
     * @param tenantId 当前租户 ID，平台后台为 {@code null}
     * @param tableKey 表格标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-20
     */
    public void evictAfterCommit(Long userId, Long tenantId, String tableKey) {
        AfterCommitAction.run(() -> redisClient.delete(cacheKey(userId, tenantId, tableKey)));
    }

    /**
     * 生成包含用户、租户和表格的缓存键
     *
     * @param userId   当前用户 ID
     * @param tenantId 当前租户 ID，平台后台为 {@code null}
     * @param tableKey 表格标识
     * @return {@link String} 缓存键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-20
     */
    private static String cacheKey(Long userId, Long tenantId, String tableKey) {
        return KEY_TEMPLATE.formatted(userId, UserContext.Session.scope(tenantId, Chars.COLON), tableKey);
    }
}
