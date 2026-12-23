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

package cn.zclabs.panova.infrastructure.datascope.compile;

import cn.zclabs.panova.common.enums.DataScopeType;
import cn.zclabs.panova.common.filter.FilterExpression;
import cn.zclabs.panova.common.util.CollectionUtils;
import org.apache.commons.lang3.ObjectUtils;

import java.util.List;
import java.util.Objects;

/**
 * 一个角色在指定资源和操作上的数据范围，单角色内取“结构范围 AND 授权筛选”，多角色间取 OR
 * 自定义 ID 复制为不可变列表，筛选表达式保留原引用
 *
 * @param type   范围类型，缺失时按 NONE 处理
 * @param ids    自定义组织、部门或用户 ID，没有时为空列表
 * @param filter 角色授权筛选，没有时为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
public record DataScopeAssignment(DataScopeType type, List<Long> ids, FilterExpression.Group filter) {

    /**
     * 复制自定义 ID 列表并处理缺失类型或含空 ID 的配置
     * <p>
     * 类型缺失时改为 NONE；ID 列表含空值时同时改为 NONE、清空 ID 和筛选，避免异常配置参与授权
     *
     * @param type   范围类型，可为空
     * @param ids    自定义 ID 集合，可为空；含空元素时整条规则失效
     * @param filter 角色授权筛选，可为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public DataScopeAssignment {
        // 类型缺失或 ID 列表含空值时按无数据权限处理，不能让有异常的配置进入 SQL 编译
        type = Objects.requireNonNullElse(type, DataScopeType.NONE);
        if (ObjectUtils.isNotEmpty(ids) && ids.stream().anyMatch(Objects::isNull)) {
            type = DataScopeType.NONE;
            ids = List.of();
            filter = null;
        } else {
            ids = CollectionUtils.copyList(ids);
        }
    }
}
