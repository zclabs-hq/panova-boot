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

import cn.zclabs.panova.common.enums.WorkspaceType;

/**
 * 用户个人工作台布局仓储接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
public interface SysUserDashboardLayoutRepository {

    /**
     * 已存储的工作台布局快照（含已重置但保留的行）
     *
     * @param layoutConfig 布局 JSON 原文，已重置时为空
     * @param version      乐观锁版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    record StoredLayout(String layoutConfig, Integer version) {
    }

    /**
     * 按用户、工作区类型与租户查询个人工作台布局记录，包含已重置为空但保留的行
     *
     * @param userId        用户 ID
     * @param workspaceType 工作区类型
     * @param tenantId      租户 ID，平台后台为空
     * @return {@link StoredLayout} 已保存的布局与版本，尚未建行时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    StoredLayout findLayout(Long userId, WorkspaceType workspaceType, Long tenantId);

    /**
     * 首次插入用户在当前工作区的工作台布局，初始版本为 0
     *
     * @param userId        用户 ID
     * @param workspaceType 工作区类型
     * @param tenantId      租户 ID，平台后台为空
     * @param layoutJson    布局 JSON 原文，空布局为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    void insertLayout(Long userId, WorkspaceType workspaceType, Long tenantId, String layoutJson);

    /**
     * 按预期版本号更新用户在当前工作区的已有工作台布局并递增版本
     *
     * @param userId          用户 ID
     * @param workspaceType   工作区类型
     * @param tenantId        租户 ID，平台后台为空
     * @param layoutJson      布局 JSON 原文，空布局为 {@code null}
     * @param expectedVersion 预期乐观锁版本号
     * @return {@code boolean} 更新成功时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean updateLayout(Long userId, WorkspaceType workspaceType, Long tenantId, String layoutJson,
                         Integer expectedVersion);

    /**
     * 按预期版本号清空指定用户与工作区的工作台布局，恢复默认布局并递增版本
     *
     * @param userId          用户 ID
     * @param workspaceType   工作区类型
     * @param tenantId        租户 ID，平台后台为空
     * @param expectedVersion 预期乐观锁版本号
     * @return {@code boolean} 更新成功时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    boolean resetLayout(Long userId, WorkspaceType workspaceType, Long tenantId, Integer expectedVersion);
}
