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

package cn.zclabs.panova.plugins.log.storage.postgres.startup;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeTracked;
import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeTrackingTableCatalog;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.BeanInitializationException;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 启动时核对 {@link ChangeTracked} 与 {@code log_data_change_capture} 触发器
 * 非 PostgreSQL 数据源（单测 H2 等）直接跳过；连接失败中止启动
 * 只读目录，不 {@code CREATE} / {@code DROP} / {@code ENABLE} / {@code DISABLE} 触发器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-17
 */
@Slf4j
@RequiredArgsConstructor
public class ChangeTrackingTriggerChecker implements ApplicationRunner {

    /**
     * 库内采集函数名 log_data_change_capture
     */
    private static final String CAPTURE_FUNCTION = "log_data_change_capture";

    /**
     * JDBC DatabaseMetaData 产品名匹配关键字，取值按驱动返回的词段
     */
    private static final String POSTGRES_PRODUCT_KEYWORD = "postgresql";

    /**
     * JDBC {@code createArrayOf} 的 text 数组类型名
     */
    private static final String JDBC_ARRAY_TYPE_TEXT = "text";

    /**
     * ResultSet 表名列，对应 SQL 别名 table_name
     */
    private static final String RESULT_TABLE_NAME = "table_name";

    /**
     * ResultSet 列名列，对应 information_schema.column_name
     */
    private static final String RESULT_COLUMN_NAME = "column_name";

    /**
     * ResultSet 触发器参数列，对应 pg_trigger.tgargs
     */
    @SuppressWarnings("SpellCheckingInspection")
    private static final String RESULT_TRIGGER_ARGS = "tgargs";

    /**
     * ResultSet 启用模式列，对应 pg_trigger.tgenabled
     */
    @SuppressWarnings("SpellCheckingInspection")
    private static final String RESULT_TRIGGER_ENABLED_MODE = "tgenabled";

    /**
     * ResultSet 类型位列，对应 pg_trigger.tgtype
     */
    @SuppressWarnings("SpellCheckingInspection")
    private static final String RESULT_TRIGGER_TYPE_FLAGS = "tgtype";

    /**
     * {@link #RESULT_TRIGGER_ENABLED_MODE} 的 origin/local 取值 O
     * 启动核对只认这一档，D、R、A 与 null 均不接受
     */
    private static final String TRIGGER_ENABLED_ORIGIN = "O";

    /**
     * {@link #RESULT_TRIGGER_TYPE_FLAGS} 行级位，数值按目录保留
     */
    static final int TRIGGER_TYPE_ROW = 1;

    /**
     * {@link #RESULT_TRIGGER_TYPE_FLAGS} INSERT 位，数值按目录保留
     */
    static final int TRIGGER_TYPE_INSERT = 4;

    /**
     * {@link #RESULT_TRIGGER_TYPE_FLAGS} DELETE 位，数值按目录保留
     */
    static final int TRIGGER_TYPE_DELETE = 8;

    /**
     * {@link #RESULT_TRIGGER_TYPE_FLAGS} UPDATE 位，数值按目录保留
     */
    static final int TRIGGER_TYPE_UPDATE = 16;

    /**
     * {@link #RESULT_TRIGGER_TYPE_FLAGS} BEFORE 位；采集函数 {@code RETURN NULL}，挂成 BEFORE 会跳过业务行操作
     */
    static final int TRIGGER_TYPE_BEFORE = 2;

    /**
     * {@link #RESULT_TRIGGER_TYPE_FLAGS} INSTEAD OF 位，采集函数不支持
     */
    static final int TRIGGER_TYPE_INSTEAD = 64;

    /**
     * 行级 AFTER INSERT/UPDATE/DELETE 位或；正确迁移为 29，BEFORE 为 31，INSTEAD 为 93
     */
    static final int REQUIRED_TRIGGER_TYPE_FLAGS =
        TRIGGER_TYPE_ROW | TRIGGER_TYPE_INSERT | TRIGGER_TYPE_DELETE | TRIGGER_TYPE_UPDATE;

    /**
     * 列出当前 schema 绑定采集函数的触发器及目录列
     */
    private static final String LIST_TRIGGERS_SQL = """
        SELECT c.relname AS table_name, t.tgargs, t.tgtype, t.tgenabled
        FROM pg_trigger t
        JOIN pg_class c ON c.oid = t.tgrelid
        JOIN pg_proc p ON p.oid = t.tgfoid
        JOIN pg_namespace n ON n.oid = c.relnamespace
        WHERE NOT t.tgisinternal
          AND p.proname = ?
          AND n.nspname = current_schema()
        """;

    /**
     * 列出待核表在当前 schema 的列名
     */
    private static final String LIST_COLUMNS_SQL = """
        SELECT table_name, column_name
        FROM information_schema.columns
        WHERE table_schema = current_schema()
          AND table_name = ANY (?)
        """;

    /**
     * 注解登记的变更追踪表目录
     */
    private final ChangeTrackingTableCatalog catalog;

    /**
     * 业务库数据源；非 PostgreSQL 产品名则跳过核对
     */
    private final DataSource dataSource;

    /**
     * Flyway 完成后核对注解与库内触发器
     *
     * @param args 启动参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    @Override
    public void run(@NonNull ApplicationArguments args) {
        try {
            // 1. 只在 PostgreSQL 上核对触发器，测试使用 H2 时跳过
            if (!isPostgres(dataSource)) {
                return;
            }
        } catch (SQLException ex) {
            throw new BeanInitializationException("无法连接数据库，变更追踪触发器校验未执行", ex);
        }

        // 2. 对照代码声明的表和数据库中可用的采集触发器
        List<ChangeTrackingTableCatalog.TrackedTable> annotated = List.copyOf(catalog.all());
        List<DatabaseTrigger> database = loadDatabaseTriggers();
        Comparison comparison = compare(annotated, database);

        // 3. 缺少采集触发器会丢失变更记录，因此直接中止启动
        if (!comparison.missingTriggers().isEmpty()) {
            throw new BeanInitializationException(
                "以下表标注了 @ChangeTracked 但缺少已启用的行级 INSERT/UPDATE/DELETE 触发器：%s"
                    .formatted(String.join(Chars.COMMA_SPACE, comparison.missingTriggers())));
        }

        // 数据库多装了触发器只告警，由部署人员确认是否需要保留
        if (!comparison.extraTriggers().isEmpty()) {
            log.warn("以下表已安装数据变更触发器但 DO 未标注 @ChangeTracked：{}", comparison.extraTriggers());
        }

        // 4. 脱敏列不一致可能泄露原值，不能只告警后继续启动
        if (!comparison.maskedColumnMismatches().isEmpty()) {
            throw new BeanInitializationException("遮罩列与注解不一致，敏感字段可能明文写入 changes：%s"
                .formatted(String.join(Chars.FULL_WIDTH_SEMICOLON, comparison.maskedColumnMismatches())));
        }

        // 5. 核对声明的列是否存在，防止列名拼写错误使脱敏或忽略配置失效
        List<String> unknownColumns = unknownDeclaredColumns(annotated);
        if (!unknownColumns.isEmpty()) {
            throw new BeanInitializationException(
                "变更追踪声明了表上不存在的列：%s".formatted(String.join(Chars.FULL_WIDTH_SEMICOLON, unknownColumns)));
        }

        // 忽略列不一致只影响采集字段的多少，沿用告警后继续启动的处理方式
        comparison.ignoredColumnMismatches().forEach(mismatch -> log.warn("{}", mismatch));
    }

    /**
     * 读取库内捕获触发器参数，只保留 origin/local 启用且事件标志覆盖行级 INSERT、UPDATE 和 DELETE 的行
     *
     * @return {@link List} 库内触发器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    List<DatabaseTrigger> loadDatabaseTriggers() {
        // 1. 按固定采集函数查询触发器，SQL 已限定为当前 schema
        List<DatabaseTrigger> triggers = new ArrayList<>();
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(LIST_TRIGGERS_SQL)) {
            statement.setString(1, CAPTURE_FUNCTION);

            // 2. 只有启用且覆盖行级增删改的触发器，才能满足代码中的采集声明
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    if (!usableCaptureTrigger(
                        resultSet.getString(RESULT_TRIGGER_ENABLED_MODE),
                        resultSet.getInt(RESULT_TRIGGER_TYPE_FLAGS))) {
                        continue;
                    }

                    // 3. TgArgs 存放忽略列与脱敏列，解析后用于逐表比较
                    triggers.add(parseTgArgs(
                        resultSet.getString(RESULT_TABLE_NAME),
                        resultSet.getBytes(RESULT_TRIGGER_ARGS)));
                }
            }
        } catch (SQLException ex) {
            throw new BeanInitializationException("读取数据变更触发器失败", ex);
        }
        return triggers;
    }

    /**
     * 只接受 origin/local 启用、行级 AFTER INSERT/UPDATE/DELETE
     * BEFORE（位 2）和 INSTEAD OF（位 64）必须拒绝：函数固定 {@code RETURN NULL}，BEFORE 会跳过业务 DML
     * 启用模式 D/R/A 仍拒绝
     *
     * @param triggerEnabledMode 启用模式，对应 {@link #RESULT_TRIGGER_ENABLED_MODE}
     * @param triggerTypeFlags   类型位，对应 {@link #RESULT_TRIGGER_TYPE_FLAGS}
     * @return {@code boolean} 启动核对可用为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    static boolean usableCaptureTrigger(String triggerEnabledMode, int triggerTypeFlags) {
        return TRIGGER_ENABLED_ORIGIN.equals(triggerEnabledMode)
            && (triggerTypeFlags & TRIGGER_TYPE_BEFORE) == 0
            && (triggerTypeFlags & TRIGGER_TYPE_INSTEAD) == 0
            && (triggerTypeFlags & REQUIRED_TRIGGER_TYPE_FLAGS) == REQUIRED_TRIGGER_TYPE_FLAGS;
    }

    /**
     * 读数据源产品名，是否含 {@link #POSTGRES_PRODUCT_KEYWORD}
     *
     * @param source 数据源
     * @return {@code boolean} 产品名含 {@link #POSTGRES_PRODUCT_KEYWORD} 为 {@code true}
     * @throws SQLException 连接失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    static boolean isPostgres(DataSource source) throws SQLException {
        try (Connection connection = source.getConnection()) {
            String product = connection.getMetaData().getDatabaseProductName();
            return product != null && product.toLowerCase(Locale.ROOT).contains(POSTGRES_PRODUCT_KEYWORD);
        }
    }

    /**
     * 核对注解列与 information_schema
     * {@code annotated} 为 null 仍按非法输入抛空指针，不改成空列表
     *
     * @param annotated 注解侧
     * @return {@link List} 不存在的列
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    List<String> unknownDeclaredColumns(List<ChangeTrackingTableCatalog.TrackedTable> annotated) {
        if (annotated.isEmpty()) {
            return List.of();
        }

        // 一次读取所有待核表的列，再在内存中比较遮罩列与忽略列
        Map<String, Set<String>> columnsByTable = loadTableColumns(annotated.stream()
            .map(ChangeTrackingTableCatalog.TrackedTable::tableName)
            .toList());

        // 查不到某张表时按空列集合比较，使该表声明的列全部报告为不存在
        return annotated.stream()
            .flatMap(table -> unknownColumns(
                table, columnsByTable.getOrDefault(table.tableName(), Set.of())).stream())
            .toList();
    }

    /**
     * 读表列名
     *
     * @param tableNames 表名
     * @return {@link Map} 表到列集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    private Map<String, Set<String>> loadTableColumns(List<String> tableNames) {
        // 1. 一次查询所有待核表，表名作为 JDBC 数组绑定，不拼接到 SQL 中
        Map<String, Set<String>> columnsByTable = new LinkedHashMap<>();
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(LIST_COLUMNS_SQL)) {
            statement.setArray(1, connection.createArrayOf(JDBC_ARRAY_TYPE_TEXT, tableNames.toArray()));

            // 2. 按表归集列名，后续可直接检查声明的列是否存在
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    columnsByTable
                        .computeIfAbsent(resultSet.getString(RESULT_TABLE_NAME), _ -> new LinkedHashSet<>())
                        .add(resultSet.getString(RESULT_COLUMN_NAME));
                }
            }
        } catch (SQLException ex) {
            throw new BeanInitializationException("读取变更追踪表列失败", ex);
        }
        return columnsByTable;
    }

    /**
     * 对照注解与库内触发器
     *
     * @param annotated 注解侧
     * @param database  库内侧
     * @return {@link Comparison} 对照结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    static Comparison compare(
        Collection<ChangeTrackingTableCatalog.TrackedTable> annotated,
        Collection<DatabaseTrigger> database) {
        // 1. 按表名建对照表，重复表名后值覆盖、首次键位置不变
        Map<String, ChangeTrackingTableCatalog.TrackedTable> annotatedByTable = annotated.stream()
            .collect(LinkedHashMap::new, (map, table) -> map.put(table.tableName(), table), Map::putAll);
        Map<String, DatabaseTrigger> databaseByTable = database.stream()
            .collect(LinkedHashMap::new, (map, trigger) -> map.put(trigger.tableName(), trigger), Map::putAll);

        // 2. 按首次出现顺序收集缺失表与多余表
        List<String> missing = annotatedByTable.keySet().stream()
            .filter(tableName -> !databaseByTable.containsKey(tableName))
            .toList();
        List<String> extra = databaseByTable.keySet().stream()
            .filter(tableName -> !annotatedByTable.containsKey(tableName))
            .toList();

        // 3. 对两侧都有的表对照忽略列与遮罩列
        List<String> ignoredMismatches = new ArrayList<>();
        List<String> maskedMismatches = new ArrayList<>();
        for (Map.Entry<String, ChangeTrackingTableCatalog.TrackedTable> entry : annotatedByTable.entrySet()) {
            DatabaseTrigger trigger = databaseByTable.get(entry.getKey());
            if (trigger == null) {
                continue;
            }
            ChangeTrackingTableCatalog.TrackedTable table = entry.getValue();
            if (!table.ignoredColumns().equals(trigger.ignoredColumns())) {
                ignoredMismatches.add("表 %s 忽略列与注解不一致：注解=%s 触发器=%s"
                    .formatted(table.tableName(), table.ignoredColumns(), trigger.ignoredColumns()));
            }
            if (!table.maskedColumns().equals(trigger.maskedColumns())) {
                maskedMismatches.add("表 %s 遮罩列与注解不一致：注解=%s 触发器=%s"
                    .formatted(table.tableName(), table.maskedColumns(), trigger.maskedColumns()));
            }
        }

        // 4. 对照结束后复制成不可变列表返回
        return new Comparison(
            List.copyOf(missing), List.copyOf(extra), List.copyOf(ignoredMismatches), List.copyOf(maskedMismatches));
    }

    /**
     * 注解声明了但表上不存在的列
     *
     * @param table    注解侧
     * @param existing 表上真实列名
     * @return {@link List} 不存在的列说明
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    static List<String> unknownColumns(ChangeTrackingTableCatalog.TrackedTable table, Set<String> existing) {
        return List.copyOf(Stream.concat(
            table.ignoredColumns().stream()
                .filter(column -> !existing.contains(column))
                .map(column -> "表 %s 忽略列 %s 不存在".formatted(table.tableName(), column)),
            table.maskedColumns().stream()
                .filter(column -> !existing.contains(column))
                .map(column -> "表 %s 遮罩列 %s 不存在".formatted(table.tableName(), column))
        ).toList());
    }

    /**
     * 把 {@code pg_trigger.tgargs} 的空字节分隔参数拆成忽略列与遮罩列
     *
     * @param tableName 表名
     * @param tgargs    触发器参数
     * @return {@link DatabaseTrigger} 库内参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    static DatabaseTrigger parseTgArgs(String tableName, byte[] tgargs) {
        List<String> args = splitNullSeparated(tgargs);
        Set<String> ignored = columnsOf(args.isEmpty() ? Chars.EMPTY : args.getFirst());
        Set<String> masked = args.size() < 2 ? Set.of() : columnsOf(args.get(1));
        return new DatabaseTrigger(tableName, ignored, masked);
    }

    /**
     * 按触发器相同规则拆逗号列名：只删空格，不 trim
     * 整串为空或只有空白字符时视为无列；分段只丢空串，制表符 token 保留
     *
     * @param csv 逗号分隔列名
     * @return {@link Set} 列名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    static Set<String> columnsOf(String csv) {
        if (!StringUtils.isNotBlank(csv)) {
            return Set.of();
        }
        return Set.copyOf(Arrays.stream(csv.replace(Chars.SPACE, Chars.EMPTY).split(Chars.COMMA))
            .filter(StringUtils::isNotEmpty)
            .collect(Collectors.toCollection(TreeSet::new)));
    }

    /**
     * 拆 PostgreSQL {@code tgargs} 的 \\0 分隔字节
     *
     * @param tgargs 原始参数
     * @return {@link List} 参数片段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    static List<String> splitNullSeparated(byte[] tgargs) {
        if (ArrayUtils.isEmpty(tgargs)) {
            return List.of();
        }
        List<String> args = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < tgargs.length; i++) {
            if (tgargs[i] == 0) {
                args.add(new String(tgargs, start, i - start, StandardCharsets.UTF_8));
                start = i + 1;
            }
        }
        if (start < tgargs.length) {
            args.add(new String(tgargs, start, tgargs.length - start, StandardCharsets.UTF_8));
        }
        return args;
    }

    /**
     * 库内一条捕获触发器
     *
     * @param tableName      表名
     * @param ignoredColumns 忽略列
     * @param maskedColumns  遮罩列
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    record DatabaseTrigger(String tableName, Set<String> ignoredColumns, Set<String> maskedColumns) {
    }

    /**
     * 对照结果
     *
     * @param missingTriggers         有注解无触发器
     * @param extraTriggers           有触发器无注解
     * @param ignoredColumnMismatches 忽略列不一致
     * @param maskedColumnMismatches  遮罩列不一致
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    record Comparison(
        List<String> missingTriggers,
        List<String> extraTriggers,
        List<String> ignoredColumnMismatches,
        List<String> maskedColumnMismatches) {
    }
}
