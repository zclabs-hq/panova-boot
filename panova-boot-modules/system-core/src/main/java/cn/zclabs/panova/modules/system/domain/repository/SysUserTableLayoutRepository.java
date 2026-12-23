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

package cn.zclabs.panova.modules.system.domain.repository;

/**
 * 用户表格列布局仓储接口
 * <p>
 * 按 (user_id, tenant_id, table_key) 隔离存储，平台工作区 {@code tenant_id} 为 {@code null}；
 * 仅首次创建执行插入，后续更新与重置均按预期版本号条件写入并保留行记录
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-27
 */
public interface SysUserTableLayoutRepository {

    /**
     * 按用户、工作区与表格标识查询有效列布局行（包含已重置为空的行）
     *
     * @param userId   用户 ID
     * @param tenantId 租户 ID，平台工作区为 {@code null}
     * @param tableKey 表格标识
     * @return {@link StoredTableLayout} 布局原文与版本号；从未保存时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    StoredTableLayout findByScope(Long userId, Long tenantId, String tableKey);

    /**
     * 首次插入用户表格列布局，初始版本为 0；并发重复创建由唯一索引拒绝
     *
     * @param userId     用户 ID
     * @param tenantId   租户 ID，平台工作区为 {@code null}
     * @param tableKey   表格标识
     * @param layoutJson 列布局快照 JSON 原文，为空时写入 {@code NULL}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    void insertLayout(Long userId, Long tenantId, String tableKey, String layoutJson);

    /**
     * 按作用域与预期版本更新已有列布局并递增版本号
     *
     * @param userId          用户 ID
     * @param tenantId        租户 ID，平台工作区为 {@code null}
     * @param tableKey        表格标识
     * @param layoutJson      列布局快照 JSON 原文
     * @param expectedVersion 预期乐观锁版本号
     * @return {@code boolean} 更新成功返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean updateLayout(Long userId, Long tenantId, String tableKey, String layoutJson, Integer expectedVersion);

    /**
     * 按作用域与预期版本将列布局置空并递增版本号，保留原行以便后续编辑继续校验版本
     *
     * @param userId          用户 ID
     * @param tenantId        租户 ID，平台工作区为 {@code null}
     * @param tableKey        表格标识
     * @param expectedVersion 预期乐观锁版本号
     * @return {@code boolean} 重置成功返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean resetLayout(Long userId, Long tenantId, String tableKey, Integer expectedVersion);

    /**
     * 已落库的单表列布局原文与行版本
     *
     * @param layout  列布局快照 JSON 原文，已重置为空时为 {@code null}
     * @param version 行乐观锁版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    record StoredTableLayout(String layout, Integer version) {
    }
}
