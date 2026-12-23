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

package cn.zclabs.panova.modules.system.infrastructure.fieldpermission;

import cn.zclabs.panova.common.context.ScopedThreadLocal;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.web.HttpRequestUtils;
import cn.zclabs.panova.modules.system.api.enums.RoleCode;
import cn.zclabs.panova.modules.system.domain.entity.SysCustomFieldDef;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleFieldRule;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleFieldRuleRepository;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.BooleanUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.function.Supplier;

/**
 * 按字段合并直接角色和岗位角色的限制，固定字段与受控自定义字段共用同一规则
 * 同一请求或导入导出批次内复用结果
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Component
@RequiredArgsConstructor
public class RoleBasedFieldPermissionAuthorizer implements FieldPermissionAuthorizer {

    /**
     * 后台任务没有 HTTP 请求，查询结果只在本批处理期间有效
     */
    private final ScopedThreadLocal<Map<RequestKey, Access>> batchAccess = new ScopedThreadLocal<>();

    private final SysRoleFieldRuleRepository sysRoleFieldRuleRepository;

    private final FieldPermissionCatalog fieldPermissionCatalog;

    @Override
    public <T> T inBatch(Supplier<T> action) {
        return batchAccess.isPresent() || HttpRequestUtils.currentRequest() != null ? action.get()
            : batchAccess.callWith(new HashMap<>(), () -> fieldPermissionCatalog.withBatchDefinitions(action));
    }

    @Override
    public Map<String, FieldPermissionLevel> getResourceLevels(String resourceCode) {
        return access(resourceCode).levels();
    }

    @Override
    public Optional<Set<String>> visibleCustomFieldKeys(String resourceCode) {
        return Optional.of(access(resourceCode).visibleKeys());
    }

    /**
     * 同一批次或请求内共用授权结果，临时切换用户或工作区时重新计算
     *
     * @param resourceCode 字段资源编码
     * @return {@link Access} 字段权限和可见的扩展键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private Access access(String resourceCode) {
        if (StringUtils.isBlank(resourceCode)) {
            return new Access(Map.of(), Set.of());
        }
        if (!UserContextHolder.isPresent()) {
            return loadAccess(resourceCode, List.of());
        }
        UserContext user = UserContextHolder.require();
        List<Long> roleIds = RoleCode.isWorkspaceAdmin(user) ? List.of() : user.roleIds();
        RequestKey key = new RequestKey(user.userId(), UserContextHolder.peekSession(), roleIds, resourceCode);
        Map<RequestKey, Access> cache = batchAccess.isPresent() ? batchAccess.peek()
            : HttpRequestUtils.requestScopedMap(FieldPermissionCatalog.LEVELS_REQUEST_CACHE);
        return cache.computeIfAbsent(key, _ -> loadAccess(resourceCode, roleIds));
    }

    /**
     * 角色规则和可见键基于同一份字段定义计算，停用和未登记的键不进入结果
     *
     * @param resourceCode 字段资源编码
     * @param roleIds      当前角色 ID，内置管理员使用字段默认权限
     * @return {@link Access} 当前用户可见的字段及权限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private Access loadAccess(String resourceCode, List<Long> roleIds) {
        var resource = fieldPermissionCatalog.findEffectiveResource(resourceCode).orElse(null);
        if (resource == null) {
            return new Access(Map.of(), Set.of());
        }
        List<Long> ids = roleIds.stream().distinct().sorted().toList();
        List<SysRoleFieldRule> rules = ids.isEmpty() ? List.of()
            : sysRoleFieldRuleRepository.findByRoleIdsAndResource(ids, resourceCode);
        Map<String, FieldPermissionLevel> levels = rules.isEmpty() ? resource.defaultLevels()
            : mergeLevels(resource.defaultLevels(), rules);
        Set<String> visible = new LinkedHashSet<>();
        for (SysCustomFieldDef def : resource.enabledDefs()) {
            FieldPermissionLevel level = levels.get(CUSTOM_FIELD_PREFIX + def.getFieldKey());
            if (!BooleanUtils.isTrue(def.getPermissionControlled())
                || level == FieldPermissionLevel.EDITABLE || level == FieldPermissionLevel.READ_ONLY) {
                visible.add(def.getFieldKey());
            }
        }
        return new Access(levels, Collections.unmodifiableSet(visible));
    }

    /**
     * 同一次读取产生的授权结果
     *
     * @param levels      固定字段及受控自定义字段的权限
     * @param visibleKeys 当前可见的自定义字段原始键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private record Access(Map<String, FieldPermissionLevel> levels, Set<String> visibleKeys) {
    }

    /**
     * 只对当前目录里的字段应用角色限制，未配置的角色不参与合并
     *
     * @param defaults 字段默认权限，也是业务允许的权限上限
     * @param rules    当前用户各角色的字段规则
     * @return {@link Map} 每个受控字段的生效权限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static Map<String, FieldPermissionLevel> mergeLevels(Map<String, FieldPermissionLevel> defaults,
                                                                 List<SysRoleFieldRule> rules) {
        Map<String, FieldPermissionLevel> merged = new HashMap<>(defaults);
        for (SysRoleFieldRule rule : rules) {
            merged.computeIfPresent(rule.getFieldKey(),
                (_, current) -> current.stricter(FieldPermissionLevel.fromCode(rule.getPermissionLevel())));
        }
        return Map.copyOf(merged);
    }

    /**
     * 同一请求可临时切换身份，按实际会话和不可变角色列表区分查询结果
     *
     * @param userId       当前用户 ID
     * @param session      当前工作区会话
     * @param roleIds      当前角色 ID 列表
     * @param resourceCode 字段资源编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private record RequestKey(Long userId, UserContext.Session session, List<Long> roleIds, String resourceCode) {
    }
}
