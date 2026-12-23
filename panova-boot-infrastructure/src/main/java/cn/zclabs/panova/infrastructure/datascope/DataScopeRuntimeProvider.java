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

package cn.zclabs.panova.infrastructure.datascope;

import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeAssignment;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * 提供当前用户的角色规则及归属范围，供数据范围编译和写入预校验使用
 * 结果限定在当前租户内，无有效规则或 ID 时返回空集合
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
public interface DataScopeRuntimeProvider {

    /**
     * 读取当前用户各角色在指定资源和操作上的规则，空列表表示没有对应操作的授权
     *
     * @param resourceCode 数据资源编码
     * @param action       READ 或 WRITE，不能以读授权替代写授权
     * @return {@link List} 当前用户的角色规则，没有授权时为空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    List<DataScopeAssignment> listAssignments(String resourceCode, DataScopeAction action);

    /**
     * 在当前租户的启用组织中展开根节点的下级
     *
     * @param rootIds     待展开的组织根节点 ID
     * @param includeSelf 是否保留根节点本身；为 false 时所有根节点都不返回，即使某个根节点同时是另一个根节点的下级
     * @return {@link Set} 当前租户内启用的组织 ID，无有效节点时为空集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    Set<Long> expandOrgIds(Collection<Long> rootIds, boolean includeSelf);

    /**
     * 在当前租户的启用部门中展开子树，包含有效根节点及其下级
     * 当前部门范围均包含根节点，因此不提供仅下级的开关
     *
     * @param rootIds 待展开的部门根节点 ID，可同时包含多个负责部门
     * @return {@link Set} 当前租户内启用的部门 ID，无有效节点时为空集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    Set<Long> expandDeptIds(Collection<Long> rootIds);

    /**
     * 只保留当前租户的有效成员
     *
     * @param userIds 自定义用户范围中的候选 ID
     * @return {@link Set} 候选 ID 中仍是当前租户有效成员的用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    Set<Long> retainActiveTenantUsers(Collection<Long> userIds);
}
