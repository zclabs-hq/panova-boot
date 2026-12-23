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

package cn.zclabs.panova.bootstrap.migration;

import cn.zclabs.panova.bootstrap.ModuleSources;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeTracked;
import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeTrackingTableCatalog;
import cn.zclabs.panova.modules.sales.infrastructure.persistence.dataobject.SalesOrderDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysFileTemplateDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysTenantDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysTenantPlanDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysTenantUsageDO;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.flywaydb.core.internal.parser.ParsingContext;
import org.flywaydb.core.internal.resource.StringResource;
import org.flywaydb.database.postgresql.PostgreSQLParser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 核对初始化迁移与追踪注解，避免漏装触发器、敏感值泄露和字段顺序漂移
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-05
 */
class ChangeTrackingMigrationTest {

    /**
     * 核心表的版本迁移目录
     */
    private static final Path MIGRATIONS = Path.of("src/main/resources/db/migration");

    /**
     * 覆盖全部行级增删改的 AFTER 触发器及其参数
     */
    private static final Pattern TRIGGER = Pattern.compile(
        "CREATE TRIGGER \\w+ AFTER INSERT OR UPDATE OR DELETE ON (\\w+)\\s+"
            + "FOR EACH ROW EXECUTE FUNCTION log_data_change_capture\\((.*?)\\);?", Pattern.DOTALL);

    /**
     * SQL 字符串参数
     */
    private static final Pattern ARGUMENT = Pattern.compile("'([^']*)'");

    /**
     * 建表语句中的列定义
     */
    private static final Pattern COLUMN = Pattern.compile("^    (\\w+)\\s+", Pattern.MULTILINE);

    @BeforeAll
    static void registerTrackedTables() throws ClassNotFoundException {
        var scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(ChangeTracked.class));
        var assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, SysTenantUsageDO.class);
        for (String basePackage : List.of("cn.zclabs.panova.modules", "cn.zclabs.panova.plugins")) {
            for (var bean : scanner.findCandidateComponents(basePackage)) {
                TableInfoHelper.initTableInfo(assistant, Class.forName(bean.getBeanClassName()));
            }
        }
    }

    @Test
    void migrationsMatchTrackedTablesAndSensitiveColumnPolicies() throws IOException {
        Map<String, List<String>> triggers = new LinkedHashMap<>();
        var parser = new PostgreSQLParser(new FluentConfiguration().placeholderReplacement(false), new ParsingContext());
        for (Path file : listVersionedMigrations()) {
            try (var statements = parser.parse(new StringResource(Files.readString(file)))) {
                while (statements.hasNext()) {
                    String sql = statements.next().getSql();
                    var trigger = TRIGGER.matcher(sql);
                    if (trigger.find()) {
                        List<String> arguments = ARGUMENT.matcher(trigger.group(2)).results()
                            .map(match -> match.group(1)).toList();
                        assertThat(triggers.put(trigger.group(1), arguments)).isNull();
                    }
                }
            }
        }

        var catalog = new ChangeTrackingTableCatalog();
        assertThat(triggers.keySet()).containsExactlyInAnyOrderElementsOf(catalog.trackedTables());
        for (var table : catalog.all()) {
            List<String> arguments = triggers.get(table.tableName());
            assertThat(columns(arguments, 0)).as("%s ignored columns", table.tableName())
                .containsExactlyInAnyOrderElementsOf(table.ignoredColumns());
            assertThat(columns(arguments, 1)).as("%s masked columns", table.tableName())
                .containsExactlyInAnyOrderElementsOf(table.maskedColumns());
        }
    }

    @Test
    void initializationColumnsMatchDoAndAuditOrder() throws IOException {
        assertColumnOrder("sls_order", SalesOrderDO.class);
        assertColumnOrder("sys_file_template", SysFileTemplateDO.class);
        assertColumnOrder("sys_tenant", SysTenantDO.class);
        assertColumnOrder("sys_tenant_plan", SysTenantPlanDO.class);
        assertColumnOrder("sys_tenant_usage", SysTenantUsageDO.class);
    }

    /**
     * 列出核心表及所有已装配业务模块的版本迁移脚本
     *
     * @return {@link List} 按路径排序的版本迁移脚本列表
     * @throws IOException 扫描目录失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    private static List<Path> listVersionedMigrations() throws IOException {
        List<Path> files = new ArrayList<>();
        try (Stream<Path> baseFiles = Files.list(MIGRATIONS)) {
            baseFiles.filter(path -> path.getFileName().toString().startsWith("V")).sorted().forEach(files::add);
        }
        for (Path subRoot : ModuleSources.roots()) {
            if (!Files.exists(subRoot)) {
                continue;
            }
            try (Stream<Path> moduleFiles = Files.walk(subRoot)) {
                moduleFiles.filter(path -> Files.isRegularFile(path)
                    && path.toString().contains("/src/main/resources/db/module-migration/")
                    && path.getFileName().toString().startsWith("V"))
                    .sorted()
                    .forEach(files::add);
            }
        }
        return files;
    }

    /**
     * 核对业务字段与审计字段的相对顺序，排除非持久化属性
     *
     * @param table 表名
     * @param type 数据对象类型
     * @throws IOException 读取脚本失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    static void assertColumnOrder(String table, Class<?> type) throws IOException {
        String marker = "CREATE TABLE %s\n(".formatted(table);
        String migration = null;
        for (Path file : listVersionedMigrations()) {
            String candidate = Files.readString(file);
            if (candidate.contains(marker)) {
                migration = candidate;
                break;
            }
        }
        assertThat(migration).as("table definition for %s", table).isNotNull();
        int start = migration.indexOf(marker);
        int end = migration.indexOf("\n);", start);
        List<String> columns = COLUMN.matcher(migration.substring(start, end)).results()
            .map(match -> match.group(1)).filter(name -> !name.equals("CONSTRAINT")).toList();
        var expected = new ArrayList<String>();
        expected.add("id");
        var info = TableInfoHelper.getTableInfo(type);
        info.getFieldList().stream().filter(field -> field.getField().getDeclaringClass() == type)
            .map(field -> field.getColumn()).forEach(expected::add);
        Set<String> inherited = info.getFieldList().stream()
            .filter(field -> field.getField().getDeclaringClass() != type)
            .map(field -> field.getColumn()).collect(java.util.stream.Collectors.toSet());
        List.of("tenant_id", "created_at", "created_by", "created_by_name", "updated_at", "updated_by",
            "updated_by_name", "version", "deleted").stream().filter(inherited::contains).forEach(expected::add);
        assertThat(columns).as("%s column order", table).containsExactlyElementsOf(expected);
    }

    /**
     * 读取触发器中逗号分隔的忽略列或遮罩列
     *
     * @param arguments 触发器参数
     * @param index 参数位置
     * @return {@link Set} 列名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    private static Set<String> columns(List<String> arguments, int index) {
        if (arguments.size() <= index || arguments.get(index).isBlank()) {
            return Set.of();
        }
        return Set.of(arguments.get(index).split(","));
    }
}
