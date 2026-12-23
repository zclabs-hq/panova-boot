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

import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlChars;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlIdentifiers;
import com.baomidou.mybatisplus.core.metadata.TableFieldInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.select.Join;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.SelectItem;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;

import java.util.*;

/**
 * 从最外层单一 SELECT 和 MyBatis 表元数据建立可筛选字段映射
 * 主表 DO 字段优先，联表列须带表限定和输出别名；SELECT 中的计算表达式不作为列映射
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-13
 */
public final class FilterStatementParser {

    private FilterStatementParser() {
    }

    /**
     * 解析已生成的 Mapper SQL，建立页面字段与数据库列的对应关系
     *
     * @param statementId  MyBatis 语句标识
     * @param sql          展开后的 SQL
     * @param whereBound   是否引用筛选参数
     * @param orderByBound 是否引用排序参数
     * @return {@link FilterStatement} 字段映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    public static FilterStatement parse(String statementId, String sql, boolean whereBound, boolean orderByBound) {
        // 1. 检查最外层查询的主表，必须是已有实体映射的物理表
        PlainSelect select = parseSelect(statementId, sql);
        if (!(select.getFromItem() instanceof Table root)) {
            throw reject(statementId, "最外层主表不是物理表");
        }
        String rootName = SqlIdentifiers.unquote(root.getName());
        if (StringUtils.isBlank(root.getSchemaName()) && select.getWithItemsList() != null
            && select.getWithItemsList().stream().filter(item -> item.getAlias() != null)
            .map(item -> SqlIdentifiers.unquote(item.getAlias().getName()))
            .anyMatch(name -> name.equalsIgnoreCase(rootName))) {
            throw reject(statementId, "最外层主表不能引用 CTE");
        }
        TableInfo rootInfo = tableInfo(rootName);
        if (rootInfo == null) {
            throw reject(statementId, "主表缺少 TableInfo：%s".formatted(rootName));
        }

        // 2. 收集主表和联表别名，已有实体映射的表同时记录字段信息
        String rootAlias = alias(root, statementId);
        Map<String, TableInfo> byAlias = new HashMap<>();
        byAlias.put(normalize(rootAlias), rootInfo);
        Set<String> availableAliases = new HashSet<>();
        availableAliases.add(normalize(rootAlias));
        for (Join join : ObjectUtils.getIfNull(select.getJoins(), List.<Join>of())) {
            if (join.getFromItem() instanceof Table joined) {
                String joinedAlias = normalize(alias(joined, statementId));
                if (!availableAliases.add(joinedAlias)) {
                    throw reject(statementId, "SQL 表别名重复");
                }
                TableInfo info = tableInfo(SqlIdentifiers.unquote(joined.getName()));
                if (info != null) {
                    byAlias.put(joinedAlias, info);
                }
            }
        }

        // 3. 先登记主表字段，联表字段通过显式 AS 补充，不能覆盖主表同名字段
        Map<String, String> columns = new LinkedHashMap<>();
        addRootColumns(columns, rootInfo, rootAlias);
        Set<String> rootFieldKeys = Set.copyOf(columns.keySet());
        Set<String> ambiguous = new HashSet<>();
        for (SelectItem<?> item : select.getSelectItems()) {
            if (item.getAlias() == null || !(item.getExpression() instanceof Column column)
                || StringUtils.isBlank(column.getTableName())) {
                continue;
            }

            String fieldKey = SqlIdentifiers.toCamel(SqlIdentifiers.unquote(item.getUnquotedAliasName()));
            String qualifier = SqlIdentifiers.unquote(column.getTableName());
            String columnName = SqlIdentifiers.unquote(column.getColumnName());
            TableInfo info = byAlias.get(normalize(qualifier));
            if (!availableAliases.contains(normalize(qualifier)) || excluded(columnName)
                || (info != null && !hasColumn(info, columnName))
                || !SqlIdentifiers.PATTERN.matcher(columnName).matches()
                || !SqlIdentifiers.PATTERN.matcher(fieldKey).matches() || rootFieldKeys.contains(fieldKey)) {
                continue;
            }

            String actual = qualifier + SqlChars.QUALIFIER_SEPARATOR + columnName;
            String previous = columns.putIfAbsent(fieldKey, actual);
            if (previous != null && !previous.equalsIgnoreCase(actual)) {
                ambiguous.add(fieldKey);
            }
        }

        // 4. 移除对应多个来源列的字段，避免后续筛选使用错误的列
        ambiguous.forEach(columns::remove);
        return FilterStatement.builder()
            .statementId(statementId)
            .rootTable(rootName)
            .rootAlias(rootAlias)
            .columns(columns)
            .ambiguous(ambiguous)
            .whereBound(whereBound)
            .orderByBound(orderByBound)
            .build();
    }

    /**
     * 只取最外层单一 SELECT，允许 WITH 内部有独立查询
     *
     * @param statementId MyBatis 语句标识
     * @param sql         待解析 SQL
     * @return {@link PlainSelect} 最外层 SELECT
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static PlainSelect parseSelect(String statementId, String sql) {
        Statement parsed;
        try {
            parsed = CCJSqlParserUtil.parse(sql);
        } catch (JSQLParserException exception) {
            throw reject(statementId, "SQL 解析失败");
        }
        if (!(parsed instanceof PlainSelect select)) {
            throw reject(statementId, "外层查询不是单一 SELECT");
        }
        return select;
    }

    /**
     * 找到 MyBatis 已初始化的物理表元数据
     *
     * @param tableName SQL 表名
     * @return {@link TableInfo} 表元数据，找不到时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static TableInfo tableInfo(String tableName) {
        return TableInfoHelper.getTableInfos().stream()
            .filter(info -> info.getTableName().equalsIgnoreCase(tableName))
            .findFirst().orElse(null);
    }

    /**
     * 主表 DO 字段始终优先，包括未列在 SELECT 中的字段
     *
     * @param columns 字段映射
     * @param info    主表元数据
     * @param alias   主表别名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static void addRootColumns(Map<String, String> columns, TableInfo info, String alias) {
        if (!excluded(info.getKeyColumn())) {
            columns.put(info.getKeyProperty(), alias + SqlChars.QUALIFIER_SEPARATOR + info.getKeyColumn());
        }
        for (TableFieldInfo field : info.getFieldList()) {
            if (!excluded(field.getColumn())) {
                columns.putIfAbsent(field.getProperty(), alias + SqlChars.QUALIFIER_SEPARATOR + field.getColumn());
            }
        }
    }

    /**
     * 不开放基础设施维护列
     *
     * @param column 物理列名
     * @return {@code boolean} 是否排除
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static boolean excluded(String column) {
        return "tenant_id".equalsIgnoreCase(column) || "deleted".equalsIgnoreCase(column)
            || "version".equalsIgnoreCase(column);
    }

    /**
     * 按已有 TableInfo 核对输出别名引用的列，不查询数据库验证真实表结构
     *
     * @param info   表元数据
     * @param column 物理列
     * @return {@code boolean} 是否存在
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static boolean hasColumn(TableInfo info, String column) {
        return info.getKeyColumn().equalsIgnoreCase(column)
            || info.getFieldList().stream().map(TableFieldInfo::getColumn).anyMatch(column::equalsIgnoreCase);
    }

    /**
     * 读取物理表别名并校验可用于 SQL 列限定
     *
     * @param table       SQL 表
     * @param statementId MyBatis 语句标识
     * @return {@link String} 表别名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static String alias(Table table, String statementId) {
        String value = table.getAlias() == null ? SqlIdentifiers.unquote(table.getName())
            : SqlIdentifiers.unquote(table.getAlias().getName());
        if (!SqlIdentifiers.PATTERN.matcher(value).matches()) {
            throw reject(statementId, "表别名不合法");
        }
        return value;
    }

    /**
     * 比较 SQL 标识符时统一大小写
     *
     * @param value 标识符
     * @return {@link String} 小写值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static String normalize(String value) {
        return value.toLowerCase(Locale.ROOT);
    }

    /**
     * 报告 SQL 元数据异常
     *
     * @param statementId MyBatis 语句标识
     * @param reason      原因
     * @return {@link IllegalStateException} 启动异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static IllegalStateException reject(String statementId, String reason) {
        return new IllegalStateException("表格筛选 SQL 元数据校验失败：statementId=%s, reason=%s".formatted(statementId, reason));
    }
}
