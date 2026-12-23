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

package cn.zclabs.panova.modules.system.application.service;

import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionRegistry;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.modules.system.api.enums.RoleCode;
import cn.zclabs.panova.modules.system.application.dto.role.SysRoleFieldRuleAssignDTO;
import cn.zclabs.panova.modules.system.application.guard.RoleAssignGuard;
import cn.zclabs.panova.modules.system.controller.vo.role.SysFieldResourceVO;
import cn.zclabs.panova.modules.system.controller.vo.role.SysRoleFieldRuleListVO;
import cn.zclabs.panova.modules.system.controller.vo.role.SysRoleFieldRuleVO;
import cn.zclabs.panova.modules.system.domain.entity.SysCustomFieldDef;
import cn.zclabs.panova.modules.system.domain.entity.SysRole;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleFieldRule;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleFieldRuleRepository;
import cn.zclabs.panova.modules.system.infrastructure.fieldpermission.FieldPermissionCatalog;
import com.google.common.collect.Maps;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 角色字段级权限规则应用服务
 * <p>
 * 授权目录由静态受控字段与当前租户已启用且开启字段权限的自定义字段组成；
 * 写入在 {@code SERIALIZABLE} 事务内核对角色版本与完整动态目录快照，仅替换当前可维护范围，保留停用字段原有规则
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Service
@RequiredArgsConstructor
public class SysRoleFieldRuleService {

    private final FieldPermissionCatalog fieldPermissionCatalog;

    private final OperationLogRecorder operationLog;

    private final SysRoleFieldRuleRepository sysRoleFieldRuleRepository;

    private final SysRoleService sysRoleService;

    private final FieldPermissionAuthorizer fieldPermissionAuthorizer;
    private final RoleAssignGuard roleAssignGuard;

    /**
     * 返回当前工作区可配置的全部字段级权限资源（含当前租户已启用的受控自定义字段）
     *
     * @return {@link List} 字段权限资源列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public List<SysFieldResourceVO> listResources() {
        return fieldPermissionCatalog.loadEffectiveResourcesDirect().stream()
            .map(SysRoleFieldRuleService::toResourceVO)
            .toList();
    }

    /**
     * 返回指定角色已配置的字段权限规则及角色主记录版本；内置管理员和空规则同样返回角色版本
     *
     * @param roleId 角色 ID
     * @return {@link SysRoleFieldRuleListVO} 角色版本与已配置的字段规则列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public SysRoleFieldRuleListVO listByRoleId(Long roleId) {
        SysRole role = sysRoleService.requireCurrentContextRole(roleId);
        List<SysRoleFieldRuleVO> rules = sysRoleService.isBuiltinAdminRole(role)
            ? List.of()
            : sysRoleFieldRuleRepository.findVOByRoleId(roleId);
        return new SysRoleFieldRuleListVO(rules, role.getVersion());
    }

    /**
     * 校验角色版本与动态字段目录快照后，替换当前可维护范围的角色字段权限
     * <p>
     * 无变化时直接返回原角色版本；有变化时先推进角色版本一次，再差量更新可维护规则并保留停用字段原有规则
     *
     * @param roleId 目标角色 ID
     * @param dto    提交的角色版本、完整定义版本快照与规则集合
     * @return {@link Integer} 保存后的角色主记录版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public Integer assign(Long roleId, SysRoleFieldRuleAssignDTO dto) {
        // 1. 读取 WRITE 范围内的角色，校验内置限制、非自持有与角色版本
        SysRole role = DataScopeContextHolder.callWithWriteRules(() -> sysRoleService.requireCurrentContextRole(roleId));
        if (sysRoleService.isBuiltinAdminRole(role)) {
            throw BizException.i18n(ResultCode.API_PERMISSION_DENIED, "system.role-field-rule.builtin.readonly");
        }
        roleAssignGuard.assertNotHeldRole(roleId);
        int expectedVersion = VersionChecks.assertMatches(role.getVersion(), dto.getVersion());
        if (Objects.isNull(dto.getDefinitionVersions())) {
            throw BizException.i18n(ResultCode.BAD_REQUEST,
                "system.role-field-rule.definition-versions.required");
        }

        // 2. 在事务内直查有效可维护目录，严格核对打开页面时的完整动态字段 ID 与版本集合
        List<FieldPermissionCatalog.EffectiveResource> effectiveResources =
            fieldPermissionCatalog.loadEffectiveResourcesDirect();
        assertDefinitionVersionsMatch(effectiveResources, dto.getDefinitionVersions());

        var resourceByCode = Maps.uniqueIndex(effectiveResources, item -> item.metadata().resourceCode());

        // 3. 按当前有效目录校验每条提交项的资源、字段、去重、权限级别与只读上限
        Map<String, Map<String, FieldPermissionRegistry.FieldMetadata>> fieldsByResource = new HashMap<>();
        Map<String, Map<String, FieldPermissionLevel>> submittedLevelsByResource = new HashMap<>();
        Map<List<String>, SysRoleFieldRule> toInsert = new LinkedHashMap<>();
        for (SysRoleFieldRuleAssignDTO.Item item : dto.getRules()) {
            FieldPermissionCatalog.EffectiveResource effective = resourceByCode.get(item.getResourceCode());
            if (Objects.isNull(effective)) {
                throw BizException.i18n(ResultCode.BAD_REQUEST, "system.role-field-rule.resource.unknown");
            }
            FieldPermissionRegistry.ResourceMetadata resource = effective.metadata();
            FieldPermissionRegistry.FieldMetadata field = fieldsByResource.computeIfAbsent(resource.resourceCode(),
                    _ -> Maps.uniqueIndex(resource.fields(), FieldPermissionRegistry.FieldMetadata::fieldKey))
                .get(item.getFieldKey());
            if (Objects.isNull(field)) {
                throw BizException.i18n(ResultCode.BAD_REQUEST,
                    "system.role-field-rule.field.unknown", item.getFieldKey(), item.getResourceCode());
            }
            Map<String, FieldPermissionLevel> submitted = submittedLevelsByResource
                .computeIfAbsent(resource.resourceCode(), _ -> new HashMap<>());
            if (submitted.containsKey(field.fieldKey())) {
                throw BizException.i18n(ResultCode.BAD_REQUEST, "system.role-field-rule.duplicate");
            }
            if (FieldPermissionLevel.isUnknownCode(item.getPermissionLevel())) {
                throw BizException.i18n(ResultCode.BAD_REQUEST, "system.role-field-rule.level.invalid");
            }
            FieldPermissionLevel level = FieldPermissionLevel.fromCode(item.getPermissionLevel());
            if (!field.editable() && level == FieldPermissionLevel.EDITABLE) {
                throw BizException.i18n(ResultCode.BAD_REQUEST,
                    "system.role-field-rule.readonly-field.not-editable", fieldLabel(field));
            }
            submitted.put(field.fieldKey(), level);
            if (level != field.defaultLevel()) {
                SysRoleFieldRule rule = SysRoleFieldRule.of(roleId, resource.resourceCode(), field.fieldKey(), level.name());
                toInsert.put(ruleValue(rule), rule);
            }
        }
        if (!RoleCode.isWorkspaceAdmin(UserContextHolder.peek())) {
            for (FieldPermissionCatalog.EffectiveResource effective : effectiveResources) {
                FieldPermissionRegistry.ResourceMetadata resource = effective.metadata();
                Map<String, FieldPermissionLevel> holderLevels = fieldPermissionAuthorizer
                    .getResourceLevels(resource.resourceCode());
                RoleAssignGuard.assertResourceLevelsWithinHolder(
                    resource,
                    submittedLevelsByResource.getOrDefault(resource.resourceCode(), Map.of()),
                    holderLevels,
                    roleId);
            }
        }

        // 4. 跳过停用字段，剔除未变的规则，剩下的旧规则删除、新规则写入
        List<Long> deleteIds = new ArrayList<>();
        for (SysRoleFieldRule rule : sysRoleFieldRuleRepository.findByRoleId(roleId)) {
            var resource = resourceByCode.get(rule.getResourceCode());
            if (resource == null || !resource.containsField(rule.getFieldKey())) {
                continue;
            }
            if (toInsert.remove(ruleValue(rule)) == null) {
                deleteIds.add(rule.getId());
            }
        }
        if (deleteIds.isEmpty() && toInsert.isEmpty()) {
            return role.getVersion();
        }

        // 5. 先推进角色主记录版本一次，再按可维护范围差量删除与写入，避免误删停用规则
        Long tenantId = UserContextHolder.session().isPlatform() ? null : UserContextHolder.tenantId();
        VersionChecks.assertUpdated(sysRoleService.incrementVersion(roleId, tenantId, expectedVersion));

        if (!deleteIds.isEmpty()) {
            VersionChecks.assertUpdated(sysRoleFieldRuleRepository.removeByIds(deleteIds) == deleteIds.size());
        }
        if (!toInsert.isEmpty()) {
            sysRoleFieldRuleRepository.saveAll(List.copyOf(toInsert.values()));
        }

        fieldPermissionCatalog.clearRequestCache();
        operationLog.update(roleId, null)
            .record("system.operation.role.field-rules");
        return expectedVersion + 1;
    }

    /**
     * 核对打开授权页面时的动态受控字段 ID 与版本集合与当前数据库快照完全一致
     *
     * @param resources 当前数据库读取到的有效资源清单
     * @param submitted 客户端提交的完整定义版本快照
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private static void assertDefinitionVersionsMatch(List<FieldPermissionCatalog.EffectiveResource> resources,
                                                      Map<Long, Integer> submitted) {
        Map<Long, Integer> actual = new LinkedHashMap<>();
        for (FieldPermissionCatalog.EffectiveResource resource : resources) {
            actual.putAll(resource.definitionVersions());
        }
        if (!actual.equals(submitted)) {
            throw BizException.i18n(ResultCode.CONCURRENT_UPDATE, "system.role-field-rule.catalog.changed");
        }
    }

    /**
     * 转换单个有效资源为授权页面展示对象，固定字段与动态字段分别标识
     *
     * @param effective 有效资源元数据
     * @return {@link SysFieldResourceVO} 授权资源视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private static SysFieldResourceVO toResourceVO(FieldPermissionCatalog.EffectiveResource effective) {
        FieldPermissionRegistry.ResourceMetadata resource = effective.metadata();
        Map<String, SysCustomFieldDef> customByKey = effective.customDefs().stream()
            .collect(Collectors.toMap(
                def -> FieldPermissionAuthorizer.CUSTOM_FIELD_PREFIX + def.getFieldKey(),
                def -> def,
                (first, second) -> first));
        List<SysFieldResourceVO.Field> fields = resource.fields().stream()
            .map(field -> {
                SysCustomFieldDef custom = customByKey.get(field.fieldKey());
                if (Objects.nonNull(custom)) {
                    return SysFieldResourceVO.Field.builder()
                        .fieldKey(field.fieldKey())
                        .label(custom.getLabel())
                        .editable(true)
                        .custom(true)
                        .definitionId(custom.getId())
                        .definitionVersion(VersionChecks.requireVersion(custom.getVersion()))
                        .build();
                }
                return SysFieldResourceVO.Field.builder()
                    .fieldKey(field.fieldKey())
                    .label(I18nUtils.getMessage(field.labelKey()))
                    .editable(field.editable())
                    .custom(false)
                    .build();
            })
            .toList();
        return SysFieldResourceVO.builder()
            .resourceCode(resource.resourceCode())
            .label(I18nUtils.getMessage(resource.labelKey()))
            .fields(fields)
            .build();
    }

    /**
     * 获取字段提示名称，自定义字段直接取定义名称，固定字段按国际化键翻译
     *
     * @param field 字段元数据
     * @return {@link String} 可展示名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private static String fieldLabel(FieldPermissionRegistry.FieldMetadata field) {
        return field.fieldKey().startsWith(FieldPermissionAuthorizer.CUSTOM_FIELD_PREFIX)
            ? field.labelKey()
            : I18nUtils.getMessage(field.labelKey());
    }

    /**
     * 按资源、字段和权限级别比对规则，忽略主键与提交顺序
     *
     * @param rule 角色字段规则
     * @return {@link List} 规则的比对键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static List<String> ruleValue(SysRoleFieldRule rule) {
        return List.of(rule.getResourceCode(), rule.getFieldKey(), rule.getPermissionLevel());
    }
}
