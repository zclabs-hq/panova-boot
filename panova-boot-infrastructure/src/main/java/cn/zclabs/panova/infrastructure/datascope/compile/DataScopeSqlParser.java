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

import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlIdentifiers;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.delete.Delete;
import net.sf.jsqlparser.statement.select.FromItem;
import net.sf.jsqlparser.statement.select.Join;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.update.Update;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;

import java.util.List;
import java.util.Locale;

/**
 * 提取 SQL 外层目标表、别名和语法树，无法确认受支持的主表形式时返回 REJECT
 * 外层表不匹配不表示整条 SQL 无需授权，语法树只供当前语句使用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
public final class DataScopeSqlParser {

    private DataScopeSqlParser() {
    }

    /**
     * 外层主表解析结果
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public enum Outcome {

        /**
         * 外层主表满足调用方的目标表要求，表别名格式合法，结果携带当前语法树
         */
        MATCHED,

        /**
         * 外层主表不匹配，或 SELECT 没有 FROM，调用方仍需判断读取部分的资源访问
         */
        OTHER_TABLE,

        /**
         * 无法解析、语句形式不受支持、主表引用 CTE 或别名格式不合法
         */
        REJECT
    }

    /**
     * 解析结果
     *
     * @param outcome   命中、外层不匹配或拒绝
     * @param tableName 外层主表
     * @param alias     命中结果中的真实别名，未声明别名时使用表名
     * @param statement 命中工厂方法保存本次解析的语法树，其他工厂结果为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public record Result(Outcome outcome, String tableName, String alias, Statement statement) {

        /**
         * 校验命中结果必须具备非空表名和语法树，不额外校验其他状态的字段组合
         *
         * @param outcome   命中、跳过或拒绝
         * @param tableName 外层主表
         * @param alias     真实别名
         * @param statement 命中时的 {@link Statement}
         * @throws IllegalArgumentException MATCHED 结果缺少表名或语法树时
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-21
         */
        public Result {
            if (outcome == Outcome.MATCHED && (statement == null || StringUtils.isBlank(tableName))) {
                throw new IllegalArgumentException("命中登记表时必须带上解析后的 Statement 和表名");
            }
        }

        /**
         * 构造不携带表名、别名和语法树的拒绝结果
         *
         * @return {@link Result} 拒绝结果
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-21
         */
        public static Result reject() {
            return new Result(Outcome.REJECT, null, null, null);
        }

        /**
         * 构造外层不匹配结果，不据此判断子查询或其他表是否受控
         *
         * @param tableName 外层主表，没有 FROM 的查询可为空
         * @return {@link Result} 跳过结果
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-21
         */
        public static Result other(String tableName) {
            return new Result(Outcome.OTHER_TABLE, tableName, null, null);
        }

        /**
         * 保存已确认的主表、别名和语法树，语法树为空时改为拒绝结果
         *
         * @param tableName 外层主表
         * @param alias     真实别名
         * @param statement 本次 parse 得到的 {@link Statement}
         * @return {@link Result} 命中结果
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-21
         */
        public static Result matched(String tableName, String alias, Statement statement) {
            if (statement == null) {
                return reject();
            }
            return new Result(Outcome.MATCHED, tableName, alias, statement);
        }
    }

    /**
     * 解析 SELECT、UPDATE、DELETE 的外层主表，校验表名和别名
     * SELECT 没有 FROM 时返回外层不匹配，由调用方继续判断受控表访问
     *
     * @param sql           当前 SQL
     * @param expectedTable 预期的非 schema 限定表名，忽略大小写，为空时不限主表
     * @return {@link Result} 解析结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public static Result parse(String sql, String expectedTable) {
        // 1. 只接受能够确定单一外层主表的语句
        Statement parsed;
        try {
            parsed = CCJSqlParserUtil.parse(sql);
        } catch (JSQLParserException exception) {
            // 解析失败时返回拒绝结果，不推断权限条件的目标表
            return Result.reject();
        }
        PlainSelect plainSelect = asPlainSelect(parsed);
        if (plainSelect != null && plainSelect.getFromItem() == null) {
            // 没有 FROM 的 SELECT 仍可能通过子查询读取资源，不能据此认定整条语句无需授权
            return Result.other(null);
        }
        Table fromTable = outerTable(parsed, plainSelect);
        if (fromTable == null) {
            return Result.reject();
        }
        if (isOuterCommonTable(parsed, fromTable)) {
            return Result.reject();
        }

        // 2. 核对物理表与当前登记表，另一张表交给调用方判断是否允许跳过
        String tableName = SqlIdentifiers.unquote(fromTable.getName());
        if (StringUtils.isBlank(tableName)) {
            return Result.reject();
        }
        // 只报告外层表不匹配，由调用方继续处理其他表引用
        if (StringUtils.isNotBlank(expectedTable) && !expectedTable.equalsIgnoreCase(tableName)) {
            return Result.other(tableName);
        }
        String alias = fromTable.getAlias() != null
            ? SqlIdentifiers.unquote(fromTable.getAlias().getName())
            : tableName;

        // 3. 只把合法别名和本次单独生成的 SQL 解析结果交给改写器
        if (!SqlIdentifiers.PATTERN.matcher(alias).matches()) {
            return Result.reject();
        }
        return Result.matched(tableName, alias, parsed);
    }

    /**
     * 按受支持的语句形式提取外层目标表，不将派生表或集合查询当作物理主表
     *
     * @param parsed      语句
     * @param plainSelect 已拆出的单一 SELECT，可空
     * @return {@link Table} 外层主表；无法确认时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static Table outerTable(Statement parsed, PlainSelect plainSelect) {
        if (plainSelect != null) {
            FromItem fromItem = plainSelect.getFromItem();
            return fromItem instanceof Table table ? table : null;
        }
        if (parsed instanceof Update update) {
            return singleUpdateTable(update);
        }
        if (parsed instanceof Delete delete) {
            // 多表 DELETE 无法确定改写目标，拒绝执行
            if (delete.getTables() != null && delete.getTables().size() > 1) {
                return null;
            }
            return delete.getTable();
        }
        return null;
    }

    /**
     * 提取可表示为 PlainSelect 的查询，集合查询或非查询语句返回空值
     *
     * @param parsed 语句
     * @return {@link PlainSelect} 单一 SELECT；UNION 或非查询时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static PlainSelect asPlainSelect(Statement parsed) {
        if (parsed instanceof PlainSelect plainSelect) {
            return plainSelect;
        }
        if (parsed instanceof Select select) {
            try {
                return select.getPlainSelect();
            } catch (ClassCastException | IllegalArgumentException ignored) {
                return null;
            }
        }
        return null;
    }

    /**
     * 仅接受不带 FROM 和 JOIN 的 UPDATE，其他形式按本组件不支持处理
     *
     * @param update UPDATE 语句
     * @return {@link Table} 单一目标表；多表或 UPDATE FROM 时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static Table singleUpdateTable(Update update) {
        if (update.getTable() == null || update.getFromItem() != null) {
            return null;
        }
        if (hasJoin(update.getStartJoins()) || hasJoin(update.getJoins())) {
            return null;
        }
        return update.getTable();
    }

    /**
     * 判断是否声明了 JOIN，不分析其表名或连接条件
     *
     * @param joins JOIN 列表
     * @return {@code boolean} 有 JOIN 时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static boolean hasJoin(List<Join> joins) {
        return ObjectUtils.isNotEmpty(joins);
    }

    /**
     * 判断无 schema 限定的外层表名是否匹配当前 SELECT 的 CTE 名称
     *
     * @param statement 已解析语句
     * @param table     外层表
     * @return {@code boolean} 外层表是 CTE 时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static boolean isOuterCommonTable(Statement statement, Table table) {
        if (!(statement instanceof Select select) || StringUtils.isNotBlank(table.getSchemaName())
            || select.getWithItemsList() == null) {
            return false;
        }
        String tableName = normalizeTableName(table);
        return select.getWithItemsList().stream()
            .filter(item -> item.getAlias() != null)
            .map(item -> SqlIdentifiers.unquote(item.getAlias().getName()).trim().toLowerCase(Locale.ROOT))
            .anyMatch(tableName::equals);
    }

    /**
     * 读取表名的非 schema 部分，去除引号及首尾空白，再按 Locale.ROOT 转为小写
     *
     * @param table JSqlParser 表对象
     * @return {@link String} 规范化表名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static String normalizeTableName(Table table) {
        return SqlIdentifiers.unquote(table.getName()).trim().toLowerCase(Locale.ROOT);
    }
}
