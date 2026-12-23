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

package cn.zclabs.panova.modules.system.infrastructure.datascope;

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.DataScopeType;
import cn.zclabs.panova.common.filter.FilterExpression;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.datascope.DataScopeAction;
import cn.zclabs.panova.infrastructure.datascope.DataScopeRuntimeProvider;
import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeAssignment;
import cn.zclabs.panova.infrastructure.web.HttpRequestUtils;
import cn.zclabs.panova.modules.system.api.enums.RoleCode;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleDataRule;
import cn.zclabs.panova.modules.system.domain.repository.SysDeptRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysOrgRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantUserRepository;
import cn.zclabs.panova.modules.system.infrastructure.cache.DataScopeRuleCache;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.function.Function;

/**
 * 从角色数据规则和当前租户组织结构中读取运行时范围
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Component
@RequiredArgsConstructor
public class SysDataScopeRuntimeProvider implements DataScopeRuntimeProvider {

    /**
     * 当前请求保存资源规则的属性名
     */
    private static final String REQUEST_CACHE = SysDataScopeRuntimeProvider.class.getName() + ".ASSIGNMENTS";

    /**
     * 当前请求保存组织、部门子树和有效成员的属性名
     */
    private static final String REQUEST_EXPANSION_CACHE = SysDataScopeRuntimeProvider.class.getName() + ".EXPANSIONS";

    /**
     * 平台管理员和租户管理员在各自工作区的内置读写范围，不依赖角色数据规则表
     */
    private static final List<DataScopeAssignment> BUILTIN_ADMIN_SCOPE = List.of(
        new DataScopeAssignment(DataScopeType.ALL, List.of(), null));

    private final DataScopeRuleCache dataScopeRuleCache;

    private final SysDeptRepository sysDeptRepository;
    private final SysOrgRepository sysOrgRepository;
    private final SysTenantUserRepository sysTenantUserRepository;

    @Override
    public List<DataScopeAssignment> listAssignments(String resourceCode, DataScopeAction action) {
        // 1. 缺少资源、操作类型或用户身份时不授予数据范围
        if (StringUtils.isBlank(resourceCode) || action == null || !UserContextHolder.isPresent()) {
            return List.of();
        }
        var user = UserContextHolder.require();
        var tenant = UserContextHolder.peekSession();

        // 2. 平台管理员只在平台后台、租户管理员只在本租户享有内置范围
        // 角色编码按当前工作区解析，租户隔离和资源工作区检查仍由统一读写组件执行
        if (RoleCode.isWorkspaceAdmin(user.roleCodes(), tenant)) {
            return BUILTIN_ADMIN_SCOPE;
        }

        // 3. 普通用户按角色读取规则，没有角色时不授予数据范围
        List<Long> roleIds = user.roleIds();
        if (ObjectUtils.isEmpty(roleIds)) {
            return List.of();
        }

        // 4. 请求内缓存同时区分用户、工作区、角色、操作和资源，身份变化后不能沿用旧规则
        String workspace = tenant == null ? "UNBOUND" : "%s:%s".formatted(tenant.contextType(), tenant.tenantId());
        String cacheKey = "%d|%s|%s|%s|%d:%s".formatted(
            user.userId(), workspace, roleIds, action.name(), resourceCode.length(), resourceCode);
        Map<String, List<DataScopeAssignment>> requestCache = HttpRequestUtils.requestScopedMap(REQUEST_CACHE);
        List<DataScopeAssignment> cached = requestCache.get(cacheKey);
        if (cached != null) {
            return cached;
        }

        List<DataScopeAssignment> assignments = dataScopeRuleCache.list(roleIds, resourceCode, action.name()).stream()
            .map(this::toAssignment)
            .toList();
        requestCache.put(cacheKey, assignments);
        return assignments;
    }

    @Override
    public Set<Long> expandOrgIds(Collection<Long> rootIds, boolean includeSelf) {
        return cachedExpansion(ExpansionKind.ORG, rootIds, includeSelf,
            roots -> sysOrgRepository.findEnabledSubtreeIds(roots, includeSelf, true));
    }

    @Override
    public Set<Long> expandDeptIds(Collection<Long> rootIds) {
        return cachedExpansion(ExpansionKind.DEPT, rootIds, true,
            roots -> sysDeptRepository.findEnabledSubtreeIds(roots, true, true));
    }

    @Override
    public Set<Long> retainActiveTenantUsers(Collection<Long> userIds) {
        Long tenantId = UserContextHolder.tenantId();
        if (tenantId == null || ObjectUtils.isEmpty(userIds)) {
            return Set.of();
        }
        return cachedExpansion(ExpansionKind.TENANT_USER, userIds, false, ids -> new LinkedHashSet<>(
            sysTenantUserRepository.findActiveUserIdsByTenantIdAndUserIds(tenantId, ids)));
    }

    /**
     * 请求内复用子树和成员查询；同一请求的列表、计数、写入校验和保存后复查只查询一次
     * <p>
     * 用户归属快照本身按请求建立，请求内复用不会比快照更旧；跨请求不缓存，组织调整后下个请求即生效
     *
     * @param kind        展开类型
     * @param ids         起点或候选 ID
     * @param includeSelf 是否包含起点自身
     * @param loader      未命中时的查询
     * @return {@link Set} 展开结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private Set<Long> cachedExpansion(ExpansionKind kind, Collection<Long> ids, boolean includeSelf,
                                      Function<Collection<Long>, Set<Long>> loader) {
        List<Long> normalized = ObjectUtils.isEmpty(ids) ? List.of()
            : ids.stream().filter(Objects::nonNull).distinct().sorted().toList();
        if (normalized.isEmpty()) {
            return Set.of();
        }
        var tenant = UserContextHolder.peekSession();
        String workspace = tenant == null ? "UNBOUND" : "%s:%s".formatted(tenant.contextType(), tenant.tenantId());
        ExpansionKey key = new ExpansionKey(kind, workspace, normalized, includeSelf);
        Map<ExpansionKey, Set<Long>> cache = HttpRequestUtils.requestScopedMap(REQUEST_EXPANSION_CACHE);
        Set<Long> cached = cache.get(key);
        if (cached != null) {
            return cached;
        }
        Set<Long> loaded = Set.copyOf(loader.apply(normalized));
        cache.put(key, loaded);
        return loaded;
    }

    /**
     * 把角色菜单行转换为编译器使用的角色分支，损坏 JSON 返回 {@code NONE}
     *
     * @param rule 角色数据规则
     * @return {@link DataScopeAssignment} 范围
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private DataScopeAssignment toAssignment(SysRoleDataRule rule) {
        // 1. 先解析范围类型和自定义 ID，格式错误的数组按 NONE 处理，避免运行时扩大可见范围
        DataScopeType type = DataScopeType.fromCode(rule.getScopeType());
        String idsJson = rule.getScopeIds();
        List<Long> ids = List.of();
        if (StringUtils.isNotBlank(idsJson)) {
            var parsedIds = JsonUtils.parseLongArray(idsJson);
            if (parsedIds.isEmpty()) {
                // 格式错误时收窄为 NONE，禁止扩大范围
                return new DataScopeAssignment(DataScopeType.NONE, List.of(), null);
            }
            ids = parsedIds.get();
        }

        // 2. 再解析授权筛选，只有分组节点才进入编译器，规则节点或格式错误的 JSON 均按 NONE 处理
        FilterExpression expression = JsonUtils.fromJson(rule.getScopeFilter(), FilterExpression.class);
        if (StringUtils.isNotBlank(rule.getScopeFilter()) && expression == null) {
            return new DataScopeAssignment(DataScopeType.NONE, List.of(), null);
        }
        FilterExpression.Group filter = expression instanceof FilterExpression.Group group ? group : null;
        if (expression != null && filter == null) {
            return new DataScopeAssignment(DataScopeType.NONE, List.of(), null);
        }

        // 3. 组装规范化的运行时分支，空 ID 已由 DataScopeAssignment 归一为不可变列表
        return new DataScopeAssignment(type, ids, filter);
    }

    /**
     * 请求内复用的展开类型
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private enum ExpansionKind {
        /**
         * 组织子树
         */
        ORG,
        /**
         * 部门子树
         */
        DEPT,
        /**
         * 当前租户有效成员
         */
        TENANT_USER
    }

    /**
     * 展开结果的请求内缓存键
     *
     * @param kind        展开类型
     * @param workspace   工作区与租户
     * @param ids         已去重排序的起点或候选 ID
     * @param includeSelf 是否包含起点自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private record ExpansionKey(ExpansionKind kind, String workspace, List<Long> ids, boolean includeSelf) {
    }
}
