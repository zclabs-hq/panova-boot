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

package cn.zclabs.panova.modules.system.application.guard;

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.DataScopeType;
import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.datascope.DataScopeRuntimeProvider;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionRegistry;
import cn.zclabs.panova.modules.system.api.enums.RoleCode;
import cn.zclabs.panova.modules.system.domain.entity.SysRole;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleDataRule;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleFieldRule;
import cn.zclabs.panova.modules.system.domain.repository.*;
import cn.zclabs.panova.modules.system.infrastructure.fieldpermission.FieldPermissionCatalog;
import com.google.common.base.Suppliers;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 校验操作者可分配的角色、菜单和数据范围
 * <p>
 * 本工作区的内置管理员免做菜单和角色数据范围比较，分配内置管理员角色仍须持有对应角色编码
 * 非内置管理员调整自己持有的普通角色时拒绝，角色和菜单的工作区归属由调用方校验
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RoleAssignGuard {

    private final SysMenuRepository sysMenuRepository;
    private final SysRoleRepository sysRoleRepository;
    private final SysRoleMenuRepository sysRoleMenuRepository;
    private final SysRoleDataRuleRepository sysRoleDataRuleRepository;
    private final SysRoleFieldRuleRepository sysRoleFieldRuleRepository;

    private final DataScopeRuntimeProvider dataScopeRuntimeProvider;

    private final FieldPermissionAuthorizer fieldPermissionAuthorizer;
    private final FieldPermissionCatalog fieldPermissionCatalog;

    /**
     * 校验提交的菜单都在操作者自己已获授的菜单内；本工作区的内置管理员不受限
     *
     * @param desiredMenuIds 准备授予角色的菜单 ID 集合，目录节点由调用方先过滤
     * @throws BizException 含超出操作者范围的菜单时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public void assertMenusAssignable(Collection<Long> desiredMenuIds) {
        if (ObjectUtils.isEmpty(desiredMenuIds) || isWorkspaceAdmin()) {
            return;
        }

        Set<Long> granted = assignableMenuIds();
        Set<Long> outOfScope = desiredMenuIds.stream().filter(Objects::nonNull)
            .filter(menuId -> !granted.contains(menuId)).collect(Collectors.toSet());
        if (outOfScope.isEmpty()) {
            return;
        }

        UserContext.Session session = UserContextHolder.session();
        log.warn("角色菜单授权超出操作者范围: contextType={}, tenantId={}, outOfScopeMenuIds={}",
            session.contextType(), session.tenantId(), outOfScope);
        throw BizException.i18n(ResultCode.API_PERMISSION_DENIED, "system.role-menu.assign.exceed");
    }

    /**
     * 校验目标角色的授权调整在操作者权限范围内
     * <p>
     * 目标角色是当前工作区的内置管理员角色时跳过此项校验
     * 其他角色先检查操作者是否可以修改，再比较菜单与当前数据规则的范围
     *
     * @param roleId         目标角色 ID
     * @param desiredMenuIds 本次提交的菜单 ID 集合，空集合表示清空可授权菜单，传 {@code null} 时校验角色现有菜单
     * @return {@link Optional} 操作者可调整的菜单范围，空值表示不限制
     * @throws BizException 角色不可用、操作者无权调整该角色或超出可授范围时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public Optional<Set<Long>> assertRoleAdjustable(Long roleId, Collection<Long> desiredMenuIds) {
        // 1. 查找目标角色，当前工作区的内置管理员角色跳过此项校验
        SysRole role = requireRole(roleId);
        if (isBuiltinAdminRole(role)) {
            return findAssignableMenuScope();
        }

        // 2. 检查操作者能否调整该角色，再比较菜单和角色当前数据规则
        assertNotHeldRole(roleId);
        return assertRolesAssignable(List.of(role), desiredMenuIds);
    }

    /**
     * 校验提交的角色是否可由操作者分配，内置管理员角色要求操作者持有对应角色编码
     *
     * @param roleIds 准备绑定到岗位或用户的角色 ID 集合
     * @throws BizException 任一角色不可用或超出操作者可分配范围时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public void assertRolesAssignable(Collection<Long> roleIds) {
        if (ObjectUtils.isEmpty(roleIds)) {
            return;
        }
        // 1. 确认角色存在，分配内置管理员角色时核对操作者的角色编码
        List<SysRole> roles = requireRoles(roleIds);
        assertBuiltinRolesHeldByCurrentUser(roles);

        // 2. 对普通角色比较已授菜单和数据范围
        List<SysRole> ordinary = roles.stream().filter(role -> !isBuiltinAdminRole(role)).toList();
        assertRolesAssignable(ordinary, null);
    }

    /**
     * 当前工作区的内置管理员以外，操作者不能借调整角色授权变更自己持有的权限
     *
     * @param roleId 目标角色 ID
     * @throws BizException 目标角色在操作者角色集内且操作者不是本工作区内置管理员时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public void assertNotHeldRole(Long roleId) {
        if (roleId == null || isWorkspaceAdmin()) {
            return;
        }
        UserContext user = UserContextHolder.require();
        if (ObjectUtils.isNotEmpty(user.roleIds()) && user.roleIds().contains(roleId)) {
            log.warn("非管理员改动自己持有的角色被拒绝: userId={}, tenantId={}, roleId={}",
                user.userId(), UserContextHolder.tenantId(), roleId);
            throw BizException.i18n(ResultCode.API_PERMISSION_DENIED, "system.role.assign.held-role");
        }
    }

    /**
     * 校验提交的数据范围不宽于操作者在同一资源和操作上的范围
     * <p>
     * 平台后台和租户管理员免做比较；其他操作者须持有角色，且提交的范围须由同一资源和操作的已有规则覆盖
     * 此项比较将 {@code ALL} 和 {@code CUSTOM_FILTER} 均视为不限范围
     *
     * @param resourceCode  资源编码
     * @param action        规则操作名（{@code READ} 或 {@code WRITE}）
     * @param type          提交的范围类型
     * @param ids           指定组织、部门或用户的 ID，仅自定义 ID 范围使用
     * @param operatorRules 当前操作者在本次授权中的规则
     * @throws BizException 操作者无角色或提交范围超出已有规则时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    void assertScopeNotExceeding(String resourceCode, String action, DataScopeType type, List<Long> ids,
                                 Map<ScopeKey, List<SysRoleDataRule>> operatorRules) {
        if (type == null || type == DataScopeType.NONE) {
            return;
        }

        // 1. 平台后台和租户管理员免做比较，其他操作者须持有角色
        UserContext user = UserContextHolder.require();
        UserContext.Session session = UserContextHolder.session();
        if (session.isPlatform() || RoleCode.containsTenantAdmin(user.roleCodes())) {
            return;
        }
        if (ObjectUtils.isEmpty(user.roleIds())) {
            log.warn("无角色用户提交数据规则被拒绝: userId={}, tenantId={}, resource={}",
                user.userId(), session.tenantId(), resourceCode);
            throw BizException.i18n(ResultCode.API_PERMISSION_DENIED, "system.data-scope.assign.exceed");
        }

        // 2. 合并操作者在同一资源和操作上的规则，检查提交范围是否包含这些规则未覆盖的 ID
        Set<Long> allowed = coveredIds(user, operatorRules.getOrDefault(new ScopeKey(resourceCode, action), List.of()));
        Set<Long> submitted = expandIds(type, ids, user);
        Set<Long> uncovered = subtract(submitted, allowed);
        if (!uncovered.isEmpty()) {
            log.warn("数据范围超出操作者范围: userId={}, tenantId={}, resource={}, type={}, uncoveredCount={}",
                user.userId(), session.tenantId(), resourceCode, type, uncovered.size());
            throw BizException.i18n(ResultCode.API_PERMISSION_DENIED, "system.data-scope.assign.exceed");
        }
    }

    /**
     * 校验角色集合的菜单和数据范围都在操作者可授范围内；内置管理员角色由调用方剔除
     *
     * @param ordinaryRoles  非内置管理员角色
     * @param desiredMenuIds 待授权的菜单 ID 集合，传 {@code null} 时校验角色现有菜单
     * @return {@link Optional} 本次已核验的操作者菜单范围
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private Optional<Set<Long>> assertRolesAssignable(List<SysRole> ordinaryRoles, Collection<Long> desiredMenuIds) {
        if (ordinaryRoles.isEmpty() || isWorkspaceAdmin()) {
            return Optional.empty();
        }

        // 1. 校验本次提交的菜单，仅在未传入菜单集合时读取角色现有授权
        Set<Long> grantedMenuIds = assignableMenuIds();
        Set<Long> menuIds = desiredMenuIds != null
            ? desiredMenuIds.stream().filter(Objects::nonNull).collect(Collectors.toSet())
            : sysRoleMenuRepository.findMenuIdsByRoleIds(ordinaryRoles.stream().map(SysRole::getId).toList());
        Set<Long> outOfScope = menuIds.stream().filter(menuId -> !grantedMenuIds.contains(menuId))
            .collect(Collectors.toSet());
        if (!outOfScope.isEmpty()) {
            log.warn("角色授权菜单超出操作者范围: roleIds={}, outOfScopeMenuIds={}",
                ordinaryRoles.stream().map(SysRole::getId).toList(), outOfScope);
            throw BizException.i18n(ResultCode.API_PERMISSION_DENIED, "system.role-menu.assign.exceed");
        }

        // 2. 角色的现有数据规则也须在操作者可授范围内
        assertRoleScopesAssignable(ordinaryRoles);

        // 3. 角色的字段权限配置也须不超过操作者自身生效级别
        assertRoleFieldRulesAssignable(ordinaryRoles);
        return Optional.of(grantedMenuIds);
    }

    /**
     * 校验待分配角色在全部字段权限资源上的生效级别均不超过操作者自身生效级别
     *
     * @param roles 待分配的角色列表
     * @throws BizException 任一角色在任一字段上的生效级别超过操作者自身级别时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private void assertRoleFieldRulesAssignable(List<SysRole> roles) {
        List<FieldPermissionRegistry.ResourceMetadata> resources = fieldPermissionCatalog.loadEffectiveResourcesDirect().stream()
            .map(FieldPermissionCatalog.EffectiveResource::metadata)
            .toList();
        if (resources.isEmpty()) {
            return;
        }
        List<Long> roleIds = roles.stream().map(SysRole::getId).toList();
        List<SysRoleFieldRule> rules = sysRoleFieldRuleRepository.findByRoleIds(roleIds);
        Map<Long, Map<String, Map<String, FieldPermissionLevel>>> byRoleResourceField = new HashMap<>();
        for (SysRoleFieldRule rule : rules) {
            byRoleResourceField
                .computeIfAbsent(rule.getRoleId(), ignored -> new HashMap<>())
                .computeIfAbsent(rule.getResourceCode(), ignored -> new HashMap<>())
                .put(rule.getFieldKey(), FieldPermissionLevel.fromCode(rule.getPermissionLevel()));
        }
        for (FieldPermissionRegistry.ResourceMetadata resource : resources) {
            Map<String, FieldPermissionLevel> holderLevels = fieldPermissionAuthorizer
                .getResourceLevels(resource.resourceCode());
            for (SysRole role : roles) {
                Map<String, FieldPermissionLevel> targetLevels = byRoleResourceField
                    .getOrDefault(role.getId(), Map.of())
                    .getOrDefault(resource.resourceCode(), Map.of());
                assertResourceLevelsWithinHolder(resource, targetLevels, holderLevels, role.getId());
            }
        }
    }

    /**
     * 校验单个资源下目标角色或待保存规则的生效字段权限均不超过操作者自身生效级别（未配置字段按默认可编辑或只读计算）
     *
     * @param resource     字段权限资源元数据
     * @param targetLevels 目标角色在该资源下显式配置或待保存的字段级别映射
     * @param holderLevels 操作者自身在该资源下的生效字段级别映射
     * @param roleId       目标角色 ID
     * @throws BizException 任一字段的目标生效级别超过操作者自身生效级别时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public static void assertResourceLevelsWithinHolder(FieldPermissionRegistry.ResourceMetadata resource,
                                                        Map<String, FieldPermissionLevel> targetLevels,
                                                        Map<String, FieldPermissionLevel> holderLevels,
                                                        Long roleId) {
        Map<String, FieldPermissionLevel> safeTargetLevels = Objects.requireNonNullElse(targetLevels, Map.of());
        Map<String, FieldPermissionLevel> safeHolderLevels = Objects.requireNonNullElse(holderLevels, Map.of());
        for (FieldPermissionRegistry.FieldMetadata field : resource.fields()) {
            FieldPermissionLevel defaultLevel = field.defaultLevel();
            FieldPermissionLevel targetLevel = Objects.requireNonNullElse(
                safeTargetLevels.get(field.fieldKey()), defaultLevel);
            FieldPermissionLevel holderLevel = Objects.requireNonNullElse(
                safeHolderLevels.get(field.fieldKey()), defaultLevel);
            if (targetLevel.stricter(holderLevel) != targetLevel) {
                log.warn("角色字段权限超出操作者自身范围: roleId={}, resource={}, field={}, targetLevel={}, holderLevel={}",
                    roleId, resource.resourceCode(), field.fieldKey(), targetLevel, holderLevel);
                throw BizException.i18n(ResultCode.API_PERMISSION_DENIED, "system.role-field-rule.exceeds-holder");
            }
        }
    }

    /**
     * 按操作者的归属信息展开角色当前的数据规则，与操作者在同一资源和操作上的范围比较
     *
     * @param roles 待分配的角色
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private void assertRoleScopesAssignable(List<SysRole> roles) {
        // 1. 查询目标角色的现有数据规则
        List<SysRoleDataRule> rules = sysRoleDataRuleRepository
            .findByRoleIds(roles.stream().map(SysRole::getId).toList());
        if (rules.isEmpty()) {
            return;
        }

        // 2. 按资源和操作缓存操作者可授范围，逐条校验角色规则是否越界
        UserContext user = UserContextHolder.require();
        var operatorRules = Suppliers.memoize(() -> groupRules(user));
        Map<ScopeKey, Optional<Set<Long>>> allowedByKey = new HashMap<>();
        for (SysRoleDataRule rule : rules) {
            DataScopeType type = DataScopeType.fromCode(rule.getScopeType());
            if (type == DataScopeType.NONE) {
                continue;
            }
            ScopeKey key = new ScopeKey(rule.getResourceCode(), rule.getAction());
            Set<Long> allowed = allowedByKey
                .computeIfAbsent(key, k -> Optional.ofNullable(coveredIds(user, operatorRules.get().getOrDefault(k, List.of()))))
                .orElse(null);

            Set<Long> covered = expandIds(type, parseIds(rule.getScopeIds()), user);
            Set<Long> uncovered = subtract(covered, allowed);
            if (!uncovered.isEmpty()) {
                log.warn("角色数据范围超出操作者范围: roleId={}, resource={}, type={}, uncoveredCount={}",
                    rule.getRoleId(), rule.getResourceCode(), type, uncovered.size());
                throw BizException.i18n(ResultCode.API_PERMISSION_DENIED, "system.role.assign.scope-exceed");
            }
        }
    }

    /**
     * 校验内置管理员角色只能由持有同名角色的人分配
     *
     * @param roles 提交的角色
     * @throws BizException 含内置管理员角色而操作者未持有同名角色时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private void assertBuiltinRolesHeldByCurrentUser(List<SysRole> roles) {
        Set<String> adminCodes = roles.stream().map(SysRole::getCode)
            .filter(code -> RoleCode.PLATFORM_ADMIN.getCode().equals(code)
                || RoleCode.TENANT_ADMIN.getCode().equals(code))
            .collect(Collectors.toSet());
        if (adminCodes.isEmpty()) {
            return;
        }

        List<String> heldCodes = UserContextHolder.require().roleCodes();
        Set<String> denied = adminCodes.stream()
            .filter(code -> ObjectUtils.isEmpty(heldCodes) || !heldCodes.contains(code))
            .collect(Collectors.toSet());
        if (denied.isEmpty()) {
            return;
        }

        log.warn("内置管理员角色分配被拒绝: userId={}, tenantId={}, deniedRoleCodes={}",
            UserContextHolder.require().userId(), UserContextHolder.tenantId(), denied);
        throw BizException.i18n(ResultCode.API_PERMISSION_DENIED, "system.role.assign.builtin-forbidden");
    }

    /**
     * 按当前工作区匹配角色编码，平台后台匹配平台管理员，租户工作区匹配租户管理员
     *
     * @param role 角色
     * @return {@code boolean} 平台后台判断是否平台管理员，租户工作区判断是否租户管理员
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private boolean isBuiltinAdminRole(SysRole role) {
        UserContext.Session session = UserContextHolder.session();
        if (session.isPlatform()) {
            return RoleCode.PLATFORM_ADMIN.getCode().equals(role.getCode());
        }
        return RoleCode.TENANT_ADMIN.getCode().equals(role.getCode());
    }

    /**
     * 返回操作者可授出的菜单 ID，供授权页筛选菜单和保存时保留其他授权
     *
     * @return {@link Optional} 可授出的菜单 ID；本工作区的内置管理员返回 {@link Optional#empty()}，表示无需按操作者菜单筛选
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public Optional<Set<Long>> findAssignableMenuScope() {
        if (isWorkspaceAdmin()) {
            return Optional.empty();
        }
        return Optional.of(assignableMenuIds());
    }

    /**
     * 判断操作者是否为当前工作区的内置管理员
     *
     * @return {@code boolean} 平台后台按平台管理员、租户工作区按租户管理员判断
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private boolean isWorkspaceAdmin() {
        return RoleCode.isWorkspaceAdmin(UserContextHolder.require().roleCodes(), UserContextHolder.session());
    }

    /**
     * 查询操作者获授的启用菜单，角色来源包括直接绑定和岗位继承
     *
     * @return {@link Set} 菜单 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private Set<Long> assignableMenuIds() {
        UserContext user = UserContextHolder.require();
        return sysMenuRepository.findMenuIdsByUserId(user.userId());
    }

    /**
     * 保存数据规则时一次读取操作者的全部规则，平台后台和租户管理员沿用原有豁免
     *
     * @return {@link Map} 按资源和操作分组的规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    Map<ScopeKey, List<SysRoleDataRule>> operatorRules() {
        UserContext user = UserContextHolder.require();
        return UserContextHolder.session().isPlatform() || RoleCode.containsTenantAdmin(user.roleCodes())
            ? Map.of() : groupRules(user);
    }

    /**
     * 角色分配和规则编辑共用查询，角色分配仍校验平台普通用户
     *
     * @param user 操作者
     * @return {@link Map} 按资源和操作分组的规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private Map<ScopeKey, List<SysRoleDataRule>> groupRules(UserContext user) {
        return sysRoleDataRuleRepository.findByRoleIds(user.roleIds()).stream()
            .collect(Collectors.groupingBy(rule -> new ScopeKey(rule.getResourceCode(), rule.getAction())));
    }

    /**
     * 合并操作者在指定资源和操作上的规则，展开其中的组织、部门或用户 ID
     *
     * @param user  操作者上下文
     * @param rules 同一资源和操作的规则
     * @return {@link Set} 任一规则为 ALL 或 CUSTOM_FILTER 时返回 null，按不限范围比较
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private Set<Long> coveredIds(UserContext user, List<SysRoleDataRule> rules) {
        if (rules.isEmpty()) {
            return Set.of();
        }

        boolean unlimited = rules.stream()
            .map(rule -> DataScopeType.fromCode(rule.getScopeType()))
            .anyMatch(type -> type == DataScopeType.ALL || type == DataScopeType.CUSTOM_FILTER);
        if (unlimited) {
            return null;
        }

        return rules.stream()
            .filter(rule -> DataScopeType.fromCode(rule.getScopeType()) != DataScopeType.NONE)
            .flatMap(rule -> expandIds(DataScopeType.fromCode(rule.getScopeType()), parseIds(rule.getScopeIds()), user)
                .stream())
            .collect(Collectors.toSet());
    }

    /**
     * 按范围类型展开规则覆盖的 ID 集合
     *
     * @param type 范围类型
     * @param ids  自定义 ID
     * @param user 提供组织、部门和用户 ID 的操作者上下文
     * @return {@link Set} 展开后的 ID；{@code ALL} 与 {@code CUSTOM_FILTER} 返回 {@code null}，按不限范围比较
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private Set<Long> expandIds(DataScopeType type, List<Long> ids, UserContext user) {
        return switch (type) {
            case ALL, CUSTOM_FILTER -> null;
            case ORG -> Set.copyOf(user.orgIds());
            case ORG_AND_CHILD -> dataScopeRuntimeProvider.expandOrgIds(user.orgIds(), true);
            case CHILD_ORG -> dataScopeRuntimeProvider.expandOrgIds(user.orgIds(), false);
            case DEPT -> Set.copyOf(user.deptIds());
            case DEPT_AND_CHILD -> dataScopeRuntimeProvider.expandDeptIds(user.deptIds());
            case MANAGED_DEPT_AND_CHILD -> dataScopeRuntimeProvider.expandDeptIds(user.principalDeptIds());
            case SELF -> Set.of(user.userId());
            case SELF_AND_CHILD_ORG -> selfAndChildOrgIds(user);
            case CUSTOM_ORG -> dataScopeRuntimeProvider.expandOrgIds(ids, true);
            case CUSTOM_DEPT -> dataScopeRuntimeProvider.expandDeptIds(ids);
            case CUSTOM_USER -> dataScopeRuntimeProvider.retainActiveTenantUsers(ids);
            default -> Set.of();
        };
    }

    /**
     * 为 {@link DataScopeType#SELF_AND_CHILD_ORG} 的范围比较合并本人 ID 与下级组织 ID
     *
     * @param user 操作者上下文
     * @return {@link Set} 本人 ID 与下级组织 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private Set<Long> selfAndChildOrgIds(UserContext user) {
        Set<Long> result = new HashSet<>(dataScopeRuntimeProvider.expandOrgIds(user.orgIds(), false));
        result.add(user.userId());
        return result;
    }

    /**
     * 找出超出可授范围的 ID；可授范围不限时能覆盖任意提交范围
     * 有限范围无法覆盖不限范围，此时返回含占位值的集合
     *
     * @param submitted 提交的 ID 集合，{@code null} 表示不限范围
     * @param allowed   可授的 ID 集合，{@code null} 表示不限范围
     * @return {@link Set} 超出范围的 ID 或占位值，为空表示提交范围已被覆盖
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static Set<Long> subtract(Set<Long> submitted, Set<Long> allowed) {
        if (allowed == null || submitted != null && submitted.isEmpty()) {
            return Set.of();
        }
        if (submitted == null) {
            // 不限范围无法列出超出的 ID，用占位值表示范围比较失败
            return Set.of(-1L);
        }
        return submitted.stream().filter(id -> !allowed.contains(id)).collect(Collectors.toSet());
    }

    /**
     * 按 ID 加载角色，缺失时统一按角色不可用处理
     *
     * @param roleId 角色 ID
     * @return {@link SysRole} 角色实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private SysRole requireRole(Long roleId) {
        SysRole role = sysRoleRepository.findById(roleId);
        if (role == null) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "system.role.unavailable");
        }
        return role;
    }

    /**
     * 按非空角色 ID 去重后批量查询，任一角色未查到时按角色不可用处理
     *
     * @param roleIds 角色 ID 集合
     * @return {@link List} 角色实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private List<SysRole> requireRoles(Collection<Long> roleIds) {
        List<Long> distinct = roleIds.stream().filter(Objects::nonNull).distinct().toList();
        List<SysRole> roles = sysRoleRepository.findByIds(distinct);
        if (roles.size() != distinct.size()) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "system.role.unavailable");
        }
        return roles;
    }

    /**
     * 解析 JSONB 存储的范围 ID 数组，未存值或解析失败时返回空列表
     *
     * @param json JSON 字符串
     * @return {@link List} ID 列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static List<Long> parseIds(String json) {
        if (StringUtils.isBlank(json)) {
            return List.of();
        }
        return JsonUtils.parseLongArray(json).orElse(List.of());
    }

    /**
     * 资源编码与操作名组成的比较键
     *
     * @param resourceCode 资源编码
     * @param action       操作名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    record ScopeKey(String resourceCode, String action) {
    }

}
