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

package cn.zclabs.panova.infrastructure.datascope.registry;

import cn.zclabs.panova.common.enums.DataScopeType;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.util.CollectionUtils;
import cn.zclabs.panova.infrastructure.datascope.DataScopeOwnershipField;
import lombok.Builder;
import org.apache.commons.lang3.StringUtils;

import java.util.List;
import java.util.Objects;

/**
 * 数据资源的编码、持久化映射、归属列和授权筛选字段
 * <p>
 * 启动扫描时由 {@link DataResourceRegistry} 根据 DO 注解构造并校验
 * 本记录只固定筛选字段列表，不自行校验编码、列名或工作区
 *
 * @param code                 稳定资源编码，供角色规则引用
 * @param labelKey             展示名称的国际化键
 * @param tableName            资源物理表名，注册表发布的名称不含 schema 和引号
 * @param entityType           资源 DO 类型，供 MyBatis 元数据查找使用
 * @param ownerColumn          归属人的数据库列名，不支持按归属人控制权限时为空
 * @param orgColumn            组织的数据库列名，不支持按组织控制权限时为空
 * @param deptColumn           部门的数据库列名，不支持按部门控制权限时为空
 * @param filterFields         允许出现在授权筛选中的 DO 属性，归属字段由 {@link DataScopeOwnershipField} 另行提供
 * @param workspace            资源适用的工作区，未指定时为 {@link WorkspaceType#ALL}
 * @param explicitFilterFields 外部资源提供方显式声明的授权筛选字段列表，存在时不依赖本地 {@code TableInfo}
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Builder
public record DataResourceMetadata(String code, String labelKey, String tableName, Class<?> entityType,
                                   String ownerColumn, String orgColumn, String deptColumn,
                                   List<String> filterFields, WorkspaceType workspace,
                                   List<DataResourceFilterField> explicitFilterFields) {

    /**
     * 兼容仅传原有九个参数构造本地实体数据资源的调用方
     *
     * @param code         稳定资源编码
     * @param labelKey     展示名称国际化键
     * @param tableName    资源物理表名
     * @param entityType   资源实体类型
     * @param ownerColumn  归属人列名
     * @param orgColumn    组织列名
     * @param deptColumn   部门列名
     * @param filterFields 允许出现在授权筛选中的属性
     * @param workspace    适用工作区
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public DataResourceMetadata(String code, String labelKey, String tableName, Class<?> entityType,
                                String ownerColumn, String orgColumn, String deptColumn,
                                List<String> filterFields, WorkspaceType workspace) {
        this(code, labelKey, tableName, entityType, ownerColumn, orgColumn, deptColumn, filterFields, workspace, List.of());
    }

    /**
     * 复制授权筛选属性与显式筛选字段为不可变列表，空引用按空列表处理；未指定工作区时适用于全部工作区
     */
    public DataResourceMetadata {
        filterFields = CollectionUtils.copyList(filterFields);
        workspace = Objects.requireNonNullElse(workspace, WorkspaceType.ALL);
        explicitFilterFields = CollectionUtils.copyList(explicitFilterFields);
    }

    /**
     * 判断声明的工作区是否与当前工作区匹配，不校验用户身份或角色授权
     * <p>
     * ALL 不限制当前工作区，包括当前工作区为空；其他声明必须与非空工作区类型一致
     *
     * @param current 当前请求工作区，未建立时为空
     * @return {@code boolean} ALL 或工作区类型匹配时为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public boolean supportsWorkspace(WorkspaceType current) {
        return workspace == WorkspaceType.ALL || workspace == current;
    }

    /**
     * 判断资源能否配置授权筛选，登记了业务筛选字段或支持任一归属字段即可
     *
     * @return {@code boolean} 可以配置授权筛选时为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public boolean supportsAuthorizationFilter() {
        return !filterFields.isEmpty() || !DataScopeOwnershipField.supportedBy(this).isEmpty();
    }

    /**
     * 按归属列是否存在判断资源是否缺少指定结构范围的能力
     * <p>
     * 本方法不检查授权筛选字段或工作区，SELF_AND_CHILD_ORG 同时需要归属人和组织列
     *
     * @param type 范围类型
     * @return {@code boolean} 缺少对应列，或类型为空时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public boolean doesNotSupport(DataScopeType type) {
        if (type == null) {
            return true;
        }
        // NONE、ALL 和 CUSTOM_FILTER 不依赖归属列，授权筛选能力由其他校验负责
        return switch (type) {
            case NONE, ALL, CUSTOM_FILTER -> false;
            case ORG, ORG_AND_CHILD, CHILD_ORG, CUSTOM_ORG -> StringUtils.isBlank(orgColumn);
            case DEPT, DEPT_AND_CHILD, MANAGED_DEPT_AND_CHILD, CUSTOM_DEPT -> StringUtils.isBlank(deptColumn);
            case SELF, CUSTOM_USER -> StringUtils.isBlank(ownerColumn);
            case SELF_AND_CHILD_ORG -> StringUtils.isBlank(ownerColumn) || StringUtils.isBlank(orgColumn);
        };
    }
}
