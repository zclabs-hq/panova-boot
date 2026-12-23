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

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.DataScopeType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.filter.FilterExpression;
import cn.zclabs.panova.infrastructure.datascope.DataScopeAction;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceRegistry;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlCondition;
import cn.zclabs.panova.infrastructure.tablefilter.compile.ResourceFilterCompiler;
import cn.zclabs.panova.modules.system.application.dto.role.SysRoleDataRuleAssignDTO;
import cn.zclabs.panova.modules.system.domain.repository.SysDeptRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysOrgRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantUserRepository;
import com.google.common.base.Suppliers;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.EnumUtils;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 校验角色数据规则的资源、范围和筛选条件，不负责保存或序列化
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Component
@RequiredArgsConstructor
public class DataScopeAssignGuard {

    private final DataResourceRegistry dataResourceRegistry;

    private final ResourceFilterCompiler resourceFilterCompiler;

    private final SysDeptRepository sysDeptRepository;
    private final SysOrgRepository sysOrgRepository;
    private final SysTenantUserRepository sysTenantUserRepository;

    private final RoleAssignGuard roleAssignGuard;

    /**
     * 按提交顺序校验角色数据规则，只在需要比较范围时读取一次操作者规则
     *
     * @param items 数据规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public void validateRules(List<SysRoleDataRuleAssignDTO.Item> items) {
        Set<RoleAssignGuard.ScopeKey> seen = new HashSet<>();
        var operatorRules = Suppliers.memoize(roleAssignGuard::operatorRules);
        for (var item : items) {
            if (!EnumUtils.isValidEnum(DataScopeAction.class, item.getAction())) {
                throw BizException.i18n("system.role-data-rule.action.invalid");
            }
            if (DataScopeType.isUnknownCode(item.getScopeType())) {
                throw BizException.i18n("system.data-scope.assign.type.unsupported");
            }
            DataScopeType type = DataScopeType.fromCode(item.getScopeType());
            if (!seen.add(new RoleAssignGuard.ScopeKey(item.getResourceCode(), item.getAction()))) {
                throw BizException.i18n("system.role-data-rule.duplicate");
            }
            validateResource(item.getResourceCode(), type, item.getScopeIds(), item.getScopeFilter());
            if (type != DataScopeType.NONE) {
                roleAssignGuard.assertScopeNotExceeding(item.getResourceCode(), item.getAction(), type,
                    item.getScopeIds(), operatorRules.get());
            }
        }
    }

    /**
     * 校验单条规则的资源、范围类型、自定义 ID 和筛选条件
     *
     * @param resourceCode 资源编码
     * @param type         范围类型
     * @param ids          自定义 ID
     * @param filter       授权筛选条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private void validateResource(String resourceCode, DataScopeType type, List<Long> ids, FilterExpression.Group filter) {
        // 1. 资源必须已登记且适用于当前工作区
        DataResourceMetadata resource = dataResourceRegistry.findByCode(resourceCode)
            .orElseThrow(() -> BizException.i18n("system.role-data-rule.resource.unknown"));
        if (!resource.supportsWorkspace(UserContextHolder.workspaceType())) {
            throw BizException.i18n("system.role-data-rule.resource.unknown");
        }

        // 2. 自定义 ID 必须属于当前租户，不接收 ID 的范围拒绝多余的 ID
        if (type.requiresCustomIds()) {
            assertCurrentTenantIds(type, ids);
        } else if (ObjectUtils.isNotEmpty(ids)) {
            throw BizException.i18n("system.data-scope.assign.type.no-targets");
        }

        // 3. 按范围类型检查筛选条件，已提交的条件还须通过编译校验
        boolean hasFilter = filter != null && ObjectUtils.isNotEmpty(filter.getChildren());
        if (hasFilter && !type.allowsFilter()) {
            throw BizException.i18n("system.data-scope.assign.type.filter-unsupported");
        }
        if (type.requiresFilter() && !hasFilter) {
            throw BizException.i18n("system.data-scope.assign.filter.required");
        }
        // 编译时仅允许资源声明的字段与归属字段，拒绝无效、空白或仅含常量的条件
        if (hasFilter) {
            SqlCondition compiled = resourceFilterCompiler.validateResourceCondition(resource, filter);
            if (compiled.isNoRows()) {
                throw BizException.i18n("table.filter.scope.condition.valid-required");
            }
        }

        // 4. 资源必须支持本次分配的范围类型
        if (resource.doesNotSupport(type)) {
            throw BizException.i18n("system.data-scope.assign.type.unsupported");
        }
    }

    /**
     * 自定义 ID 必须属于当前租户
     *
     * @param type 范围类型
     * @param ids  提交的 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private void assertCurrentTenantIds(DataScopeType type, List<Long> ids) {
        // 自定义组织、部门、用户必须提交非空且不重复的 ID，并全部属于当前租户
        if (ObjectUtils.isEmpty(ids) || ids.stream().anyMatch(Objects::isNull)) {
            throw BizException.i18n("system.data-scope.assign.targets.required");
        }
        Long tenantId = UserContextHolder.tenantId();
        if (tenantId == null) {
            throw BizException.i18n("system.data-scope.assign.workspace.tenant-required");
        }
        Set<Long> uniqueIds = Set.copyOf(ids);
        if (uniqueIds.size() != ids.size()) {
            throw BizException.i18n("system.data-scope.assign.targets.duplicate");
        }
        int matched = switch (type) {
            case CUSTOM_ORG -> sysOrgRepository.countEnabledByIds(uniqueIds);
            case CUSTOM_DEPT -> sysDeptRepository.countEnabledByIds(uniqueIds);
            case CUSTOM_USER -> sysTenantUserRepository
                .findActiveUserIdsByTenantIdAndUserIds(tenantId, uniqueIds).size();
            default -> 0;
        };
        if (matched != uniqueIds.size()) {
            throw BizException.i18n("system.data-scope.assign.targets.invalid");
        }
    }

}
