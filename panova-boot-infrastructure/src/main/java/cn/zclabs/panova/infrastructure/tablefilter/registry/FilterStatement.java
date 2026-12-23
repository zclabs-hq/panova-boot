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

import lombok.Builder;

import java.util.Map;
import java.util.Set;

/**
 * 一条 Mapper SQL 可供筛选使用的字段映射
 *
 * @param statementId  MyBatis 语句标识
 * @param rootTable    最外层主表
 * @param rootAlias    最外层主表别名
 * @param columns      字段到限定列的映射
 * @param ambiguous    有多个不同物理列来源的字段
 * @param whereBound   XML 是否引用筛选参数
 * @param orderByBound XML 是否引用排序参数
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-13
 */
@Builder
public record FilterStatement(String statementId, String rootTable, String rootAlias,
                              Map<String, String> columns, Set<String> ambiguous,
                              boolean whereBound, boolean orderByBound) {
    /**
     * 复制字段映射和歧义字段集合，防止调用方修改已解析的结果
     */
    public FilterStatement {
        columns = Map.copyOf(columns);
        ambiguous = Set.copyOf(ambiguous);
    }

    /**
     * 按逻辑字段查找 SQL 列
     *
     * @param fieldKey 字段标识
     * @return {@link String} 限定列，缺失时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    public String column(String fieldKey) {
        return columns.get(fieldKey);
    }
}
