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

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.filter.FilterSubmitTarget;
import cn.zclabs.panova.infrastructure.tablefilter.TableFilterSql;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.session.SqlSessionFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.annotation.AnnotationUtils;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 启动时按 Mapper statementId 登记探针展开的 SQL 字段映射，运行时缓存成功的表格配对
 * 不遍历动态 SQL 的所有分支，也不执行数据库查询
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-13
 */
@Slf4j
public class FilterStatementRegistry implements SmartInitializingSingleton {

    /**
     * Mapper 参数的固定名称
     */
    private static final String FILTER_SQL_PARAMETER = "filterSql";

    /**
     * SQL 会话工厂在启动期读取
     */
    private final ObjectProvider<SqlSessionFactory> factories;

    /**
     * 表格目录用于首次配对
     */
    private final FilterableTableRegistry tables;

    /**
     * statementId 到 SQL 字段映射
     */
    private volatile Map<String, FilterStatement> statements = Map.of();

    /**
     * 仅缓存成功的表格和 SQL 配对
     */
    private final Set<Pair> checked = ConcurrentHashMap.newKeySet();

    /**
     * 构造 SQL 注册表
     *
     * @param factories SQL 会话工厂
     * @param tables    表格目录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    public FilterStatementRegistry(ObjectProvider<SqlSessionFactory> factories, FilterableTableRegistry tables) {
        this.factories = factories;
        this.tables = tables;
    }

    /**
     * 查找已解析的 SQL
     *
     * @param statementId MyBatis 语句标识
     * @return {@link FilterStatement} SQL 字段映射，未注册时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    public FilterStatement byStatementId(String statementId) {
        return statements.get(statementId);
    }

    /**
     * 首次配对时检查表格目录中的全部 FILTER 字段，以及已开放的动态排序绑定
     * 成功结果在当前实例中复用；这里只核对字段能力，不校验页面权限
     *
     * @param tableKey    表格标识
     * @param statementId MyBatis 语句标识
     * @return {@link FilterStatement} 已验证的 SQL 字段映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    public FilterStatement pair(String tableKey, String statementId) {
        // 1. 确认表格标识和 SQL 已登记，已校验过的配对直接复用
        if (StringUtils.isBlank(tableKey)) {
            throw reject(tableKey, statementId, null, "缺少表格身份");
        }
        FilterStatement statement = byStatementId(statementId);
        if (statement == null) {
            throw reject(tableKey, statementId, null, "SQL 未登记");
        }
        Pair pair = new Pair(tableKey, statementId);
        if (!checked.contains(pair)) {
            // 2. 首次配对时检查全部 FILTER 字段，包括本次请求未提交的字段
            FilterableTableDefinition table;
            try {
                table = tables.require(tableKey);
            } catch (RuntimeException exception) {
                throw reject(tableKey, statementId, null, "表格未登记");
            }
            for (FilterFieldDefinition field : table.fields()) {
                // QUERY 字段由业务查询处理，不参与 FILTER 物理列配对
                if (field.submitTarget() != FilterSubmitTarget.FILTER) {
                    continue;
                }
                if (statement.ambiguous().contains(field.fieldKey())) {
                    throw reject(tableKey, statementId, field.fieldKey(), "SQL 字段来源有歧义");
                }
                if (statement.column(field.fieldKey()) == null) {
                    throw reject(tableKey, statementId, field.fieldKey(), "SQL 缺少字段映射");
                }
            }

            // 3. 同时确认动态排序已绑定，全部通过后才缓存配对结果
            if (table.sorting() && !statement.orderByBound()) {
                throw reject(tableKey, statementId, null, "SQL 缺少排序参数");
            }
            checked.add(pair);
        }
        return statement;
    }

    /**
     * 在单例初始化完成后展开带 filterSql 参数的 SELECT，登记字段与排序绑定
     * 探针不能展开、缺少筛选绑定或语句重复时阻止启动，页面字段留待运行时配对
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    @Override
    public void afterSingletonsInstantiated() {
        // 启动期只登记 SQL 映射；页面字段能力留到首次实际配对时校验
        Map<String, FilterStatement> parsed = new LinkedHashMap<>();
        for (SqlSessionFactory factory : factories.stream().toList()) {
            for (String statementId : factory.getConfiguration().getMappedStatementNames()) {
                if (!statementId.contains(Chars.DOT)) {
                    continue;
                }
                MappedStatement statement = factory.getConfiguration().getMappedStatement(statementId, false);
                if (statement.getSqlCommandType() != SqlCommandType.SELECT) {
                    continue;
                }
                Method method = mapperMethod(statement.getId());
                if (method == null || !hasFilterSql(method)) {
                    continue;
                }
                if (parsed.containsKey(statement.getId())) {
                    throw new IllegalStateException("筛选 SQL 重复注册：%s".formatted(statement.getId()));
                }
                BoundSql boundSql = probe(statement, method);
                String sql = boundSql.getSql();
                boolean whereBound = sql.contains(TableFilterSql.FILTER_BINDING_MARKER);
                boolean orderByBound = sql.contains(TableFilterSql.SORTING_BINDING_MARKER);
                if (!whereBound) {
                    throw new IllegalStateException("筛选 SQL 未使用 filterSql.where：%s".formatted(statement.getId()));
                }
                parsed.put(statement.getId(), FilterStatementParser.parse(statement.getId(), sql, true, orderByBound));
            }
        }
        statements = Map.copyOf(parsed);
        log.info("筛选 SQL 注册完成 statementCount={}", statements.size());
    }

    /**
     * 从 statementId 查找对应 Mapper 方法
     *
     * @param statementId MyBatis 语句标识
     * @return {@link Method} Mapper 方法，非 Mapper 语句返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static Method mapperMethod(String statementId) {
        int separator = statementId.lastIndexOf(Chars.DOT);
        if (separator < 0) {
            return null;
        }
        try {
            Class<?> mapper = Class.forName(statementId.substring(0, separator));
            for (Method method : mapper.getMethods()) {
                if (method.getName().equals(statementId.substring(separator + 1))) {
                    return method;
                }
            }
        } catch (ClassNotFoundException ignored) {
            return null;
        }
        return null;
    }

    /**
     * 仅带固定名称的 TableFilterSql 参数参与筛选注册
     *
     * @param method Mapper 方法
     * @return {@code boolean} 是否含筛选参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static boolean hasFilterSql(Method method) {
        for (Parameter parameter : method.getParameters()) {
            if (parameter.getType() == TableFilterSql.class) {
                Param annotation = AnnotationUtils.findAnnotation(parameter, Param.class);
                if (annotation == null || !FILTER_SQL_PARAMETER.equals(annotation.value())) {
                    throw new IllegalStateException("筛选 SQL 参数必须命名为 filterSql：%s".formatted(method));
                }
                return true;
            }
        }
        return false;
    }

    /**
     * 用固定标记展开动态 SQL，不连接数据库
     *
     * @param statement MyBatis 语句
     * @param method    Mapper 方法
     * @return {@link BoundSql} 展开后的 SQL
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static BoundSql probe(MappedStatement statement, Method method) {
        Map<String, Object> args = new HashMap<>();
        for (Parameter parameter : method.getParameters()) {
            Param named = AnnotationUtils.findAnnotation(parameter, Param.class);
            if (named != null) {
                args.put(named.value(), dummy(parameter.getType(), statement.getId()));
            }
        }
        try {
            return statement.getBoundSql(args);
        } catch (RuntimeException exception) {
            throw new IllegalStateException("筛选 SQL 无法完成启动绑定校验：%s".formatted(statement.getId()), exception);
        }
    }

    /**
     * 为筛选参数提供绑定标记，为其他参数提供无业务含义的探针值
     * 非字符串、整数类型须能通过无参构造器创建，不执行 Mapper 或数据库操作
     *
     * @param type        Mapper 参数类型
     * @param statementId MyBatis 语句标识
     * @return {@link Object} 探针值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static Object dummy(Class<?> type, String statementId) {
        // 探针只生成带标记的绑定参数，不执行 Mapper SQL 或访问数据库
        if (type == TableFilterSql.class) {
            return TableFilterSql.bindingProbe();
        }
        if (type == String.class) {
            return Chars.EMPTY;
        }
        if (type == Long.class || type == long.class) {
            return 0L;
        }
        if (type == Integer.class || type == int.class) {
            return 0;
        }
        try {
            return type.getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("筛选 SQL 参数无法用于启动绑定校验：%s -> %s"
                .formatted(statementId, type.getName()), exception);
        }
    }

    /**
     * 记录服务端配对失败信息，客户端只收到通用提示
     *
     * @param tableKey    表格标识
     * @param statementId MyBatis 语句标识
     * @param fieldKey    缺失或歧义字段
     * @param reason      内部原因
     * @return {@link BizException} 业务异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private static BizException reject(String tableKey, String statementId, String fieldKey, String reason) {
        log.warn("表格筛选 SQL 配对失败 tableKey={} statementId={} fieldKey={} reason={}", tableKey, statementId, fieldKey, reason);
        return BizException.i18n("system.table-filter.runtime.unavailable");
    }

    /**
     * 成功配对的缓存键
     *
     * @param tableKey    表格标识
     * @param statementId MyBatis 语句标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private record Pair(String tableKey, String statementId) {
    }
}
