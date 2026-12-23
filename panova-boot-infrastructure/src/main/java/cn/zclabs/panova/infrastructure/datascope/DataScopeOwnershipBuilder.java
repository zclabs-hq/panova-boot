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

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.DataScopeType;
import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeAssignment;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceRegistry;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * 将用户在指定数据资源上的多角色范围规则合并为可复用的 {@link AllowedOwnership} 归属集合
 * <p>
 * 组织子树、部门子树与自定义用户成员均按合并后的根节点一次性批量展开，避免按角色或记录重复查询
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Component
@RequiredArgsConstructor
public class DataScopeOwnershipBuilder {

    private final DataResourceRegistry dataResourceRegistry;

    private final DataScopeRuntimeProvider runtimeProvider;

    /**
     * 计算当前用户在指定数据资源上的写入预校验归属范围
     * <p>
     * 带有授权筛选表达式的规则先放行结构范围，写入完成后由 SQL 复查筛选条件是否满足
     *
     * @param resourceCode 已注册的数据资源编码
     * @return {@link AllowedOwnership} 允许的写入归属集合，工作区不匹配或缺少 WRITE 规则时返回空范围
     * @throws IllegalArgumentException 数据资源编码未注册时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public AllowedOwnership buildForWritePrecheck(String resourceCode) {
        DataResourceMetadata resource = dataResourceRegistry.requireByCode(resourceCode);
        UserContext user = UserContextHolder.require();
        var workspace = user.session();
        if (!resource.supportsWorkspace(workspace == null ? null : workspace.contextType())) {
            return AllowedOwnership.NONE;
        }
        List<DataScopeAssignment> assignments = runtimeProvider.listAssignments(resourceCode, DataScopeAction.WRITE);
        if (ObjectUtils.isEmpty(assignments)) {
            return AllowedOwnership.NONE;
        }
        return mergeAssignments(resource, user, assignments, true);
    }

    /**
     * 保守计算当前用户在指定数据资源与动作下的结构归属范围，适用于回收站等无法下推原表授权筛选的场景
     * <p>
     * 带筛选表达式的规则及 {@code CUSTOM_FILTER} 因无法下推条件而保守跳过，未登录、资源未登记或工作区不匹配时返回空范围
     *
     * @param resourceCode 已注册的数据资源编码
     * @param action       读取或写入动作
     * @return {@link AllowedOwnership} 保守合并后的允许归属集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public AllowedOwnership buildConservative(String resourceCode, DataScopeAction action) {
        if (!UserContextHolder.isPresent() || action == null) {
            return AllowedOwnership.NONE;
        }
        Optional<DataResourceMetadata> resource = dataResourceRegistry.findByCode(resourceCode);
        if (resource.isEmpty()) {
            return AllowedOwnership.NONE;
        }
        UserContext user = UserContextHolder.require();
        UserContext.Session workspace = user.session();
        if (!resource.get().supportsWorkspace(workspace == null ? null : workspace.contextType())) {
            return AllowedOwnership.NONE;
        }
        List<DataScopeAssignment> assignments = runtimeProvider.listAssignments(resourceCode, action);
        return mergeAssignments(resource.get(), user, assignments, false);
    }

    /**
     * 将给定数据资源、用户归属快照与角色规则列表合并为 {@link AllowedOwnership}，多角色间取 OR
     *
     * @param resource              数据资源及支持的归属维度
     * @param user                  当前用户归属快照
     * @param assignments           当前用户在该资源上的授权规则列表
     * @param allowUnverifiedFilter 是否将带筛选表达式的规则放宽为全量结构范围
     * @return {@link AllowedOwnership} 合并后的允许归属集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private AllowedOwnership mergeAssignments(DataResourceMetadata resource, UserContext user,
                                              List<DataScopeAssignment> assignments, boolean allowUnverifiedFilter) {
        if (resource == null || user == null || ObjectUtils.isEmpty(assignments)) {
            return AllowedOwnership.NONE;
        }

        // 1. 分别收集归属人、组织和部门范围，组织子树需区分是否包含根节点
        Set<Long> ownerIds = new HashSet<>();
        Set<Long> organizationIds = new HashSet<>();
        Set<Long> departmentIds = new HashSet<>();
        Set<Long> organizationTreeRootIds = new LinkedHashSet<>();
        Set<Long> childOrganizationRootIds = new LinkedHashSet<>();
        Set<Long> departmentTreeRootIds = new LinkedHashSet<>();
        Set<Long> customUserIds = new LinkedHashSet<>();

        // 2. 合并各角色的有效授权，无法下推筛选表达式时跳过含筛选条件的规则
        for (DataScopeAssignment assignment : assignments) {
            if (!isEffective(resource, assignment)) {
                continue;
            }
            boolean hasFilter = hasFilter(assignment);
            if (!allowUnverifiedFilter && hasFilter) {
                continue;
            }
            switch (assignment.type()) {
                case NONE -> {
                    // NONE 不增加允许归属，也不抵消其他角色的有效授权
                }
                case ALL, CUSTOM_FILTER -> {
                    return AllowedOwnership.ALL;
                }
                case ORG -> addAllPresent(organizationIds, user.orgIds());
                case ORG_AND_CHILD -> addAllPresent(organizationTreeRootIds, user.orgIds());
                case CHILD_ORG -> addAllPresent(childOrganizationRootIds, user.orgIds());
                case DEPT -> addAllPresent(departmentIds, user.deptIds());
                case DEPT_AND_CHILD -> addAllPresent(departmentTreeRootIds, user.deptIds());
                case MANAGED_DEPT_AND_CHILD -> addAllPresent(departmentTreeRootIds, user.principalDeptIds());
                case SELF -> addIfPresent(ownerIds, user.userId());
                case SELF_AND_CHILD_ORG -> {
                    addIfPresent(ownerIds, user.userId());
                    addAllPresent(childOrganizationRootIds, user.orgIds());
                }
                case CUSTOM_ORG -> organizationTreeRootIds.addAll(assignment.ids());
                case CUSTOM_DEPT -> departmentTreeRootIds.addAll(assignment.ids());
                case CUSTOM_USER -> customUserIds.addAll(assignment.ids());
            }
        }

        // 3. 按合并后的根节点批量展开子树，不按角色或记录重复查询
        if (!organizationTreeRootIds.isEmpty()) {
            organizationIds.addAll(runtimeProvider.expandOrgIds(organizationTreeRootIds, true));
        }
        if (!childOrganizationRootIds.isEmpty()) {
            organizationIds.addAll(runtimeProvider.expandOrgIds(childOrganizationRootIds, false));
        }
        if (!departmentTreeRootIds.isEmpty()) {
            departmentIds.addAll(runtimeProvider.expandDeptIds(departmentTreeRootIds));
        }

        // 4. 自定义用户仅保留当前租户的有效成员，防止跨租户 ID 扩大授权
        if (!customUserIds.isEmpty()) {
            ownerIds.addAll(runtimeProvider.retainActiveTenantUsers(customUserIds));
        }
        return new AllowedOwnership(false, ownerIds, organizationIds, departmentIds);
    }

    /**
     * 检查范围类型与筛选的组合是否有效，要求与 SQL 编译器一致
     *
     * @param resource   数据资源
     * @param assignment 一条角色授权规则
     * @return {@code boolean} 规则可以参与结构范围合并时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static boolean isEffective(DataResourceMetadata resource, DataScopeAssignment assignment) {
        DataScopeType type = assignment.type();
        if (resource.doesNotSupport(type)) {
            return false;
        }
        boolean hasFilter = hasFilter(assignment);
        if (hasFilter && !type.allowsFilter()) {
            return false;
        }
        return !type.requiresFilter() || hasFilter;
    }

    /**
     * 判断角色规则是否配置了非空筛选表达式
     *
     * @param assignment 角色授权规则
     * @return {@code boolean} 配置有筛选子项时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static boolean hasFilter(DataScopeAssignment assignment) {
        return assignment.filter() != null && ObjectUtils.isNotEmpty(assignment.filter().getChildren());
    }

    /**
     * 收集非空用户 ID，用户 ID 为空时不增加按本人的授权
     *
     * @param target 授权 ID 集合
     * @param id     用户 ID，可为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static void addIfPresent(Set<Long> target, Long id) {
        if (id == null) {
            return;
        }
        target.add(id);
    }

    /**
     * 收集非空 ID，跳过空集合和其中的空值
     *
     * @param target 允许的 ID 集合或子树根节点集合
     * @param ids    候选 ID 集合，可为空或包含空值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static void addAllPresent(Set<Long> target, Collection<Long> ids) {
        if (ids == null) {
            return;
        }
        ids.stream().filter(Objects::nonNull).forEach(target::add);
    }

    /**
     * 合并多角色结构范围后的归属 ID 集合，归属人、组织和部门之间按 OR 匹配
     * <p>
     * 既用于写入前归属预校验，也用于回收站等统一查询视图按原业务资源规则下推 SQL 过滤条件
     *
     * @param unrestricted 是否不限制归属（{@code true} 表示拥有全量结构范围）
     * @param ownerIds     允许的归属人 ID 集合
     * @param orgIds       允许的组织 ID 集合
     * @param deptIds      允许的部门 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public record AllowedOwnership(boolean unrestricted,
                                   Set<Long> ownerIds,
                                   Set<Long> orgIds,
                                   Set<Long> deptIds) {

        /**
         * 不限制归属的全量范围
         */
        public static final AllowedOwnership ALL = new AllowedOwnership(true, Set.of(), Set.of(), Set.of());

        /**
         * 没有任何可见或可写归属的空范围
         */
        public static final AllowedOwnership NONE = new AllowedOwnership(false, Set.of(), Set.of(), Set.of());

        /**
         * 规范化各归属集合为不可变副本
         */
        public AllowedOwnership {
            ownerIds = Set.copyOf(Objects.requireNonNullElse(ownerIds, Set.of()));
            orgIds = Set.copyOf(Objects.requireNonNullElse(orgIds, Set.of()));
            deptIds = Set.copyOf(Objects.requireNonNullElse(deptIds, Set.of()));
        }

        /**
         * 判断当前范围是否无任何有效授权（既非全量，各维度集合也均为空）
         *
         * @return {@code boolean} 无任何有效授权时返回 {@code true}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-05
         */
        public boolean isEmpty() {
            return !unrestricted && ownerIds.isEmpty() && orgIds.isEmpty() && deptIds.isEmpty();
        }

        /**
         * 判断给定归属三元组是否命中当前范围，全量范围直接通过，其余按非空维度取并集
         *
         * @param ownerId 归属人 ID，可为空
         * @param orgId   组织 ID，可为空
         * @param deptId  部门 ID，可为空
         * @return {@code boolean} 任一维度命中或全量放行时返回 {@code true}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-05
         */
        public boolean allows(Long ownerId, Long orgId, Long deptId) {
            return unrestricted
                || contains(ownerIds, ownerId)
                || contains(orgIds, orgId)
                || contains(deptIds, deptId);
        }

        /**
         * 仅匹配非空且已授权的归属 ID，空值不提供该维度的授权
         *
         * @param allowed 允许的归属 ID 集合
         * @param id      待检查的归属 ID，可为空
         * @return {@code boolean} 命中授权集合时返回 {@code true}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-05
         */
        private static boolean contains(Set<Long> allowed, Long id) {
            return id != null && allowed.contains(id);
        }
    }
}
