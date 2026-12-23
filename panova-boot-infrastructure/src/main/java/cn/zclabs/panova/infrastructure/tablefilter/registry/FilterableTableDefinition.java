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

package cn.zclabs.panova.infrastructure.tablefilter.registry;

import cn.dev33.satoken.annotation.SaMode;
import cn.zclabs.panova.common.enums.WorkspaceType;
import lombok.Builder;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 已校验的表格定义
 * <p>
 * 字段目录来自 QueryDTO，具体 SQL 在执行前单独配对
 *
 * @param tableKey       表格标识
 * @param label          展示名称
 * @param workspaceType  所属工作区
 * @param permissions    分页权限码集合
 * @param permissionMode 权限匹配模式，默认 AND
 * @param queryDtoType   分页 QueryDTO
 * @param controllerType 页面 Controller 类型
 * @param sorting        是否开放动态排序
 * @param fields         QueryDTO 业务字段目录
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
@Builder(toBuilder = true)
public record FilterableTableDefinition(String tableKey, String label, WorkspaceType workspaceType,
                                        List<String> permissions, SaMode permissionMode,
                                        Class<?> queryDtoType, Class<?> controllerType, boolean sorting,
                                        List<FilterFieldDefinition> fields) {

    /**
     * 拒绝将 ALL 作为具体页面工作区，并规范化权限集合与匹配模式；其余声明完整性由扫描器和注册表校验
     */
    public FilterableTableDefinition {
        if (workspaceType == WorkspaceType.ALL) {
            throw new IllegalArgumentException("表格页面只能属于平台或租户工作区");
        }
        permissions = List.copyOf(Objects.requireNonNullElse(permissions, List.of()));
        permissionMode = Objects.requireNonNullElse(permissionMode, SaMode.AND);
    }

    /**
     * 按 fieldKey 构造只读索引，重复键保留首项，不保证返回映射的遍历顺序
     *
     * @return {@link Map} 字段索引
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    public Map<String, FilterFieldDefinition> fieldIndex() {
        return fields.stream().collect(Collectors.collectingAndThen(
            Collectors.toMap(FilterFieldDefinition::fieldKey, Function.identity(),
                (first, ignored) -> first, LinkedHashMap::new), Map::copyOf));
    }

}
