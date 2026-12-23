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

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlIdentifiers;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlTextScanner;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterStatement;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterStatementRegistry;
import com.baomidou.mybatisplus.core.toolkit.PluginUtils;
import com.baomidou.mybatisplus.extension.plugins.inner.InnerInterceptor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;

import static cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlChars.*;

/**
 * 校验表格与 SQL 字段映射，将合法字段标记替换为实际列，不改参数
 * 须在租户和数据范围拦截器之前执行，异常标记拒绝执行
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-13
 */
@Slf4j
@RequiredArgsConstructor
public class FilterColumnInnerInterceptor implements InnerInterceptor {

    /**
     * 表格筛选注册表
     */
    private final FilterStatementRegistry statementRegistry;
    /**
     * 当前进程的字段占位符生成器
     */
    private final FilterFieldPlaceholder fieldPlaceholder;

    /**
     * 核对表格与 Mapper 的字段能力，再替换属于当前占位符生成器的字段标记
     * 即使没有筛选条件，只要传入 filterSql，也会先检查整张表的字段映射
     *
     * @param executor      当前 MyBatis 执行器
     * @param ms            当前语句
     * @param parameter     Mapper 参数，筛选参数须命名为 {@code filterSql}
     * @param rowBounds     当前分页范围
     * @param resultHandler 当前结果处理器
     * @param boundSql      待执行 SQL 和参数映射；校验通过后只替换 SQL 文本
     * @throws BizException 表格身份、字段标记、列映射或参数绑定不符合约束
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    @Override
    @SuppressWarnings({"rawtypes", "RedundantSuppression"})
    public void beforeQuery(Executor executor, MappedStatement ms, Object parameter, RowBounds rowBounds,
                            ResultHandler resultHandler, BoundSql boundSql) {
        // 1. 仅处理带筛选参数或字段标记的 SELECT，缺少表格标识时拒绝执行
        if (ms.getSqlCommandType() != SqlCommandType.SELECT) {
            return;
        }
        String sql = boundSql.getSql();
        TableFilterSql filterSql = filterSql(parameter);
        boolean hasMarker = sql.contains(FilterFieldPlaceholder.PREFIX);
        if (filterSql == null && !hasMarker) {
            return;
        }
        String tableKey = filterSql == null ? null : filterSql.getTableKey();
        if (filterSql == null || StringUtils.isBlank(tableKey)) {
            throw reject(ms.getId(), tableKey, null, "缺少带表格身份的 filterSql 参数");
        }

        // 2. 核对表格与 Mapper 的字段映射，空筛选也要检查整张表的字段能力
        FilterStatement statement = statementRegistry.pair(tableKey, ms.getId());
        if (!hasMarker) {
            return;
        }

        // 3. 保存原参数映射，只替换本进程生成且能唯一对应数据库列的字段标记
        int placeholdersBefore = SqlTextScanner.countJdbcPlaceholders(sql);
        List<ParameterMapping> mappingsBefore = List.copyOf(boundSql.getParameterMappings());
        if (placeholdersBefore != mappingsBefore.size()) {
            throw reject(ms.getId(), tableKey, null, "占位符与参数映射数量不一致");
        }
        Matcher matcher = FilterFieldPlaceholder.GENERIC_PATTERN.matcher(sql);
        StringBuilder replaced = new StringBuilder(sql.length());
        int cursor = 0;
        int matches = 0;
        while (matcher.find()) {
            String fieldKey = matcher.group(2);
            if (!isExecutableSqlPosition(sql, matcher.start())
                || (matcher.start() > 0 && SqlIdentifiers.isPart(sql.charAt(matcher.start() - 1)))
                || (matcher.end() < sql.length() && SqlIdentifiers.isPart(sql.charAt(matcher.end())))) {
                throw reject(ms.getId(), tableKey, fieldKey, "字段标记位于非可执行位置或嵌入标识符");
            }
            if (!fieldPlaceholder.owns(matcher.group(1))) {
                throw reject(ms.getId(), tableKey, fieldKey, "字段标记不属于当前进程");
            }
            String column = statement.column(fieldKey);
            if (statement.ambiguous().contains(fieldKey) || column == null) {
                throw reject(ms.getId(), tableKey, fieldKey, "字段没有唯一 SQL 列映射");
            }
            replaced.append(sql, cursor, matcher.start()).append(column);
            cursor = matcher.end();
            matches++;
        }
        replaced.append(sql, cursor, sql.length());
        if (matches == 0 || replaced.indexOf(FilterFieldPlaceholder.PREFIX) >= 0) {
            throw reject(ms.getId(), tableKey, null, "SQL 中有无法识别的字段标记");
        }

        // 4. 替换前后都核对参数数量与映射，防止字段替换改变参数绑定
        String finalSql = replaced.toString();
        if (SqlTextScanner.countJdbcPlaceholders(finalSql) != placeholdersBefore
            || !mappingsBefore.equals(boundSql.getParameterMappings())) {
            throw reject(ms.getId(), tableKey, null, "替换改变了参数绑定");
        }
        PluginUtils.mpBoundSql(boundSql).sql(finalSql);
        if (!mappingsBefore.equals(boundSql.getParameterMappings())
            || SqlTextScanner.countJdbcPlaceholders(boundSql.getSql()) != mappingsBefore.size()) {
            throw reject(ms.getId(), tableKey, null, "替换后参数映射不一致");
        }
    }

    /**
     * 查找固定命名的 Mapper 参数
     *
     * @param parameter MyBatis 参数
     * @return {@link TableFilterSql} 筛选结果，缺失时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static TableFilterSql filterSql(Object parameter) {
        if (parameter instanceof Map<?, ?> named && named.containsKey("filterSql")
            && named.get("filterSql") instanceof TableFilterSql value) {
            return value;
        }
        return null;
    }

    /**
     * 扫描到目标位置，判断其是否位于字符串、带引号的标识符或注释之外
     * 识别成对引号、美元字符串和嵌套块注释，不处理反斜杠字符串转义
     *
     * @param sql      待检查 SQL
     * @param position 目标位置
     * @return {@code boolean} 是否处于可执行 SQL 片段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static boolean isExecutableSqlPosition(String sql, int position) {
        // 1. 记录引号和注释状态
        boolean singleQuoted = false;
        boolean doubleQuoted = false;
        boolean lineComment = false;
        int blockCommentDepth = 0;
        String dollarQuoteTag = null;

        // 2. 从 SQL 开头扫描到目标位置，跟踪成对引号和嵌套注释
        for (int index = 0; index < position; index++) {
            char current = sql.charAt(index);
            char next = index + 1 < position ? sql.charAt(index + 1) : NO_NEXT_CHAR;

            if (dollarQuoteTag != null) {
                // $tag$ ... $tag$ 中间的同名文本不是列引用
                if (sql.startsWith(dollarQuoteTag, index)) {
                    index += dollarQuoteTag.length() - 1;
                    dollarQuoteTag = null;
                }
                continue;
            }

            if (lineComment) {
                // 单行注释持续到换行符
                if (current == LINE_FEED || current == CARRIAGE_RETURN) {
                    lineComment = false;
                }
                continue;
            }

            if (blockCommentDepth > 0) {
                // PostgreSQL 块注释可以嵌套，深度回到 0 才算出了注释
                if (current == BLOCK_COMMENT_SLASH && next == BLOCK_COMMENT_STAR) {
                    blockCommentDepth++;
                    index++;
                } else if (current == BLOCK_COMMENT_STAR && next == BLOCK_COMMENT_SLASH) {
                    blockCommentDepth--;
                    index++;
                }
                continue;
            }

            if (singleQuoted) {
                // '' 是转义，不是结束，否则 WHERE col = ''' 会提前跳出字符串
                if (current == STRING_QUOTE && next == STRING_QUOTE) {
                    index++;
                } else if (current == STRING_QUOTE) {
                    singleQuoted = false;
                }
                continue;
            }

            if (doubleQuoted) {
                if (current == IDENTIFIER_QUOTE && next == IDENTIFIER_QUOTE) {
                    index++;
                } else if (current == IDENTIFIER_QUOTE) {
                    doubleQuoted = false;
                }
                continue;
            }

            if (current == LINE_COMMENT_DASH && next == LINE_COMMENT_DASH) {
                lineComment = true;
                index++;
            } else if (current == BLOCK_COMMENT_SLASH && next == BLOCK_COMMENT_STAR) {
                blockCommentDepth = 1;
                index++;
            } else if (current == STRING_QUOTE) {
                singleQuoted = true;
            } else if (current == IDENTIFIER_QUOTE) {
                doubleQuoted = true;
            } else if (current == DOLLAR_QUOTE) {
                dollarQuoteTag = dollarQuoteTagAt(sql, index, position);
                if (dollarQuoteTag != null) {
                    index += dollarQuoteTag.length() - 1;
                }
            }
        }
        // 3. 根据结束时的状态判断目标位置是否处于可执行正文
        return !singleQuoted && !doubleQuoted && !lineComment && blockCommentDepth == 0 && dollarQuoteTag == null;
    }

    /**
     * 读取 PostgreSQL 美元字符串的起始标签，例如 {@code $$} 或 {@code $body$}
     *
     * @param sql      待检查 SQL
     * @param start    美元符起始位置
     * @param boundary 本次扫描边界
     * @return {@link String} 完整标签（如 {@code $$}、{@code $body$}），不是合法标签时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static String dollarQuoteTagAt(String sql, int start, int boundary) {
        int end = start + 1;
        while (end < boundary && sql.charAt(end) != DOLLAR_QUOTE) {
            char value = sql.charAt(end);
            boolean validTagChar = end == start + 1
                ? SqlIdentifiers.isStart(value)
                : SqlIdentifiers.isPart(value);
            if (!validTagChar) {
                return null;
            }
            end++;
        }
        if (end >= boundary || sql.charAt(end) != DOLLAR_QUOTE) {
            return null;
        }
        return sql.substring(start, end + 1);
    }

    /**
     * 记录 SQL 字段映射失败，不向用户暴露内部标识
     *
     * @param statementId MyBatis 语句标识
     * @param tableKey    表格标识
     * @param fieldKey    字段标识
     * @param reason      内部原因
     * @return {@link BizException} 业务异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static BizException reject(String statementId, String tableKey, String fieldKey, String reason) {
        log.warn("高级筛选字段替换被拒绝 tableKey={} statementId={} fieldKey={} reason={}",
            tableKey, statementId, fieldKey, reason);
        return BizException.i18n("system.table-filter.runtime.unavailable");
    }
}
