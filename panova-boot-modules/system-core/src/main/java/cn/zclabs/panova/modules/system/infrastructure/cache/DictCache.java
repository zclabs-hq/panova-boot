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
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.infrastructure.cache.LocalCacheManager;
import cn.zclabs.panova.infrastructure.transaction.AfterCommitAction;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;

/**
 * 字典本地缓存服务，基于 {@link LocalCacheManager} 的 Caffeine 本地缓存读取和清除字典项
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Service
public class DictCache {

    /**
     * 单个字典的缓存名称，缓存键为字典编码
     *
     * @since 1.0.0 - 2026-01-31
     */
    private static final String DICT_ITEMS = "sys:dict:items";

    /**
     * 全部字典项的缓存名称，缓存键为 {@link #ALL_KEY}
     *
     * @since 1.0.0 - 2026-01-31
     */
    private static final String DICT_ITEMS_ALL = "sys:dict:items:all";

    /**
     * 全部字典项使用的固定缓存键
     *
     * @since 1.0.0 - 2026-01-31
     */
    private static final String ALL_KEY = "all";

    /**
     * 读取指定字典编码的缓存，未命中时调用 {@code loader} 加载并保存
     * 缓存键包含当前租户，避免不同租户共用同一字典编码的缓存内容
     *
     * @param dictCode 字典编码
     * @param loader   未命中时的加载函数
     * @param <T>      值泛型
     * @return {@code T} 缓存值或加载后的值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public <T> T getByCode(String dictCode, Supplier<T> loader) {
        return LocalCacheManager.getOrLoad(DICT_ITEMS, scopedKey(dictCode), loader);
    }

    /**
     * 读取全部字典项缓存；找不到时调用 {@code loader} 加载并保存结果
     *
     * @param loader 未命中时的加载函数
     * @param <T>    值泛型
     * @return {@code T} 缓存值或加载后的值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public <T> T getAll(Supplier<T> loader) {
        return LocalCacheManager.getOrLoad(DICT_ITEMS_ALL, scopedKey(ALL_KEY), loader);
    }

    /**
     * 提交后清理变更字典和全量视图
     *
     * @param dictCode 变更的字典编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public void evictAllForDictChange(String dictCode) {
        evictChanged(List.of(dictCode));
    }

    /**
     * 租户私有字典只影响本工作区，平台字典可能被所有租户继承
     *
     * @param dictCodes 同一工作区变更的字典编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public void evictChanged(Collection<String> dictCodes) {
        // 启动时同步枚举字典没有登录会话，和平台共享字典一样清理所有工作区
        UserContext.Session session = UserContextHolder.peekSession();
        if (session == null || session.tenantId() == null) {
            AfterCommitAction.run(() -> {
                LocalCacheManager.invalidateAll(DICT_ITEMS);
                LocalCacheManager.invalidateAll(DICT_ITEMS_ALL);
            });
            return;
        }
        List<String> keys = dictCodes.stream().distinct().map(this::scopedKey).toList();
        String all = scopedKey(ALL_KEY);
        AfterCommitAction.run(() -> {
            keys.forEach(key -> LocalCacheManager.invalidate(DICT_ITEMS, key));
            LocalCacheManager.invalidate(DICT_ITEMS_ALL, all);
        });
    }

    /**
     * 为字典缓存键添加平台或租户前缀，平台不使用 tenant:0
     *
     * @param key 原始缓存键（字典编码或 {@link #ALL_KEY}）
     * @return {@link String} 带平台或租户前缀的缓存键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private String scopedKey(String key) {
        return String.join(Chars.COLON, UserContext.Session.scope(UserContextHolder.tenantId(), Chars.COLON), key);
    }
}
