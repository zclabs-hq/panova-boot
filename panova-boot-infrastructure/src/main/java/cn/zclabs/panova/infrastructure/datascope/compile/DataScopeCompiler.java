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

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.DataScopeType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.filter.FilterExpression;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.datascope.DataScopeAction;
import cn.zclabs.panova.infrastructure.datascope.DataScopeRuntimeProvider;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlCondition;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlIdentifiers;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlParameterMarker;
import cn.zclabs.panova.infrastructure.tablefilter.compile.ResourceFilterCompiler;
import lombok.RequiredArgsConstructor;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;

import java.util.*;
import java.util.function.Function;

/**
 * 将当前用户的数据范围编译为 SQL，单角色内取“结构范围 AND 授权筛选”，多角色间取 OR
 * 无效规则仅拒绝当前角色分支；授权参数由 SQL 拦截器绑定，租户隔离独立处理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@RequiredArgsConstructor
public class DataScopeCompiler {

    /**
     * 连接同一角色内的数据范围条件
     */
    private static final String SQL_AND = " AND ";

    /**
     * 合并不同角色的数据范围分支
     */
    private static final String SQL_OR = " OR ";

    /**
     * 当前线程正在改写的 SQL 共用的授权参数，编号覆盖语句中所有资源表
     * 调用方须在开始改写时清空，在成功或失败结束时取走并清理
     */
    private final ThreadLocal<List<Object>> pendingParameters = ThreadLocal.withInitial(ArrayList::new);

    /**
     * 读取当前用户的角色范围并展开组织、部门子树
     */
    private final DataScopeRuntimeProvider runtimeProvider;
    /**
     * 将角色授权筛选转换为带绑定参数的 SQL 条件
     */
    private final ResourceFilterCompiler resourceFilterCompiler;

    /**
     * 开始改写新语句前清空当前线程的授权参数，不保留上一条语句的标记编号
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public void beginStatement() {
        pendingParameters.get().clear();
    }

    /**
     * 取走本条语句编译出来的绑定参数，并清掉线程状态
     *
     * @return {@link List} 按授权标记编号排列的不可变参数列表，实际绑定顺序由 SQL 拦截器确定
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public List<Object> drainParameters() {
        List<Object> params = List.copyOf(pendingParameters.get());
        pendingParameters.remove();
        return params;
    }

    /**
     * 合并当前用户在指定资源、操作上的角色规则，缺少身份或有效授权时生成无行条件
     * 授权参数按语句编号排列，表达式解析失败时返回恒不成立条件
     *
     * @param resource  数据资源
     * @param action    READ 或 WRITE
     * @param qualifier 当前 SQL 中这张表的非空别名或表名，只接受合法标识符
     * @return {@link Expression} 带授权参数标记的条件，不能提供授权时为无行表达式
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public Expression compile(DataResourceMetadata resource, DataScopeAction action, String qualifier) {
        SqlCondition condition = compileCondition(resource, action, qualifier);
        int offset = pendingParameters.get().size();
        String sql = SqlParameterMarker.rebase(condition.sql(), offset);
        pendingParameters.get().addAll(condition.params());
        try {
            return CCJSqlParserUtil.parseCondExpression(sql);
        } catch (JSQLParserException exception) {
            return noRowsExpression();
        }
    }

    /**
     * 编译当前资源和操作的角色范围并集，按 SQL 和参数内容去重角色分支
     * <p>
     * 每次调用创建独立的编译缓存，组织、部门和授权筛选结果不会跨资源调用复用
     *
     * @param resource  当前 SQL 对应的数据资源
     * @param action    本次读取或写入动作
     * @param qualifier 非空表别名或表名，方法内校验标识符格式
     * @return {@link SqlCondition} 授权条件及按标记编号对应的参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private SqlCondition compileCondition(DataResourceMetadata resource, DataScopeAction action, String qualifier) {
        if (resource == null || action == null || !SqlIdentifiers.PATTERN.matcher(qualifier).matches()
            || !UserContextHolder.isPresent()) {
            return SqlCondition.noRows();
        }

        var workspace = UserContextHolder.peekSession();
        if (!resource.supportsWorkspace(workspace == null ? null : workspace.contextType())) {
            return SqlCondition.noRows();
        }
        // 1. 读取角色范围，没有规则时返回无行条件
        UserContext user = UserContextHolder.require();
        List<DataScopeAssignment> assignments = runtimeProvider.listAssignments(resource.code(), action);
        if (ObjectUtils.isEmpty(assignments)) {
            return SqlCondition.noRows();
        }
        CompileSession session = new CompileSession();
        List<String> branches = new ArrayList<>();
        List<Object> params = new ArrayList<>();

        // 2. 编译、重编号并去重每个角色分支
        Set<BranchKey> seenBranches = new LinkedHashSet<>();
        for (DataScopeAssignment assignment : assignments) {
            SqlCondition branch = compileBranch(user, resource, qualifier, assignment, session);
            if (!seenBranches.add(new BranchKey(branch.sql(), branch.params()))) {
                continue;
            }
            branches.add(Chars.LEFT_PAREN + SqlParameterMarker.rebase(branch.sql(), params.size()) + Chars.RIGHT_PAREN);
            params.addAll(branch.params());
        }

        // 3. 按 OR 合并去重后的角色分支，无行分支不抵消其他角色的授权
        if (branches.isEmpty()) {
            return SqlCondition.noRows();
        }

        String joined = String.join(SQL_OR, branches);
        return new SqlCondition(branches.size() == 1 ? joined : Chars.LEFT_PAREN + joined + Chars.RIGHT_PAREN, params);
    }

    /**
     * 编译单个角色的结构范围和授权筛选，无效配置只使当前分支失效
     * <p>
     * 范围缺少所需归属列、禁止附加筛选却配置了筛选，或必需筛选缺失时返回无行条件
     *
     * @param user       当前用户
     * @param resource   数据资源
     * @param qualifier  表别名
     * @param assignment 角色范围
     * @param session    当前资源编译中用于复用子树和筛选结果的缓存
     * @return {@link SqlCondition} 当前角色的条件，无效规则对应无行条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private SqlCondition compileBranch(UserContext user, DataResourceMetadata resource, String qualifier,
                                       DataScopeAssignment assignment, CompileSession session) {
        DataScopeType type = assignment.type();
        if (resource.doesNotSupport(type)) {
            return SqlCondition.noRows();
        }
        SqlCondition structural = compileStructural(user, resource, qualifier, type, assignment.ids(), session);
        boolean hasFilter = assignment.filter() != null && ObjectUtils.isNotEmpty(assignment.filter().getChildren());
        if (hasFilter && !type.allowsFilter()) {
            return SqlCondition.noRows();
        }
        if (type.requiresFilter() && !hasFilter) {
            return SqlCondition.noRows();
        }
        if (!hasFilter) {
            return structural;
        }
        SqlCondition filter = compileFilter(user, resource, qualifier, assignment.filter(), session);
        return and(structural, filter);
    }

    /**
     * 按范围类型生成归属列条件，并在当前编译内复用组织、部门子树
     * ALL 和 CUSTOM_FILTER 不限制结构范围，后者仍需授权筛选，租户隔离始终独立处理
     *
     * @param user     当前用户
     * @param resource 数据资源
     * @param alias    主表别名
     * @param type     范围类型
     * @param ids      自定义 ID
     * @param session  当前资源编译的子树和授权筛选缓存
     * @return {@link SqlCondition} 结构条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private SqlCondition compileStructural(UserContext user, DataResourceMetadata resource,
                                           String alias, DataScopeType type, List<Long> ids, CompileSession session) {
        return switch (type) {
            case NONE -> SqlCondition.noRows();
            // CUSTOM_FILTER 的结构部分不限制行，后续仍须追加授权筛选
            case ALL, CUSTOM_FILTER -> SqlCondition.allRows();
            // 组织、部门类范围按用户所属的全部组织和部门计算，不只看主组织、主部门
            case ORG -> inColumn(alias, resource.orgColumn(), user.orgIds());
            case ORG_AND_CHILD ->
                inColumn(alias, resource.orgColumn(), session.expandOrganizations(user.orgIds(), true));
            case CHILD_ORG -> inColumn(alias, resource.orgColumn(), session.expandOrganizations(user.orgIds(), false));
            case DEPT -> inColumn(alias, resource.deptColumn(), user.deptIds());
            case DEPT_AND_CHILD -> inColumn(alias, resource.deptColumn(), session.expandDepartments(user.deptIds()));
            case MANAGED_DEPT_AND_CHILD ->
                inColumn(alias, resource.deptColumn(), session.expandDepartments(user.principalDeptIds()));
            case SELF -> inColumn(alias, resource.ownerColumn(), retainOne(user.userId()));
            // 本人的数据，以及所属各组织下级中的数据，所属组织本身不计入
            case SELF_AND_CHILD_ORG -> or(
                inColumn(alias, resource.ownerColumn(), retainOne(user.userId())),
                inColumn(alias, resource.orgColumn(), session.expandOrganizations(user.orgIds(), false)));
            case CUSTOM_ORG -> inColumn(alias, resource.orgColumn(), session.expandOrganizations(ids, true));
            case CUSTOM_DEPT -> inColumn(alias, resource.deptColumn(), session.expandDepartments(ids));
            case CUSTOM_USER -> inColumn(alias, resource.ownerColumn(), runtimeProvider.retainActiveTenantUsers(ids));
        };
    }

    /**
     * 编译角色授权筛选，在当前编译内按资源编码和筛选 JSON 复用结果
     * 资源不支持筛选时返回无行条件，无法生成缓存键时直接编译
     *
     * @param user      当前用户，归属字段按其结构范围计算
     * @param resource  数据资源
     * @param qualifier 表别名
     * @param filter    授权筛选
     * @param session   当前资源及表别名下的子树和授权筛选缓存
     * @return {@link SqlCondition} 筛选条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private SqlCondition compileFilter(UserContext user, DataResourceMetadata resource, String qualifier,
                                       FilterExpression.Group filter, CompileSession session) {
        if (!resource.supportsAuthorizationFilter()) {
            return SqlCondition.noRows();
        }
        String fingerprint = JsonUtils.toJson(filter);
        if (StringUtils.isNotBlank(fingerprint)) {
            AuthorizationFilterKey key = new AuthorizationFilterKey(resource.code(), fingerprint);
            SqlCondition cached = session.authorizationFilterCache.get(key);
            if (cached != null) {
                return cached;
            }
            SqlCondition compiled = compileAuthorizationFilter(user, resource, qualifier, filter, session);
            session.authorizationFilterCache.put(key, compiled);
            return compiled;
        }
        return compileAuthorizationFilter(user, resource, qualifier, filter, session);
    }

    /**
     * 按资源白名单编译授权筛选，校验失败仅拒绝当前角色分支
     * 归属范围统一交给 {@link #compileStructural} 生成
     *
     * @param user      当前用户，归属字段按其结构范围计算
     * @param resource  数据资源
     * @param qualifier 表别名
     * @param filter    授权筛选
     * @param session   当前资源编译的子树缓存
     * @return {@link SqlCondition} 筛选条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private SqlCondition compileAuthorizationFilter(UserContext user, DataResourceMetadata resource, String qualifier,
                                                    FilterExpression.Group filter, CompileSession session) {
        // 归属字段的值是范围类型，直接复用结构范围的条件生成和子树缓存，不另写一套归属判断
        Function<DataScopeType, SqlCondition> scopeConditions =
            type -> compileStructural(user, resource, qualifier, type, List.of(), session);

        try {
            return resourceFilterCompiler.compileResourceCondition(resource, qualifier, filter, scopeConditions);
        } catch (BizException exception) {
            return SqlCondition.noRows();
        }
    }

    /**
     * 生成拒绝访问的 SQL 表达式，固定表达式无法解析时中止编译
     *
     * @return {@link Expression} 恒不成立的条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private Expression noRowsExpression() {
        try {
            return CCJSqlParserUtil.parseCondExpression(SqlCondition.NO_ROWS_SQL);
        } catch (JSQLParserException exception) {
            throw new IllegalStateException("无法解析无行条件");
        }
    }

    /**
     * 将有效 ID 去空、去重并排序后绑定为 Long 数组，使用 ANY 条件
     * 缺少列名或有效 ID 时返回无行条件
     *
     * @param alias  主表别名
     * @param column 物理列
     * @param ids    候选归属 ID，可为空或包含空值
     * @return {@link SqlCondition} 条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static SqlCondition inColumn(String alias, String column, Collection<Long> ids) {
        if (StringUtils.isBlank(column) || ObjectUtils.isEmpty(ids)) {
            return SqlCondition.noRows();
        }
        // 按内容固定 ID 顺序，使仅元素顺序不同的角色分支也能去重
        Long[] values = ids.stream()
            .filter(Objects::nonNull)
            .distinct()
            .sorted()
            .toArray(Long[]::new);
        if (values.length == 0) {
            return SqlCondition.noRows();
        }
        String sql = qualify(alias, column) + " = ANY(" + SqlParameterMarker.at(0) + Chars.RIGHT_PAREN;
        // 强制作为单个参数，避免 List.of 把数组展开为可变参数
        return new SqlCondition(sql, List.of((Object) values));
    }

    /**
     * 用 OR 合并两支条件；无行分支不影响另一支
     *
     * @param left  左支
     * @param right 右支
     * @return {@link SqlCondition} 条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static SqlCondition or(SqlCondition left, SqlCondition right) {
        if (left.isNoRows()) {
            return right;
        }
        if (right.isNoRows()) {
            return left;
        }
        return combineConditions(left, right, SQL_OR);
    }

    /**
     * 用 AND 合并结构范围和授权筛选；任一侧无行时整支无行
     *
     * @param left  结构范围
     * @param right 授权筛选
     * @return {@link SqlCondition} 条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static SqlCondition and(SqlCondition left, SqlCondition right) {
        if (left.isNoRows() || right.isNoRows()) {
            return SqlCondition.noRows();
        }
        // 1 = 1 不会收窄结果
        if (left.isAllRows()) {
            return right;
        }
        if (right.isAllRows()) {
            return left;
        }
        return combineConditions(left, right, SQL_AND);
    }

    /**
     * 按给定运算符拼接两支条件，将右侧参数标记编号偏移到左侧参数之后
     *
     * @param left     左支条件
     * @param right    右支条件
     * @param operator SQL 逻辑运算符
     * @return {@link SqlCondition} 参数顺序与占位符一致的新条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static SqlCondition combineConditions(SqlCondition left, SqlCondition right, String operator) {
        List<Object> params = new ArrayList<>(left.params());
        params.addAll(right.params());
        String sql = Chars.LEFT_PAREN + left.sql() + Chars.RIGHT_PAREN + operator
            + Chars.LEFT_PAREN + SqlParameterMarker.rebase(right.sql(), left.params().size()) + Chars.RIGHT_PAREN;
        return new SqlCondition(sql, params);
    }

    /**
     * 拼接表别名或表名与物理列名，本方法不另行校验或转义标识符
     *
     * @param alias  已校验的主表别名或表名
     * @param column 资源元数据提供的可信物理列名
     * @return {@link String} 可执行列引用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static String qualify(String alias, String column) {
        return alias + Chars.DOT + column;
    }

    /**
     * 将非空归属 ID 转为单元素集合，缺失归属保持空范围
     *
     * @param id 当前用户 ID，可为空
     * @return {@link Set} 单元素集合或空集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static Set<Long> retainOne(Long id) {
        return id == null ? Set.of() : Set.of(id);
    }

    /**
     * 去除根节点 ID 的空值和重复项，再升序排列，使相同根节点集合使用同一缓存键
     *
     * @param rootIds 原始根节点 ID，可为空或包含空值
     * @return {@link List} 规范化列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static List<Long> normalizeRootIds(Collection<Long> rootIds) {
        if (ObjectUtils.isEmpty(rootIds)) {
            return List.of();
        }
        return rootIds.stream().filter(Objects::nonNull).distinct().sorted().toList();
    }

    /**
     * 单次资源条件编译的缓存，相同根节点集合或授权筛选只计算一次
     * <p>
     * 缓存只覆盖当前资源和表别名，不跨 SQL 语句、资源调用或线程共享
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private final class CompileSession {

        /**
         * 按子树类型、规范化根节点及是否包含根节点缓存展开结果
         */
        private final Map<SubtreeKey, Set<Long>> subtreeCache = new HashMap<>();

        /**
         * 按资源编码和筛选 JSON 指纹缓存已编译条件，包含无行结果
         */
        private final Map<AuthorizationFilterKey, SqlCondition> authorizationFilterCache = new HashMap<>();

        /**
         * 规范化组织根节点后展开子树，同一组根节点和 includeSelf 取值只调用一次运行时来源
         *
         * @param rootIds     待展开的组织根节点 ID
         * @param includeSelf 是否保留根节点本身，false 时只返回下级
         * @return {@link Set} 当前租户内有效组织 ID
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-21
         */
        private Set<Long> expandOrganizations(Collection<Long> rootIds, boolean includeSelf) {
            List<Long> normalizedRootIds = normalizeRootIds(rootIds);
            SubtreeKey key = new SubtreeKey(SubtreeKind.ORG, normalizedRootIds, includeSelf);
            return subtreeCache.computeIfAbsent(key,
                ignored -> runtimeProvider.expandOrgIds(normalizedRootIds, includeSelf));
        }

        /**
         * 规范化部门根节点后展开包含自身的子树，相同根节点集合只调用一次运行时来源
         *
         * @param rootIds 待展开的部门根节点 ID
         * @return {@link Set} 当前租户内有效部门及下级 ID
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-21
         */
        private Set<Long> expandDepartments(Collection<Long> rootIds) {
            List<Long> normalizedRootIds = normalizeRootIds(rootIds);
            SubtreeKey key = new SubtreeKey(SubtreeKind.DEPT, normalizedRootIds, true);
            return subtreeCache.computeIfAbsent(key, ignored -> runtimeProvider.expandDeptIds(normalizedRootIds));
        }
    }

    /**
     * 区分组织和部门子树缓存，避免相同数值 ID 在不同归属维度间混用
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private enum SubtreeKind {
        /**
         * 展开组织层级
         */
        ORG,
        /**
         * 展开部门层级
         */
        DEPT
    }

    /**
     * 同次编译内复用子树展开结果的索引键
     *
     * @param kind        组织或部门子树类型
     * @param rootIds     已去重并排序的根节点 ID
     * @param includeSelf 展开结果是否包含根节点自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private record SubtreeKey(SubtreeKind kind, List<Long> rootIds, boolean includeSelf) {
    }

    /**
     * 当前资源编译内的授权筛选缓存键，使用资源编码和完整筛选 JSON
     *
     * @param resourceCode 资源编码
     * @param fingerprint  非空筛选 JSON 指纹，不是摘要哈希
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private record AuthorizationFilterKey(String resourceCode, String fingerprint) {
    }

    /**
     * 角色分支的去重键，按未偏移的 SQL 文本及参数内容判断相等
     * <p>
     * 对象数组参数转为列表，避免相同 ID 数组因引用不同而无法去重
     *
     * @param sql    条件 SQL，参数标记从 0 开始编号
     * @param params 绑定参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private record BranchKey(String sql, List<Object> params) {

        /**
         * 复制参数列表，将对象数组参数转为按内容比较的列表，供角色分支去重
         */
        private BranchKey {
            // 数组参数按内容比较，相同 ID 集合的分支才能去重
            params = Objects.requireNonNullElse(params, List.of()).stream()
                .map(param -> param instanceof Object[] values ? List.of(values) : param)
                .toList();
        }
    }
}
