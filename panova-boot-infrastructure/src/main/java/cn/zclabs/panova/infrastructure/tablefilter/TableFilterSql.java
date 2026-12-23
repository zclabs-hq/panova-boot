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

package cn.zclabs.panova.infrastructure.tablefilter;

import cn.zclabs.panova.common.constants.Chars;
import lombok.Getter;

import java.util.Map;
import java.util.Objects;

/**
 * 交给 Mapper 的筛选条件、排序和表格身份，供 XML 引用与执行前字段替换使用
 * 构造方法只复制参数映射，不验证 SQL 或表格权限；SQL 内容须由服务端编译器生成
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-13
 */
@Getter
public final class TableFilterSql {

    /**
     * 启动探针的筛选标记
     */
    public static final String FILTER_BINDING_MARKER = "TF_FILTER_BINDING";

    /**
     * 启动探针的排序标记
     */
    public static final String SORTING_BINDING_MARKER = "TF_SORTING_BINDING";

    /**
     * 字段配置所属的表格
     */
    private final String tableKey;

    /**
     * 追加到 WHERE 的条件，包含前置 AND
     */
    private final String where;

    /**
     * MyBatis 参数绑定值
     */
    private final Map<String, Object> params;

    /**
     * ORDER BY 后的排序表达式
     */
    private final String orderBy;

    /**
     * 保存已编译的筛选和排序，浅复制参数映射，防止调用方增删或替换映射项
     * 参数值对象仍沿用原引用
     *
     * @param tableKey 已校验的表格身份
     * @param where    已编译的筛选 SQL
     * @param params   SQL 标记绑定的参数
     * @param orderBy  已校验的排序 SQL
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private TableFilterSql(String tableKey, String where, Map<String, Object> params, String orderBy) {
        this.tableKey = tableKey;
        this.where = Objects.requireNonNull(where);
        this.params = Map.copyOf(params);
        this.orderBy = Objects.requireNonNull(orderBy);
    }

    /**
     * 接收编译器已校验的结果，构造一次请求的 Mapper 参数
     * 本方法不重新解析或校验传入的 SQL 文本
     *
     * @param tableKey 表格身份
     * @param where    已校验的筛选条件
     * @param params   绑定值
     * @param orderBy  已校验的排序
     * @return {@link TableFilterSql} Mapper 参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    public static TableFilterSql compiled(String tableKey, String where, Map<String, Object> params, String orderBy) {
        return new TableFilterSql(tableKey, where, params, orderBy);
    }

    /**
     * 构造带身份的空筛选
     *
     * @param tableKey 表格身份
     * @return {@link TableFilterSql} 空筛选
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    public static TableFilterSql empty(String tableKey) {
        return new TableFilterSql(tableKey, Chars.EMPTY, Map.of(), Chars.EMPTY);
    }

    /**
     * 固定排序查询沿用筛选及其表格身份
     *
     * @param filterSql 已编译的筛选
     * @return {@link TableFilterSql} 不含动态排序的结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    public static TableFilterSql withoutOrderBy(TableFilterSql filterSql) {
        Objects.requireNonNull(filterSql);
        return new TableFilterSql(filterSql.tableKey, filterSql.where, filterSql.params, Chars.EMPTY);
    }

    /**
     * 启动期展开 Mapper XML 所用的探针
     *
     * @return {@link TableFilterSql} 同时带筛选和排序标记的结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    public static TableFilterSql bindingProbe() {
        return new TableFilterSql(null, " AND 1 = 1 /* " + FILTER_BINDING_MARKER + " */",
            Map.of(), "1 /* " + SORTING_BINDING_MARKER + " */");
    }
}
