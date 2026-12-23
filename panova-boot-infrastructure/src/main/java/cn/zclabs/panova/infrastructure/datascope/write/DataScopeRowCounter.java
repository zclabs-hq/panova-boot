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

package cn.zclabs.panova.infrastructure.datascope.write;

import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;

import java.util.Collection;

/**
 * 在当前事务和权限上下文中执行批量语句并统计记录数，供写入复查使用
 * 实现须经过租户和数据范围拦截器，权限上下文由调用方控制
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
public interface DataScopeRowCounter {

    /**
     * 执行当前会话中缓存的批量语句，使写入结果和数据库生成的主键在复查前可用
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    void flushStatements();

    /**
     * 统计指定主键在当前事务和权限上下文中可被查询命中的记录数
     * <p>
     * 返回数据库记录数，不是传入主键数量；逻辑删除是否被排除取决于实际计数 SQL
     *
     * @param resource 数据资源
     * @param ids      待复查的主键集合，由调用方去重和分批
     * @return {@code long} 当前上下文中命中的记录数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    long countByIds(DataResourceMetadata resource, Collection<Long> ids);
}
