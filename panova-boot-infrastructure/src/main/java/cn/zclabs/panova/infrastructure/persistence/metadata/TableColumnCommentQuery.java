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

package cn.zclabs.panova.infrastructure.persistence.metadata;

import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlIdentifiers;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 从当前数据库 schema 的系统目录读取列注释，按非限定表名在本组件内缓存
 * 缓存没有自动过期或 DDL 变更失效机制，空结果也会缓存
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
@Component
@RequiredArgsConstructor
public class TableColumnCommentQuery {

    /**
     * 当前 schema 下某张表的列注释，空注释仍会查出行，由 {@code loadComments} 过滤
     *
     * @since 1.0.0 - 2026-01-17
     */
    private static final String COLUMN_COMMENT_SQL = """
        SELECT a.attname, d.description
        FROM pg_class c
        JOIN pg_namespace n ON n.oid = c.relnamespace
        JOIN pg_attribute a ON a.attrelid = c.oid AND a.attnum > 0 AND NOT a.attisdropped
        LEFT JOIN pg_description d ON d.objoid = c.oid AND d.objsubid = a.attnum
        WHERE n.nspname = current_schema() AND c.relname = :table
        """;

    private final JdbcClient jdbcClient;

    /**
     * 按表名缓存数据库列注释，减少重复查询元数据
     */
    private final ConcurrentHashMap<String, Map<String, String>> cache = new ConcurrentHashMap<>();

    /**
     * 读取一张表里有注释的列，无注释列不进结果
     *
     * @param tableName 物理表名
     * @return {@link Map} 列名到注释
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public Map<String, String> labelsOf(String tableName) {
        assertTableName(tableName);
        return cache.computeIfAbsent(tableName, this::loadComments);
    }

    /**
     * 取单列展示名：有注释用注释，无注释退回列名
     *
     * @param tableName 物理表名
     * @param column    列名
     * @return {@link String} 注释或列名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public String labelOf(String tableName, String column) {
        if (StringUtils.isBlank(column)) {
            return column;
        }
        String comment = labelsOf(tableName).get(column);
        return StringUtils.defaultIfBlank(comment, column);
    }

    /**
     * 查询 {@code pg_description} 并过滤空注释，JDBC 失败原样抛出
     *
     * @param tableName 已校验的物理表名
     * @return {@link Map} 列名到注释
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    private Map<String, String> loadComments(String tableName) {
        Map<String, String> comments = new LinkedHashMap<>();
        jdbcClient.sql(COLUMN_COMMENT_SQL)
            .param("table", tableName)
            .query((rs, rowNum) -> {
                String name = rs.getString("attname");
                String description = rs.getString("description");
                if (StringUtils.isNotBlank(description)) {
                    comments.putIfAbsent(name, description);
                }
                return name;
            })
            .list();
        return Map.copyOf(comments);
    }

    /**
     * 只接受小写未加引号的单段表名，名称作为查询参数绑定，不用于 SQL 文本拼接
     *
     * @param tableName 物理表名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    private void assertTableName(String tableName) {
        if (!SqlIdentifiers.isLowercaseIdentifier(tableName)) {
            throw new IllegalArgumentException("物理表名不合法: %s".formatted(tableName));
        }
    }
}
