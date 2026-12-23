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

package cn.zclabs.panova.infrastructure.datascope;

import cn.zclabs.panova.common.context.DataScopeContext;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeCompiler;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceRegistry;
import cn.zclabs.panova.infrastructure.datascope.write.DataScopeWriteVerifyInnerInterceptor;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlParameterMarker;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlTextScanner;
import cn.zclabs.panova.infrastructure.tablefilter.FilterFieldPlaceholder;
import com.baomidou.mybatisplus.core.toolkit.PluginUtils;
import com.baomidou.mybatisplus.extension.plugins.inner.BaseMultiTableInnerInterceptor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.delete.Delete;
import net.sf.jsqlparser.statement.insert.Insert;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.update.Update;
import org.apache.commons.lang3.StringUtils;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.reflection.property.PropertyTokenizer;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;
import org.apache.ibatis.type.ArrayTypeHandler;
import org.apache.ibatis.type.JdbcType;

import java.sql.Connection;
import java.util.*;
import java.util.regex.Matcher;

/**
 * 为已登记资源表追加数据范围条件，读取使用 READ，UPDATE、DELETE 目标表使用 WRITE
 * WRITE 查询上下文覆盖读取规则，INSERT 写入后的权限由 {@link DataScopeWriteVerifyInnerInterceptor} 复查
 * UNSCOPED 跳过改写，缺失上下文时拒绝资源访问；租户隔离由独立拦截器处理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Slf4j
@RequiredArgsConstructor
public class DataScopeInnerInterceptor extends BaseMultiTableInnerInterceptor {

    /**
     * BoundSql 附加参数中的改写标记键，标记值必须与本组件持有的对象相同
     */
    static final String REWRITTEN_FLAG = "_DATA_SCOPE_REWRITTEN";

    /**
     * 按对象身份核对的改写标记，普通布尔值或同名字符串不表示已经完成改写
     */
    static final Object REWRITTEN_MARKER = new Object();

    /**
     * 追加数据范围参数的名称前缀
     */
    static final String PARAM_NAME_PREFIX = "__dataScope_";

    /**
     * 参数序号的最大位数，防止异常标记导致整数溢出
     */
    private static final int MAX_MARKER_DIGITS = 9;

    /**
     * 绑定授权 ID 数组，无状态可共享
     */
    private static final ArrayTypeHandler ARRAY_TYPE_HANDLER = new ArrayTypeHandler();

    /**
     * 按物理表查找已登记的数据资源
     */
    private final DataResourceRegistry dataResourceRegistry;
    /**
     * 编译当前用户的资源范围条件
     */
    private final DataScopeCompiler dataScopeCompiler;

    /**
     * 查询执行前改写资源表条件，并同步更新 JDBC 参数映射
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    @Override
    @SuppressWarnings({"rawtypes", "RedundantSuppression"})
    public void beforeQuery(Executor executor, MappedStatement mappedStatement, Object parameter, RowBounds rowBounds,
                            ResultHandler resultHandler, BoundSql boundSql) {
        rewrite(mappedStatement, boundSql);
    }

    /**
     * 写入语句预编译前处理 UPDATE、DELETE 和 INSERT，不在此回调重复处理查询
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    @Override
    public void beforePrepare(StatementHandler statementHandler, Connection connection, Integer transactionTimeout) {
        PluginUtils.MPStatementHandler handler = PluginUtils.mpStatementHandler(statementHandler);
        MappedStatement mappedStatement = handler.mappedStatement();
        SqlCommandType type = mappedStatement.getSqlCommandType();
        if (type != SqlCommandType.UPDATE && type != SqlCommandType.DELETE && type != SqlCommandType.INSERT) {
            return;
        }
        rewrite(mappedStatement, handler.boundSql());
    }

    /**
     * 为 SELECT 主体和 WITH 读取部分传入 READ 操作标签，表级条件可由 WRITE 上下文覆盖
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    @Override
    protected void processSelect(Select select, int index, String sql, Object parserContext) {
        processSelectBody(select, DataScopeAction.READ.name());
        if (select.getWithItemsList() == null) {
            return;
        }

        select.getWithItemsList().forEach(item -> processSelectBody(item.getSelect(), DataScopeAction.READ.name()));
    }

    /**
     * UPDATE 目标表按 WRITE 收窄，SET 中直接识别到的 SELECT 默认按 READ 处理
     * 本回调约束更新前可操作的记录，更新后的归属和筛选值仍需提交前复查
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    @Override
    protected void processUpdate(Update update, int index, String sql, Object parserContext) {
        // 1. 按 SET 顺序处理赋值中的直接子查询，读取来源默认使用 READ 规则
        if (update.getUpdateSets() != null) {
            update.getUpdateSets().stream()
                .flatMap(set -> set.getValues().stream())
                .filter(Select.class::isInstance)
                .map(Select.class::cast)
                .forEach(select -> processSelectBody(select, DataScopeAction.READ.name()));
        }

        // 2. 为目标表追加 WRITE 条件，限制本次更新可操作的旧记录
        update.setWhere(andExpression(update.getTable(), update.getWhere(), DataScopeAction.WRITE.name()));
    }

    /**
     * 将 DELETE 目标表的 WRITE 条件与原 WHERE 条件合并，限制可删除的旧记录
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    @Override
    protected void processDelete(Delete delete, int index, String sql, Object parserContext) {
        delete.setWhere(andExpression(delete.getTable(), delete.getWhere(), DataScopeAction.WRITE.name()));
    }

    /**
     * INSERT 目标记录不通过 WHERE 校验，读取来源默认按 READ 处理
     * 写入目标在事务提交前复查，本回调不承担新记录归属校验
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    @Override
    protected void processInsert(Insert insert, int index, String sql, Object parserContext) {
        if (insert.getSelect() == null) {
            return;
        }

        processSelectBody(insert.getSelect(), DataScopeAction.READ.name());
    }

    /**
     * 编译已登记资源表的数据范围条件，READ 标签在 WRITE 查询上下文中改用 WRITE 规则
     * 未登记表返回空值，原表条件由基类合并
     *
     * @return {@link Expression} 数据范围条件，未注册表返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    @Override
    public Expression buildTableExpression(Table table, Expression where, String whereSegment) {
        DataResourceMetadata resource = dataResourceRegistry.findByTableName(table.getName()).orElse(null);
        if (resource == null) {
            return null;
        }
        String qualifier = table.getAlias() == null ? table.getName() : table.getAlias().getName();
        DataScopeAction action = DataScopeAction.valueOf(whereSegment);
        DataScopeContext context = DataScopeContextHolder.get();
        if (action == DataScopeAction.READ && context != null && context.isWriteScoped()) {
            action = DataScopeAction.WRITE;
        }
        return dataScopeCompiler.compile(resource, action, qualifier);
    }

    /**
     * 改写受控 SQL 并绑定授权参数，同一 BoundSql 只改写一次，UNSCOPED 跳过
     * 上下文无效、SQL 解析失败或参数不一致时拒绝执行
     *
     * @param mappedStatement 当前 MyBatis 语句及配置
     * @param boundSql        待添加权限条件的 SQL 与参数
     * @throws BizException 上下文无效、资源 SQL 无法解析或参数标记不一致时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private void rewrite(MappedStatement mappedStatement, BoundSql boundSql) {
        // 1. 跳过已改写或明确豁免的 SQL，已建立但不完整的上下文直接拒绝
        if (isRewrittenByThisInterceptor(boundSql)) {
            return;
        }
        DataScopeContext context = DataScopeContextHolder.get();
        if (context != null && context.isUnscoped()) {
            return;
        }
        // 已建立但不完整的上下文立即拒绝，缺失上下文在识别出受控表后拒绝
        if (context != null && !context.isComplete()) {
            throw deny(mappedStatement.getId(), "数据范围上下文不完整");
        }

        // 2. 只处理引用受控表的 SQL，这类访问必须具备数据范围上下文
        String sql = boundSql.getSql();
        Collection<String> tables = dataResourceRegistry.tableNames();
        if (!SqlTextScanner.mentionsAny(sql, tables)) {
            return;
        }
        if (context == null) {
            throw deny(mappedStatement.getId(), "已登记业务表缺少数据范围上下文");
        }

        // 3. 为本条 SQL 编译权限条件，解析失败时同样清理编译器的线程状态
        dataScopeCompiler.beginStatement();
        String rewritten;
        try {
            rewritten = parserSingle(sql, mappedStatement.getId());
        } catch (RuntimeException exception) {
            dataScopeCompiler.drainParameters();
            if (SqlTextScanner.mentionsAny(sql, tables)) {
                throw deny(mappedStatement.getId(), "无法解析含资源表的 SQL");
            }
            return;
        }
        if (rewritten.contains(FilterFieldPlaceholder.PREFIX)) {
            dataScopeCompiler.drainParameters();
            throw deny(mappedStatement.getId(), "数据范围 SQL 里出现了筛选主表别名标记");
        }

        // 4. 保留原参数顺序绑定权限参数，全部成功后标记已改写
        bindParameters(mappedStatement, boundSql, rewritten, dataScopeCompiler.drainParameters());
        boundSql.setAdditionalParameter(REWRITTEN_FLAG, REWRITTEN_MARKER);
    }

    /**
     * 按 SQL 中的位置合并原参数与授权参数，保留原顺序并避免名称冲突
     * 授权标记重复、缺失、越界或位于字符串及注释中时拒绝绑定
     *
     * @param mappedStatement 当前语句配置
     * @param boundSql        原 SQL 和参数映射
     * @param rewritten       带授权参数标记的 SQL
     * @param params          按授权标记编号排列的参数值
     * @throws BizException 授权标记、SQL 问号或参数映射数量不一致时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private void bindParameters(MappedStatement mappedStatement, BoundSql boundSql,
                                String rewritten, List<Object> params) {
        // 1. 把授权标记替换为问号，记录每个问号在新 SQL 中的位置对应哪个参数
        Map<Integer, Integer> paramByPosition = HashMap.newHashMap(params.size());
        boolean[] seen = new boolean[params.size()];
        StringBuilder sql = new StringBuilder(rewritten.length());
        Matcher matcher = SqlParameterMarker.PATTERN.matcher(rewritten);
        int copied = 0;
        while (matcher.find()) {
            int paramIndex = parseMarkerIndex(matcher.group(1), params.size());
            // 每个参数只能出现一次，越界或重复都说明编译结果与参数不一致
            if (paramIndex < 0 || seen[paramIndex]) {
                throw deny(mappedStatement.getId(), "数据范围占位与参数数量不一致");
            }
            seen[paramIndex] = true;
            sql.append(rewritten, copied, matcher.start());
            paramByPosition.put(sql.length(), paramIndex);
            sql.append('?');
            copied = matcher.end();
        }
        sql.append(rewritten, copied, rewritten.length());
        String finalSql = sql.toString();
        if (paramByPosition.size() != params.size() || finalSql.contains(SqlParameterMarker.PREFIX)) {
            throw deny(mappedStatement.getId(), "数据范围占位与参数数量不一致");
        }

        // 2. 一次扫描得到全部 JDBC 问号，按问号顺序依次放入原参数或授权参数
        int[] placeholders = SqlTextScanner.jdbcPlaceholderPositions(finalSql);
        List<ParameterMapping> original = boundSql.getParameterMappings();
        if (placeholders.length != original.size() + params.size()) {
            throw deny(mappedStatement.getId(), "数据范围占位与参数映射数量不一致");
        }
        ParameterNameAllocator names = new ParameterNameAllocator(boundSql, original);
        List<ParameterMapping> mappings = new ArrayList<>(placeholders.length);
        int originalIndex = 0;
        int bound = 0;
        for (int placeholder : placeholders) {
            Integer paramIndex = paramByPosition.get(placeholder);
            if (paramIndex == null) {
                if (originalIndex >= original.size()) {
                    throw deny(mappedStatement.getId(), "数据范围占位与参数映射数量不一致");
                }
                mappings.add(original.get(originalIndex++));
                continue;
            }
            String name = names.next();
            Object value = params.get(paramIndex);
            mappings.add(scopeParameterMapping(mappedStatement, name, value));
            boundSql.setAdditionalParameter(name, value);
            bound++;
        }
        // 授权标记落在字符串或注释里时不会被识别为问号，必须拒绝
        if (bound != params.size()) {
            throw deny(mappedStatement.getId(), "数据范围占位与参数映射数量不一致");
        }
        PluginUtils.mpBoundSql(boundSql).sql(finalSql);
        PluginUtils.mpBoundSql(boundSql).parameterMappings(mappings);
    }

    /**
     * 根据非空授权参数构建映射，对象数组使用 JDBC ARRAY，其他值按运行时类型选择处理器
     *
     * @param mappedStatement 当前语句配置
     * @param name            附加参数名
     * @param value           非空授权参数，对象数组使用共享的 ArrayTypeHandler
     * @return {@link ParameterMapping} 参数映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static ParameterMapping scopeParameterMapping(MappedStatement mappedStatement, String name, Object value) {
        if (value instanceof Object[]) {
            return new ParameterMapping.Builder(mappedStatement.getConfiguration(), name, ARRAY_TYPE_HANDLER)
                .javaType(value.getClass())
                .jdbcType(JdbcType.ARRAY)
                .build();
        }
        return new ParameterMapping.Builder(mappedStatement.getConfiguration(), name, value.getClass()).build();
    }

    /**
     * 解析授权标记序号，越界或超长时返回 -1
     *
     * @param digits     由授权标记正则提取的数字序号文本
     * @param paramCount 本条语句的授权参数数量
     * @return {@code int} 参数序号；无效时为 -1
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static int parseMarkerIndex(String digits, int paramCount) {
        if (digits.length() > MAX_MARKER_DIGITS) {
            return -1;
        }
        int index = Integer.parseInt(digits);
        return index < paramCount ? index : -1;
    }

    /**
     * 通过本拦截器持有的对象标记判断是否已完成改写
     *
     * @param boundSql 当前 SQL 绑定信息
     * @return {@code boolean} 标记键存在且标记值与预设对象为同一引用时为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    static boolean isRewrittenByThisInterceptor(BoundSql boundSql) {
        return boundSql.hasAdditionalParameter(REWRITTEN_FLAG)
            && boundSql.getAdditionalParameter(REWRITTEN_FLAG) == REWRITTEN_MARKER;
    }

    /**
     * 为同一 SQL 的授权参数分配名称，避开原参数映射、根属性和已有附加参数
     * <p>
     * 原映射占用集合在构造时读取一次，生成序号持续递增，避免连续分配时复用名称
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    static final class ParameterNameAllocator {

        /**
         * 当前 SQL 绑定信息，用于在分配名称时检查最新附加参数
         */
        private final BoundSql boundSql;

        /**
         * 原映射的完整属性名及根属性名，防止附加参数遮蔽嵌套路径
         */
        private final Set<String> reserved = new HashSet<>();

        /**
         * 下一次尝试的名称序号，包括因冲突而跳过的序号
         */
        private int suffix;

        /**
         * 收集原映射占用的名称
         *
         * @param boundSql 已有附加参数的 SQL
         * @param mappings 原查询参数映射
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-21
         */
        ParameterNameAllocator(BoundSql boundSql, List<ParameterMapping> mappings) {
            this.boundSql = boundSql;
            for (ParameterMapping mapping : mappings) {
                if (mapping == null || StringUtils.isBlank(mapping.getProperty())) {
                    continue;
                }
                reserved.add(mapping.getProperty());
                String rootName = new PropertyTokenizer(mapping.getProperty()).getName();
                if (StringUtils.isNotBlank(rootName)) {
                    reserved.add(rootName);
                }
            }
        }

        /**
         * 返回下一个未占用的授权参数名，冲突时递增序号继续查找
         *
         * @return {@link String} 参数名
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-21
         */
        String next() {
            while (true) {
                String candidate = PARAM_NAME_PREFIX + suffix++;
                if (!reserved.contains(candidate) && !boundSql.hasAdditionalParameter(candidate)) {
                    return candidate;
                }
            }
        }
    }

    /**
     * 记录 Mapper 语句 ID 和拒绝原因，向调用方返回统一数据范围异常
     *
     * @param statementId 被拒绝的 Mapper 语句 ID
     * @param reason      可记录到日志的拒绝原因，调用方不应传入敏感参数或原始 SQL
     * @return {@link BizException} 数据范围拒绝异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private BizException deny(String statementId, String reason) {
        log.warn("数据范围拦截拒绝, statementId={}, reason={}", statementId, reason);
        return BizException.of(ResultCode.DATA_SCOPE_RUNTIME_DENIED);
    }
}
