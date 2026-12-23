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

package cn.zclabs.panova.infrastructure.datascope.write;

import cn.zclabs.panova.common.context.DataScopeContext;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.datascope.DataScopeInnerInterceptor;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceRegistry;
import com.baomidou.mybatisplus.core.metadata.TableFieldInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.inner.InnerInterceptor;
import com.google.common.collect.Lists;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.insert.Insert;
import net.sf.jsqlparser.statement.update.Update;
import net.sf.jsqlparser.statement.update.UpdateSet;
import org.apache.commons.lang3.StringUtils;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.SqlCommandType;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * 登记受控 INSERT 和修改归属、授权筛选列的 UPDATE，在提交前复查 WRITE 权限，越权时回滚
 * 复查按资源和主键分批计数，须有实际事务、事务同步及资源 DO 参数
 * UNSCOPED 跳过；涉及受控表的 SQL 在上下文缺失或解析失败时由 {@link DataScopeInnerInterceptor} 拒绝执行
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Slf4j
@RequiredArgsConstructor
public class DataScopeWriteVerifyInnerInterceptor implements InnerInterceptor {

    /**
     * 每批复查的主键数量上限，用于控制单次计数查询的数据量
     */
    static final int RECHECK_CHUNK_SIZE = 1000;

    /**
     * UPDATE 分析缓存的清理阈值，新增结果时缓存已达到阈值就清空后重新记录
     */
    private static final int MAX_CACHED_UPDATE_SQL = 2048;

    /**
     * 根据写入目标表查找受控资源及其 DO、归属列和授权筛选字段
     */
    private final DataResourceRegistry dataResourceRegistry;

    /**
     * 执行当前事务中的批量语句，并按当前数据范围上下文统计主键命中数
     */
    private final DataScopeRowCounter rowCounter;

    /**
     * 按 Mapper 语句 ID 缓存目标资源，非受控表也以空 Optional 缓存，解析失败不缓存
     * <p>
     * 缓存依赖同一语句 ID 始终写入同一目标表，不适用于在同一语句中动态切换目标表
     */
    private final Map<String, Optional<DataResourceMetadata>> resourceByStatement = new ConcurrentHashMap<>();

    /**
     * 按完整 UPDATE SQL 文本缓存是否需要复查，SET 组合变化时重新分析
     * SQL 不能解析为 UPDATE 时记录为需要复查，达到容量阈值时清空缓存
     */
    private final Map<String, Boolean> controlledUpdateBySql = new ConcurrentHashMap<>();

    /**
     * 按资源编码缓存参与 WRITE 判断的物理列，包括归属列和已映射的授权筛选字段
     */
    private final Map<String, Set<String>> controlledColumnsByResource = new ConcurrentHashMap<>();

    /**
     * 在写入前登记受控 INSERT 和修改受控列的 UPDATE，主键留待提交前读取
     * UNSCOPED 跳过，缺失上下文时交由数据范围拦截器拒绝执行
     *
     * @param executor  当前 MyBatis 执行器，本方法不直接使用
     * @param ms        当前 Mapper 语句配置，用于识别命令类型和目标资源
     * @param parameter 写入参数，用于生成 SQL 并提取资源 DO
     * @throws BizException 待登记的写入不在实际事务中、未开启事务同步或无法提取资源 DO 时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    @Override
    public void beforeUpdate(Executor executor, MappedStatement ms, Object parameter) {
        // 1. 只处理 INSERT 和 UPDATE，显式豁免或缺少上下文时不登记
        SqlCommandType type = ms.getSqlCommandType();
        if (type != SqlCommandType.INSERT && type != SqlCommandType.UPDATE) {
            return;
        }
        // 不为豁免写入登记回调，缺少上下文时由数据范围拦截器负责拒绝受控 SQL
        DataScopeContext context = DataScopeContextHolder.get();
        if (context == null || context.isUnscoped() || dataResourceRegistry.tableNames().isEmpty()) {
            return;
        }

        // 2. 确定目标资源，分析 UPDATE 是否涉及参与权限判断的列
        DataResourceMetadata resource = targetResource(ms, parameter);
        if (resource == null) {
            return;
        }
        // 未修改受控列的 UPDATE 只需由数据范围拦截器校验旧值范围
        if (type == SqlCommandType.UPDATE && !changesControlledColumns(resource, ms.getBoundSql(parameter).getSql())) {
            return;
        }

        // 3. 登记资源 DO 引用，提交前再读取主键并检查写入后的权限
        enqueue(ms, resource, parameter);
    }

    /**
     * 按 Mapper 语句 ID 缓存目标资源，非受控表也缓存空结果
     * SQL 解析失败时不缓存；涉及受控表时由数据范围拦截器拒绝执行
     *
     * @param ms        当前 Mapper 语句配置，缓存以其语句 ID 为键
     * @param parameter 用于生成当前 SQL 的语句参数
     * @return {@link DataResourceMetadata} 目标资源；目标不是受控表或解析失败时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private DataResourceMetadata targetResource(MappedStatement ms, Object parameter) {
        // 1. 复用当前 Mapper 语句的资源查询结果，包括未登记为受控资源的结果
        Optional<DataResourceMetadata> cached = resourceByStatement.get(ms.getId());
        if (cached != null) {
            return cached.orElse(null);
        }

        // 2. 解析本次写入的 SQL，解析失败不缓存，涉及受控表时由数据范围拦截器拒绝执行
        Statement statement = parse(ms.getBoundSql(parameter).getSql());
        if (statement == null) {
            return null;
        }

        // 3. 根据写入目标表查找资源，再按 Mapper 语句 ID 缓存结果
        Table table = switch (statement) {
            case Insert insert -> insert.getTable();
            case Update update -> update.getTable();
            default -> null;
        };
        Optional<DataResourceMetadata> resource = Optional.ofNullable(table)
            .flatMap(target -> dataResourceRegistry.findByTableName(target.getName()));
        resourceByStatement.put(ms.getId(), resource);
        return resource.orElse(null);
    }

    /**
     * 判断 UPDATE 是否需要提交前复查，并按 SQL 文本复用分析结果
     * <p>
     * SET 命中任一受控列时需要复查；SQL 不能解析为 UPDATE 时也按需要复查处理
     *
     * @param resource 目标资源
     * @param sql      当前 UPDATE SQL 文本
     * @return {@code boolean} 修改了受控列或无法确认语句为 UPDATE 时为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private boolean changesControlledColumns(DataResourceMetadata resource, String sql) {
        Boolean cached = controlledUpdateBySql.get(sql);
        if (cached != null) {
            return cached;
        }
        // SQL 无法解析为 UPDATE 时要求复查，不把解析失败视为无需校验
        boolean changes = !(parse(sql) instanceof Update update) || assignedColumns(update)
            .anyMatch(controlledColumnsByResource.computeIfAbsent(resource.code(),
                ignored -> controlledColumns(resource))::contains);
        if (controlledUpdateBySql.size() >= MAX_CACHED_UPDATE_SQL) {
            controlledUpdateBySql.clear();
        }
        controlledUpdateBySql.put(sql, changes);
        return changes;
    }

    /**
     * 将资源 DO 引用加入当前事务，提交前读取回填主键并复查，只注册一次回调
     * 缺少实际事务、事务同步或资源 DO 时拒绝写入
     *
     * @param ms        当前 Mapper 语句配置，用于记录拒绝原因
     * @param resource  目标资源及其 DO 类型
     * @param parameter 写入参数，可包含嵌套 Map、集合和对象数组
     * @throws BizException 没有实际事务、事务同步或可提取的资源 DO 时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private void enqueue(MappedStatement ms, DataResourceMetadata resource, Object parameter) {
        // 1. 确保写入处于实际事务中且已开启事务同步，复查失败时才能回滚
        if (!TransactionSynchronizationManager.isActualTransactionActive()
            || !TransactionSynchronizationManager.isSynchronizationActive()) {
            throw deny(ms.getId(), "写入受控资源需要事务");
        }

        // 2. 从写入参数中提取资源 DO，按对象身份去重，避免同一参数的多个别名重复登记
        Set<Object> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        List<Object> written = entities(parameter, resource.entityType(), visited).toList();
        if (written.isEmpty()) {
            throw deny(ms.getId(), "参数中没有可确定主键的资源 DO");
        }

        // 3. 以拦截器实例为键绑定事务资源，同一事务复用待复查集合和同步回调
        PendingWrites pending = (PendingWrites) TransactionSynchronizationManager.getResource(this);
        if (pending == null) {
            pending = new PendingWrites(this, rowCounter);
            TransactionSynchronizationManager.bindResource(this, pending);
            TransactionSynchronizationManager.registerSynchronization(pending);
        }
        pending.add(resource, written);
    }

    /**
     * 递归展开参数 Map、集合和对象数组，只提取指定类型的资源 DO
     * <p>
     * 按对象身份跳过重复引用和循环容器，不通过反射遍历其他对象的字段
     *
     * @param value      当前参数或容器成员，可为空
     * @param entityType 资源 DO 类型
     * @param visited    本次遍历共享的对象身份集合，由调用方以 IdentityHashMap 创建
     * @return {@link Stream} 去除重复引用的资源 DO；没有匹配对象时为空流
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static Stream<Object> entities(Object value, Class<?> entityType, Set<Object> visited) {
        if (value == null || !visited.add(value)) {
            return Stream.empty();
        }
        return switch (value) {
            case Map<?, ?> map -> map.values().stream().flatMap(item -> entities(item, entityType, visited));
            case Collection<?> items -> items.stream().flatMap(item -> entities(item, entityType, visited));
            case Object[] items -> Stream.of(items).flatMap(item -> entities(item, entityType, visited));
            default -> entityType.isInstance(value) ? Stream.of(value) : Stream.empty();
        };
    }

    /**
     * 收集归属列和授权筛选列，供 UPDATE 的 SET 列匹配
     * 授权筛选列依赖实体映射，映射缺失时只返回已知归属列
     *
     * @param resource 数据资源
     * @return {@link Set} 去除标识符引号并转为小写的列名集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static Set<String> controlledColumns(DataResourceMetadata resource) {
        // 1. 收集资源支持的归属人、组织和部门列，未声明的列不参与 UPDATE 判断
        Set<String> columns = new HashSet<>();
        Stream.of(resource.ownerColumn(), resource.orgColumn(), resource.deptColumn())
            .filter(StringUtils::isNotBlank)
            .map(DataScopeWriteVerifyInnerInterceptor::normalize)
            .forEach(columns::add);

        // 2. 将授权筛选属性映射为普通字段的物理列，与归属列合并去重
        TableInfo tableInfo = TableInfoHelper.getTableInfo(resource.entityType());
        if (tableInfo != null) {
            tableInfo.getFieldList().stream()
                .filter(field -> resource.filterFields().contains(field.getProperty()))
                .map(TableFieldInfo::getColumn)
                .map(DataScopeWriteVerifyInnerInterceptor::normalize)
                .forEach(columns::add);
        }
        return Set.copyOf(columns);
    }

    /**
     * 提取 UPDATE 的 SET 列并规范化，用于与受控列集合匹配
     *
     * @param update UPDATE 语句
     * @return {@link Stream} 规范化后的列名；没有 SET 列表时为空流
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static Stream<String> assignedColumns(Update update) {
        List<UpdateSet> sets = Objects.requireNonNullElse(update.getUpdateSets(), List.of());
        return sets.stream()
            .flatMap(set -> set.getColumns().stream())
            .map(Column::getColumnName)
            .map(DataScopeWriteVerifyInnerInterceptor::normalize);
    }

    /**
     * 解析 SQL，语法解析失败时返回空结果，由调用方决定是否登记和复查
     *
     * @param sql 原始 SQL
     * @return {@link Statement} 解析后的语句；发生 {@link JSQLParserException} 时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static Statement parse(String sql) {
        try {
            return CCJSqlParserUtil.parse(sql);
        } catch (JSQLParserException exception) {
            return null;
        }
    }

    /**
     * 去掉列名两端的双引号或反引号，再按 Locale.ROOT 转为小写
     *
     * @param column 非空列名
     * @return {@link String} 规范化列名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static String normalize(String column) {
        return StringUtils.strip(column, "\"`").toLowerCase(Locale.ROOT);
    }

    /**
     * 记录 Mapper 语句 ID 和拒绝原因，返回统一的数据范围异常
     *
     * @param statementId 被拒绝的 Mapper 语句 ID
     * @param reason      可写入日志的拒绝原因，调用方须避免包含敏感参数或原始 SQL
     * @return {@link BizException} 数据范围拒绝异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static BizException deny(String statementId, String reason) {
        log.warn("数据范围写入复查拒绝, statementId={}, reason={}", statementId, reason);
        return BizException.of(ResultCode.DATA_SCOPE_RUNTIME_DENIED);
    }

    /**
     * 保存当前事务待复查的 DO 引用，提交前执行批量语句后读取主键并复查
     * 事务挂起、恢复和结束时同步管理绑定，避免集合跨事务复用
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    static final class PendingWrites implements TransactionSynchronization {

        /**
         * 在事务资源中绑定、挂起和恢复本集合时使用的键
         */
        private final Object resourceKey;

        /**
         * 执行当前事务中的批量语句，并在指定的数据范围上下文中统计记录数
         */
        private final DataScopeRowCounter rowCounter;

        /**
         * 按资源首次登记顺序保存待复查 DO，同一资源内按对象身份去重
         * DO 的遍历顺序不固定，提交前读取主键后还会按主键去重
         */
        private final Map<DataResourceMetadata, Set<Object>> entitiesByResource = new LinkedHashMap<>();

        /**
         * 创建事务级待复查集合，资源绑定和同步回调注册由写入登记流程完成
         *
         * @param resourceKey 用于绑定和解绑本集合的事务资源键
         * @param rowCounter  当前事务的批量语句执行及记录计数组件
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-21
         */
        PendingWrites(Object resourceKey, DataScopeRowCounter rowCounter) {
            this.resourceKey = resourceKey;
            this.rowCounter = rowCounter;
        }

        /**
         * 按资源登记 DO 引用，不提前读取主键，同一对象的重复登记只保留一次
         *
         * @param resource 数据资源
         * @param entities 本次写入参数中提取的资源 DO
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-21
         */
        void add(DataResourceMetadata resource, Collection<Object> entities) {
            entitiesByResource.computeIfAbsent(resource,
                ignored -> Collections.newSetFromMap(new IdentityHashMap<>())).addAll(entities);
        }

        /**
         * 提交前按当前权限上下文执行批量语句并复查 WRITE 范围，异常交由事务管理器回滚
         *
         * @param readOnly 框架传入的只读事务标记，本组件仍复查已登记的写入
         * @throws BizException 数据范围上下文不完整、无法确定主键或存在越权记录时
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-21
         */
        @Override
        public void beforeCommit(boolean readOnly) {
            // 1. 执行批量写入并完成主键回填，使复查能够读取实际写入的记录
            rowCounter.flushStatements();

            // 2. 计数查询显式使用 WRITE 规则，校验写入后的归属和授权筛选字段
            DataResourceMetadata violated = DataScopeContextHolder.callWithWriteRules(this::firstViolatedResource);

            // 3. 复查失败时抛出异常，由事务管理器回滚本次事务的全部写入
            if (violated != null) {
                log.warn("数据范围写入复查拒绝, resource={}, reason=写入后的记录不在 WRITE 范围内", violated.code());
                throw BizException.of(ResultCode.DATA_SCOPE_RUNTIME_DENIED);
            }
        }

        /**
         * 按登记顺序返回首个无法确定主键或包含越权记录的资源，发现失败后不再复查后续资源
         *
         * @return {@link DataResourceMetadata} 未通过复查的资源；全部通过时为 {@code null}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-21
         */
        private DataResourceMetadata firstViolatedResource() {
            for (Map.Entry<DataResourceMetadata, Set<Object>> entry : entitiesByResource.entrySet()) {
                // 1. 读取并去重当前资源的主键，任一主键无法确定时拒绝提交
                List<Long> ids = keys(entry.getKey(), entry.getValue());
                if (ids == null) {
                    return entry.getKey();
                }

                // 2. 分批复查该资源的记录，任一批次越权时停止后续检查
                for (List<Long> chunk : Lists.partition(ids, RECHECK_CHUNK_SIZE)) {
                    if (!withinScope(entry.getKey(), chunk)) {
                        return entry.getKey();
                    }
                }
            }
            return null;
        }

        /**
         * 按实体映射读取数值型主键并去重，无法确定任一主键时返回 {@code null}
         *
         * @param resource 数据资源
         * @param entities 已登记的资源 DO 引用，主键在调用时读取
         * @return {@link List} 去重后的主键；无法确定任一主键时为 {@code null}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-21
         */
        private static List<Long> keys(DataResourceMetadata resource, Set<Object> entities) {
            TableInfo tableInfo = TableInfoHelper.getTableInfo(resource.entityType());
            if (tableInfo == null || tableInfo.getKeyProperty() == null) {
                return null;
            }

            Set<Long> ids = new LinkedHashSet<>();
            for (Object entity : entities) {
                if (!(tableInfo.getPropertyValue(entity, tableInfo.getKeyProperty()) instanceof Number key)) {
                    return null;
                }
                ids.add(key.longValue());
            }

            return List.copyOf(ids);
        }

        /**
         * 比较本批主键在 WRITE 范围内与当前租户内的命中数，相等即通过
         * 全部命中时省略补查，已不存在的记录不影响结果；逻辑删除是否排除取决于计数查询
         *
         * @param resource 数据资源
         * @param chunk    本批去重后的主键
         * @return {@code boolean} 当前租户内可被计数查询命中的记录都符合 WRITE 规则时为 {@code true}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-21
         */
        private boolean withinScope(DataResourceMetadata resource, List<Long> chunk) {
            // 1. 全部主键均命中 WRITE 范围时直接通过，无需再次查询
            long visible = rowCounter.countByIds(resource, chunk);
            if (visible == chunk.size()) {
                return true;
            }

            // 2. 补查仅关闭数据范围，仍按当前租户计数，用于区分越权记录和未命中的主键
            long existing = DataScopeContextHolder.callUnscoped(() -> rowCounter.countByIds(resource, chunk));
            return visible == existing;
        }

        /**
         * 当前事务挂起时移除资源绑定，使 REQUIRES_NEW 等新事务建立自己的待复查集合
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-21
         */
        @Override
        public void suspend() {
            TransactionSynchronizationManager.unbindResourceIfPossible(resourceKey);
        }

        /**
         * 外层事务恢复时重新绑定原集合，后续写入继续登记到该事务
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-21
         */
        @Override
        public void resume() {
            TransactionSynchronizationManager.bindResource(resourceKey, this);
        }

        /**
         * 事务完成后移除资源绑定，避免线程复用时将本集合带入后续事务
         *
         * @param status 事务完成状态，提交、回滚或状态未知时均执行解绑
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-21
         */
        @Override
        public void afterCompletion(int status) {
            TransactionSynchronizationManager.unbindResourceIfPossible(resourceKey);
        }
    }
}
