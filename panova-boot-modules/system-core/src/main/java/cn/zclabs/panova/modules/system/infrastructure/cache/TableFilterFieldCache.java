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
import cn.zclabs.panova.infrastructure.transaction.AfterCommitAction;
import cn.zclabs.panova.modules.system.controller.vo.table.filter.SysTableFilterFieldVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.function.Supplier;

/**
 * 缓存启用的筛选字段配置，提交后清除共享 Redis 缓存
 * 字段能力仍按当前 QueryDTO 目录校验
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
@Service
@RequiredArgsConstructor
public class TableFilterFieldCache {

    /**
     * 已启用筛选字段配置缓存名称
     */
    private static final String KEY_TEMPLATE = "panova:system:table-filter-field:table:%s";

    /**
     * 限制非正常写入导致的陈旧数据保留时间
     */
    private static final Duration CACHE_TIMEOUT = Duration.ofMinutes(10);

    private final RedisClient redisClient;

    /**
     * 读取一张表已启用的筛选字段配置
     *
     * @param tableKey 表格标识
     * @param loader   缓存未命中时的加载函数
     * @return {@link List} 缓存值或加载后的值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    public List<SysTableFilterFieldVO> get(String tableKey, Supplier<List<SysTableFilterFieldVO>> loader) {
        String key = cacheKey(tableKey);
        return redisClient.getListOrLoad(key, SysTableFilterFieldVO.class, CACHE_TIMEOUT, loader);
    }

    /**
     * 事务提交后再清这张表的缓存
     *
     * @param tableKey 表格标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    public void evictAfterCommit(String tableKey) {
        AfterCommitAction.run(() -> redisClient.delete(cacheKey(tableKey)));
    }

    /**
     * 生成按表格隔离的缓存键
     *
     * @param tableKey 表格标识
     * @return {@link String} 缓存键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    private static String cacheKey(String tableKey) {
        return KEY_TEMPLATE.formatted(tableKey);
    }
}
