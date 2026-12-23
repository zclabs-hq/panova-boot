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
import cn.zclabs.panova.common.enums.DataScopeType;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.datascope.DataScopeAction;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceRegistry;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.tablefilter.compile.ResourceFilterCompiler;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterFieldDefinition;
import cn.zclabs.panova.infrastructure.transaction.AfterCommitAction;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.application.assembler.SysRoleDataRuleAssembler;
import cn.zclabs.panova.modules.system.application.dto.role.SysRoleDataRuleAssignDTO;
import cn.zclabs.panova.modules.system.application.guard.DataScopeAssignGuard;
import cn.zclabs.panova.modules.system.application.guard.RoleAssignGuard;
import cn.zclabs.panova.modules.system.application.guard.UserGuard;
import cn.zclabs.panova.modules.system.controller.vo.role.SysDataResourceVO;
import cn.zclabs.panova.modules.system.controller.vo.role.SysRoleDataRuleListVO;
import cn.zclabs.panova.modules.system.controller.vo.role.SysRoleDataRuleVO;
import cn.zclabs.panova.modules.system.controller.vo.table.filter.SysTableFilterInitFieldVO;
import cn.zclabs.panova.modules.system.domain.entity.SysRole;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleDataRule;
import cn.zclabs.panova.modules.system.domain.event.RoleDataRuleChangedEvent;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleDataRuleRepository;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

/**
 * 查询角色数据规则，并按提交列表替换该角色的全部规则
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@Service
@RequiredArgsConstructor
public class SysRoleDataRuleService {

    private final DataResourceRegistry dataResourceRegistry;

    private final OperationLogRecorder operationLog;

    private final SysRoleDataRuleRepository sysRoleDataRuleRepository;

    private final SysRoleDataRuleAssembler sysRoleDataRuleAssembler;

    private final SysRoleService sysRoleService;

    private final DataScopeAssignGuard dataScopeAssignGuard;
    private final RoleAssignGuard roleAssignGuard;
    private final UserGuard userGuard;

    private final ApplicationEventPublisher eventPublisher;
    private final ResourceFilterCompiler resourceFilterCompiler;

    /**
     * 按物理表名升序返回当前工作区可用的数据资源
     *
     * @return {@link List} 资源
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public List<SysDataResourceVO> listResources() {
        boolean showTableName = userGuard.isCurrentPlatformAdmin();
        return dataResourceRegistry.list().stream()
            .filter(resource -> resource.supportsWorkspace(UserContextHolder.workspaceType()))
            .sorted(Comparator.comparing(DataResourceMetadata::tableName))
            .map(resource -> toResource(resource, showTableName)).toList();
    }

    /**
     * 读取角色的有效规则及角色主记录版本；平台管理员和租户管理员按当前工作区可用资源返回内置 ALL
     *
     * @param roleId 角色
     * @return {@link SysRoleDataRuleListVO} 角色版本与数据规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public SysRoleDataRuleListVO listByRoleId(Long roleId) {
        SysRole role = sysRoleService.requireCurrentContextRole(roleId);
        List<SysRoleDataRuleVO> rules;
        if (sysRoleService.isBuiltinAdminRole(role)) {
            WorkspaceType workspace = UserContextHolder.workspaceType();
            rules = dataResourceRegistry.list().stream()
                .filter(resource -> resource.supportsWorkspace(workspace))
                .flatMap(resource -> Arrays.stream(DataScopeAction.values())
                    .map(action -> sysRoleDataRuleAssembler.toBuiltinVO(roleId, resource.code(), action)))
                .toList();
        } else {
            rules = sysRoleDataRuleRepository.findVOByRoleId(roleId);
        }
        return new SysRoleDataRuleListVO(rules, role.getVersion());
    }

    /**
     * 返回资源可授权筛选字段，业务字段在前，默认归属字段在后，与保存校验共用定义
     *
     * @param resourceCode 资源编码
     * @return {@link List} 字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public List<SysTableFilterInitFieldVO> listAuthorizationFields(String resourceCode) {
        DataResourceMetadata resource = dataResourceRegistry.findByCode(resourceCode)
            .filter(value -> value.supportsWorkspace(UserContextHolder.workspaceType()))
            .orElseThrow(() -> BizException.i18n("system.role-data-rule.resource.unknown"));
        return resourceFilterCompiler.resourceFields(resource).stream().map(this::toField).toList();
    }

    /**
     * 校验角色主记录版本后替换该角色的全部规则，无变化返回原版本，有变化先推进角色版本再替换
     *
     * @param dto 角色、版本和规则
     * @return {@link Integer} 保存后的角色主记录版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @BizTransactional
    public Integer assign(SysRoleDataRuleAssignDTO dto) {
        Long roleId = dto.getRoleId();

        // 1. 查询 WRITE 范围内的角色并校验归属、内置限制与编辑版本
        SysRole role = DataScopeContextHolder.callWithWriteRules(() -> sysRoleService.requireCurrentContextRole(roleId));
        if (sysRoleService.isBuiltinAdminRole(role)) {
            throw BizException.i18n(ResultCode.API_PERMISSION_DENIED, "system.role-data-rule.builtin.readonly");
        }
        roleAssignGuard.assertNotHeldRole(roleId);
        int expectedVersion = VersionChecks.assertMatches(role.getVersion(), dto.getVersion());

        // 2. 同一资源和操作只能提交一条规则，逐条校验规则内容及可授范围
        List<SysRoleDataRuleAssignDTO.Item> items = Objects.requireNonNullElse(dto.getRules(), List.of());
        dataScopeAssignGuard.validateRules(items);
        List<SysRoleDataRule> rules = items.stream()
            .map(item -> SysRoleDataRule.of(roleId, item.getResourceCode(), item.getAction(), item.getScopeType(),
                ObjectUtils.isEmpty(item.getScopeIds()) ? null : JsonUtils.toJson(item.getScopeIds()),
                JsonUtils.toJson(item.getScopeFilter())))
            .toList();

        // 3. 无变化直接返回原版本；有变化先推进角色版本再替换，空列表表示清空目标角色的规则
        List<SysRoleDataRule> previousRules = sysRoleDataRuleRepository.findByRoleId(roleId);
        if (ruleValues(previousRules).equals(ruleValues(rules))) {
            return role.getVersion();
        }
        Long tenantId = UserContextHolder.session().isPlatform() ? null : UserContextHolder.tenantId();
        VersionChecks.assertUpdated(sysRoleService.incrementVersion(roleId, tenantId, expectedVersion));

        sysRoleDataRuleRepository.removeByRoleId(roleId);
        sysRoleDataRuleRepository.saveAll(rules);

        // 4. 提交后发布权限变更事件，避免回滚的规则更新触发共享版本递增
        AfterCommitAction.run(() -> eventPublisher.publishEvent(new RoleDataRuleChangedEvent(this, roleId, tenantId)));
        operationLog.update(roleId, null)
            .record("system.operation.role.data-rules");
        return expectedVersion + 1;
    }

    /**
     * 将资源元数据转换为展示信息，名称按当前语言翻译；表名仅供平台管理员查看
     *
     * @param resource      资源元数据
     * @param showTableName 是否展示物理表名
     * @return {@link SysDataResourceVO} 资源展示信息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private SysDataResourceVO toResource(DataResourceMetadata resource, boolean showTableName) {
        List<String> types = Arrays.stream(DataScopeType.values())
            .filter(type -> !resource.doesNotSupport(type))
            .map(Enum::name)
            .toList();
        return SysDataResourceVO.builder()
            .code(resource.code())
            .label(I18nUtils.getMessage(resource.labelKey()))
            .tableName(showTableName ? resource.tableName() : null)
            .supportedScopeTypes(types)
            .filterable(resource.supportsAuthorizationFilter())
            .build();
    }

    /**
     * 将授权字段定义转为只读展示字段，归属字段名称按当前语言翻译，业务字段沿用属性名
     *
     * @param spec 字段定义
     * @return {@link SysTableFilterInitFieldVO} 授权字段信息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private SysTableFilterInitFieldVO toField(FilterFieldDefinition spec) {
        return sysRoleDataRuleAssembler.toFilterFieldVO(spec);
    }

    /**
     * 比较规则内容，忽略行 ID 和提交顺序；筛选值仅参与内存比较，不写入日志
     *
     * @param rules 数据权限规则
     * @return {@link Set} 用于比较的规则值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private static Set<List<Object>> ruleValues(List<SysRoleDataRule> rules) {
        return rules.stream().map(rule -> List.of(rule.getResourceCode(), rule.getAction(), rule.getScopeType(),
                scopeIds(rule.getScopeIds()), Objects.requireNonNullElse(
                    JsonUtils.fromJson(rule.getScopeFilter(), JsonNode.class), JsonUtils.newObjectNode())))
            .collect(Collectors.toSet());
    }

    /**
     * 将范围 ID 按集合比较，忽略 JSONB 格式和选择顺序
     *
     * @param json 范围 ID JSON
     * @return {@link List} 排序后的 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private static List<String> scopeIds(String json) {
        JsonNode node = JsonUtils.fromJson(json, JsonNode.class);
        return node == null ? List.of() : StreamSupport.stream(node.spliterator(), false)
            .map(JsonNode::asString).distinct().sorted().toList();
    }
}
