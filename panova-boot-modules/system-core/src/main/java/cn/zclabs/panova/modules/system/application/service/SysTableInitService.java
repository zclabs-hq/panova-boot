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

import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionRegistry;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterableTableDefinition;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterableTableRegistry;
import cn.zclabs.panova.modules.system.api.customfield.spi.CustomFieldEntityProvider;
import cn.zclabs.panova.modules.system.application.assembler.SysCustomFieldDefAssembler;
import cn.zclabs.panova.modules.system.application.dto.table.SysTableInitQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.table.SysTableCustomFieldVO;
import cn.zclabs.panova.modules.system.controller.vo.table.SysTableFieldPermissionsVO;
import cn.zclabs.panova.modules.system.controller.vo.table.SysTableInitVO;
import cn.zclabs.panova.modules.system.controller.vo.table.filter.SysTableFilterInitVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserTableLayoutVO;
import cn.zclabs.panova.modules.system.domain.entity.SysCustomFieldDef;
import cn.zclabs.panova.modules.system.infrastructure.customfield.CustomFieldEntityRegistry;
import cn.zclabs.panova.modules.system.infrastructure.fieldpermission.FieldPermissionCatalog;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.BooleanUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * 统一表格初始化应用服务
 * <p>
 * 仅在表格已登记筛选访问入口时校验工作区与分页权限，不将鉴权异常降级为仅布局结果；
 * 对未登记业务能力但需要保存个人列布局的表格，直接返回同名布局与空能力分块
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-20
 */
@Service
@RequiredArgsConstructor
public class SysTableInitService {

    private final CustomFieldEntityRegistry customFieldEntityRegistry;
    private final FieldPermissionRegistry fieldPermissionRegistry;
    private final FilterableTableRegistry filterableTableRegistry;

    private final FieldPermissionAuthorizer fieldPermissionAuthorizer;
    private final FieldPermissionCatalog fieldPermissionCatalog;

    private final SysCustomFieldDefAssembler sysCustomFieldDefAssembler;

    private final SysTableFilterFieldService sysTableFilterFieldService;
    private final SysUserTableLayoutService sysUserTableLayoutService;
    private final SysUserTableViewService sysUserTableViewService;

    /**
     * 按稳定表格标识组装当前用户在当前工作区下的列布局、筛选配置、字段权限分组及可见自定义字段
     *
     * @param queryDTO 表格初始化请求
     * @return {@link SysTableInitVO} 初始化结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public SysTableInitVO initialize(SysTableInitQueryDTO queryDTO) {
        String tableKey = StringUtils.trim(queryDTO.tableKey());
        Optional<FilterableTableDefinition> filterTable = filterableTableRegistry.findByTableKey(tableKey);
        Optional<FieldPermissionRegistry.ResourceMetadata> fieldResource =
            fieldPermissionRegistry.findByTableKey(tableKey);
        Optional<CustomFieldEntityProvider> customEntity = customFieldEntityRegistry.findByTableKey(tableKey);

        if (filterTable.isEmpty()) {
            if (fieldResource.isPresent() || customEntity.isPresent()) {
                throw BizException.i18n(ResultCode.INTERNAL_ERROR, "system.table-init.registration.incomplete");
            }
            return SysTableInitVO.builder()
                .layout(sysUserTableLayoutService.getCurrentUserLayout(tableKey))
                .filter(null)
                .fieldPermissions(SysTableFieldPermissionsVO.empty())
                .customFields(List.of())
                .createRestricted(false)
                .importRestricted(false)
                .build();
        }

        // 先校验工作区和分页权限，再读取当前用户的布局与字段
        FilterableTableDefinition table = filterableTableRegistry.requireAccessible(tableKey);
        SysUserTableLayoutVO layout = sysUserTableLayoutService.getCurrentUserLayout(tableKey);
        Map<String, FieldPermissionLevel> levels = fieldResource
            .map(resource -> fieldPermissionAuthorizer.getResourceLevels(resource.resourceCode()))
            .orElse(Map.of());
        List<SysCustomFieldDef> definitions = customEntity
            .map(provider -> fieldPermissionCatalog.listEnabledCustomDefs(provider.entityCode()))
            .orElse(List.of());

        // 按登记顺序分组，隐藏的必填字段也会限制新增和导入
        Set<String> controlled = new LinkedHashSet<>();
        boolean createRestricted = false;
        for (var field : fieldResource.map(FieldPermissionRegistry.ResourceMetadata::fields).orElse(List.of())) {
            controlled.add(field.fieldKey());
            createRestricted |= field.required() && levels.get(field.fieldKey()) != FieldPermissionLevel.EDITABLE;
        }
        List<SysTableCustomFieldVO> customFields = new ArrayList<>();
        boolean requiredCustom = false;
        for (SysCustomFieldDef def : definitions) {
            boolean required = BooleanUtils.isTrue(def.getRequired());
            requiredCustom |= required;
            if (BooleanUtils.isTrue(def.getPermissionControlled())) {
                String key = FieldPermissionAuthorizer.CUSTOM_FIELD_PREFIX + def.getFieldKey();
                controlled.add(key);
                FieldPermissionLevel level = levels.get(key);
                createRestricted |= required && level != FieldPermissionLevel.EDITABLE;
                if (level == FieldPermissionLevel.HIDDEN) {
                    continue;
                }
            }
            customFields.add(sysCustomFieldDefAssembler.toTableField(def));
        }
        boolean importRestricted = createRestricted || (requiredCustom
            && !customEntity.map(CustomFieldEntityProvider::supportsCustomFieldImport).orElse(false));
        SysTableFieldPermissionsVO permissions = groupPermissions(controlled, levels);

        // 个人视图直接使用同一批可见筛选字段，不再读缓存并重新匹配
        var fields = sysTableFilterFieldService.loadRuntimeFields(table, definitions, Set.copyOf(permissions.hidden()));
        SysTableFilterInitVO filter = SysTableFilterInitVO.builder()
            .fields(sysTableFilterFieldService.listRuntimeFields(fields))
            .views(sysUserTableViewService.list(fields))
            .build();
        return SysTableInitVO.builder()
            .layout(layout)
            .filter(filter)
            .fieldPermissions(permissions)
            .customFields(customFields)
            .createRestricted(createRestricted)
            .importRestricted(importRestricted)
            .build();
    }

    /**
     * 按当前有效受控目录将生效权限拆分为互斥、去重且顺序稳定的三组数组
     *
     * @param fieldKeys 按显示顺序排列的受控字段键
     * @param levels    当前用户在该资源上的生效权限映射
     * @return {@link SysTableFieldPermissionsVO} 按权限级别分组的字段键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private static SysTableFieldPermissionsVO groupPermissions(Set<String> fieldKeys,
                                                               Map<String, FieldPermissionLevel> levels) {
        List<String> editable = new ArrayList<>();
        List<String> readOnly = new ArrayList<>();
        List<String> hidden = new ArrayList<>();
        for (String key : fieldKeys) {
            FieldPermissionLevel level = levels.get(key);
            if (level == null) {
                throw BizException.i18n(ResultCode.INTERNAL_ERROR, "system.table-init.registration.incomplete");
            }
            switch (level) {
                case EDITABLE -> editable.add(key);
                case READ_ONLY -> readOnly.add(key);
                case HIDDEN -> hidden.add(key);
            }
        }
        return new SysTableFieldPermissionsVO(List.copyOf(editable), List.copyOf(readOnly), List.copyOf(hidden));
    }
}
