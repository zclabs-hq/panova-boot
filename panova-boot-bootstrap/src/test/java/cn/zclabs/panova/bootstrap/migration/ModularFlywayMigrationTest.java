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
import cn.zclabs.panova.infrastructure.persistence.flyway.ModuleFlywayMigrationConfiguration;
import cn.zclabs.panova.infrastructure.persistence.flyway.ModuleFlywayMigrationRunner;
import cn.zclabs.panova.infrastructure.persistence.flyway.ModuleMigrationDescriptor;
import cn.zclabs.panova.plugins.job.scheduler.bridge.JobBridgeAutoConfiguration;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.CoreMigrationType;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.flywaydb.core.internal.parser.ParsingContext;
import org.flywaydb.core.internal.resource.StringResource;
import org.flywaydb.core.internal.sqlscript.SqlStatementIterator;
import org.flywaydb.database.postgresql.PostgreSQLParser;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.type.filter.AssignableTypeFilter;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.json.JsonMapper;

import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

/**
 * 验证分模块 Flyway 迁移的顺序执行、历史表隔离、精确脚本集合、种子数据及各模块脚本可独立解析
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-18
 */
class ModularFlywayMigrationTest {

    /**
     * 核心测试脚本集合（按执行顺序）
     */
    private static final List<String> BASE_TEST_SCRIPTS = List.of(
        "V1.0.0_1__init_base.sql",
        "V1.0.0_2__seed_base.sql",
        "R__base_capture_stub.sql");

    /**
     * 核心测试种子写入的编码规则
     */
    private static final List<String> BASE_CODE_RULES = List.of("system.announcement");

    /**
     * 核心测试种子写入的消息模板
     */
    private static final List<String> BASE_MESSAGE_TEMPLATES = List.of("auth.identity-changed");

    @Test
    void baseMigrationRunsIndependentlyInPostgresMode() throws Exception {
        verifyMigrations(List.of(), installedSpecs(), "base-only");
    }

    @Test
    void allInstalledModulesMigrateWithIsolatedHistories() throws Exception {
        var specs = installedSpecs();
        verifyMigrations(specs, List.of(), "assembled-all");
        for (var removed : specs) {
            var remaining = specs.stream().filter(spec -> !spec.equals(removed)).toList();
            verifyMigrations(remaining, List.of(removed), "without-" + removed.module());
        }
    }

    @Test
    void productionDescriptorsAndSplitScriptsAreIsolatedAndParseCleanly() throws Exception {
        var specs = installedSpecs();
        var specMap = specs.stream().collect(Collectors.toMap(ModuleMigrationSpec::module, spec -> spec));
        var descriptors = installedDescriptors();
        Set<String> diskModules = discoverMigrationDirectories();
        assertThat(diskModules)
            .as("every db/module-migration/<module> directory must declare a matching descriptor and spec")
            .containsExactlyInAnyOrderElementsOf(specMap.keySet());

        ModuleFlywayMigrationRunner productionRunner = new ModuleFlywayMigrationRunner(descriptors);
        assertThat(productionRunner.descriptors())
            .extracting(ModuleMigrationDescriptor::module)
            .containsExactlyElementsOf(specs.stream().map(ModuleMigrationSpec::module).toList());
        assertThat(productionRunner.descriptors())
            .allSatisfy(descriptor -> assertThat(descriptor.locations())
                .containsExactly("classpath:db/module-migration/" + descriptor.module()));

        // 核心迁移脚本与数据变更触发器不得引用可选业务模块的表
        Path baseDir = Path.of("src/main/resources/db/migration");
        String baseSchema = Files.readString(Path.of(baseDir.toString(), "V1.0.0_1__init_schema.sql"));
        String baseSeed = Files.readString(Path.of(baseDir.toString(), "V1.0.0_2__seed_data.sql"));
        String repeatableCapture = Files.readString(Path.of(baseDir.toString(), "R__log_data_change_capture.sql"));

        assertThat(Files.exists(Path.of(baseDir.toString(), "V1.0.0_3__sales_order.sql"))).isFalse();
        assertThat(Files.exists(Path.of(baseDir.toString(), "V1.0.0_3__add_sys_menu_plugin_id.sql"))).isFalse();
        assertThat(baseSchema).contains("plugin_id             VARCHAR(64)", "COMMENT ON COLUMN sys_menu.plugin_id");
        for (String sql : List.of(baseSchema, baseSeed, repeatableCapture)) {
            assertThat(sql).doesNotContain("xxl_job_", "wf_", "open_app", "sls_order");
        }
        assertThat(baseSeed).doesNotContain("'sales.order'", "'workflow.oa'", "'workflow.instance'", "'job.task.failed'", "'workflow.approval'");

        // 用 Flyway 的 PostgreSQL 解析器逐个解析核心表及已装入模块的生产脚本
        List<Path> productionScripts = new ArrayList<>(List.of(
            Path.of(baseDir.toString(), "V1.0.0_1__init_schema.sql"),
            Path.of(baseDir.toString(), "V1.0.0_2__seed_data.sql"),
            Path.of(baseDir.toString(), "V1.0.0_3__expand_session_client_region.sql"),
            Path.of(baseDir.toString(), "R__log_data_change_capture.sql")));
        for (Path root : ModuleSources.roots()) {
            Path dir = Path.of(root.toString(), "src/main/resources/db/module-migration");
            if (Files.isDirectory(dir)) {
                try (Stream<Path> files = Files.walk(dir)) {
                    files.filter(file -> file.toString().endsWith(".sql")).forEach(productionScripts::add);
                }
            }
        }
        PostgreSQLParser parser = new PostgreSQLParser(
            new FluentConfiguration().placeholderReplacement(false), new ParsingContext());
        for (Path script : productionScripts) {
            assertThat(Files.exists(script)).as("migration file exists: %s", script).isTrue();
            try (SqlStatementIterator statements = parser.parse(new StringResource(Files.readString(script)))) {
                assertThat(statements.hasNext()).as("parsed statements in %s", script).isTrue();
                while (statements.hasNext()) {
                    assertThat(statements.next().getSql()).isNotBlank();
                }
            }
        }

        // 扫描 classpath:db/migration 时只应找到核心表的脚本，各模块目录须与契约声明的脚本集合精确一致
        JdbcDataSource scanSource = new JdbcDataSource();
        scanSource.setURL("jdbc:h2:mem:real-scan-" + UUID.randomUUID() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        scanSource.setUser("sa");
        JdbcTemplate scanJdbc = new JdbcTemplate(scanSource);
        try {
            Flyway realBaseScanner = Flyway.configure()
                .dataSource(scanSource)
                .locations("classpath:db/migration")
                .load();
            assertThat(Arrays.stream(realBaseScanner.info().all()).map(MigrationInfo::getScript).toList())
                .containsExactlyInAnyOrder(
                    "V1.0.0_1__init_schema.sql",
                    "V1.0.0_2__seed_data.sql",
                    "V1.0.0_3__expand_session_client_region.sql",
                    "R__log_data_change_capture.sql");
            for (ModuleMigrationDescriptor descriptor : productionRunner.descriptors()) {
                ModuleMigrationSpec spec = specMap.get(descriptor.module());
                assertThat(descriptor.order()).as("迁移顺序 %s", spec.module()).isEqualTo(spec.order());
                Flyway realModuleScanner = Flyway.configure()
                    .dataSource(scanSource)
                    .locations(descriptor.locations().toArray(String[]::new))
                    .load();
                assertThat(Arrays.stream(realModuleScanner.info().all()).map(MigrationInfo::getScript).toList())
                    .as("production scripts for module %s", descriptor.module())
                    .containsExactlyInAnyOrderElementsOf(spec.productionScripts());
            }
        } finally {
            scanJdbc.execute("SHUTDOWN");
        }
    }

    @Test
    void validatesInvalidAndDuplicateDescriptorsAndJobBridgeConditions() {
        assertThatIllegalArgumentException().isThrownBy(() ->
            new ModuleFlywayMigrationRunner(List.of(() -> "INVALID-NAME")));
        assertThatIllegalStateException().isThrownBy(() ->
            new ModuleFlywayMigrationRunner(List.of(() -> "job_bridge", () -> "job_bridge")));
        assertThatIllegalArgumentException().isThrownBy(() ->
            new ModuleFlywayMigrationRunner(List.of(new ModuleMigrationDescriptor() {
                @Override
                public String module() {
                    return "sales";
                }

                @Override
                public List<String> locations() {
                    return List.of("classpath:db/migration/sales");
                }
            })));

        // 关闭插件开关时不装配 job-bridge 自动配置
        new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(JobBridgeAutoConfiguration.class))
            .withPropertyValues("panova.plugins.job-bridge.enabled=false")
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).doesNotHaveBean(JobBridgeAutoConfiguration.class);
            });
    }

    private List<ModuleMigrationSpec> installedSpecs() throws Exception {
        var mapper = JsonMapper.builder().build();
        var resources = new PathMatchingResourcePatternResolver().getResources("classpath*:db/test-migration/*/expected.json");
        List<ModuleMigrationSpec> specs = new ArrayList<>();
        for (var resource : resources) {
            try (var input = resource.getInputStream()) {
                var spec = mapper.readValue(input, ModuleMigrationSpec.class);
                assertThat(resource.getURL().getPath()).endsWith("/" + spec.module() + "/expected.json");
                assertThat(spec.testScripts()).isNotEmpty();
                assertThat(spec.productionScripts()).isNotEmpty();
                specs.add(spec);
            }
        }
        specs.sort(Comparator.comparingInt(ModuleMigrationSpec::order));
        assertThat(specs).extracting(ModuleMigrationSpec::order).doesNotHaveDuplicates();
        assertThat(specs).extracting(ModuleMigrationSpec::module).doesNotHaveDuplicates().contains("job_bridge", "sales");
        return specs;
    }

    private void verifyMigrations(List<ModuleMigrationSpec> installed,
                                  List<ModuleMigrationSpec> removed,
                                  String prefix) {
        var expectedModuleOrder = installed.stream().map(ModuleMigrationSpec::module).toList();
        ApplicationContextRunner runner = baseRunner(prefix)
            .withUserConfiguration(ModuleFlywayMigrationConfiguration.class);
        for (ModuleMigrationSpec spec : installed.reversed()) {
            runner = runner.withBean(spec.module(), ModuleMigrationDescriptor.class,
                () -> testDescriptor(spec.module(), spec.order()));
        }
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(DataSource.class);

            ModuleFlywayMigrationRunner migrationRunner = context.getBean(ModuleFlywayMigrationRunner.class);
            assertThat(migrationRunner.descriptors())
                .extracting(ModuleMigrationDescriptor::module)
                .containsExactlyElementsOf(expectedModuleOrder);

            DataSource source = context.getBean(DataSource.class);
            JdbcTemplate jdbc = new JdbcTemplate(source);
            try {
                assertThat(tableExists(jdbc, "flyway_schema_history")).isTrue();
                assertThat(tableExists(jdbc, "sys_dict")).isTrue();
                assertThat(tableExists(jdbc, "xxl_job_info")).isFalse();
                Flyway baseFlyway = context.getBean(Flyway.class);
                assertThat(appliedSqlScripts(baseFlyway))
                    .containsExactlyElementsOf(BASE_TEST_SCRIPTS);

                TreeSet<String> expectedRules = new TreeSet<>(BASE_CODE_RULES);
                TreeSet<String> expectedTemplates = new TreeSet<>(BASE_MESSAGE_TEMPLATES);
                for (ModuleMigrationSpec spec : installed) {
                    assertThat(appliedSqlScripts(moduleFlyway(source, spec.module())))
                        .as("applied test scripts for %s", spec.module())
                        .containsExactlyElementsOf(spec.testScripts());
                    verifyModuleData(jdbc, spec, true);
                    expectedRules.addAll(spec.codeRules());
                    expectedTemplates.addAll(spec.messageTemplates());
                }
                removed.forEach(spec -> verifyModuleData(jdbc, spec, false));

                assertThat(jdbc.queryForList("SELECT rule_code FROM sys_code_rule ORDER BY rule_code", String.class))
                    .containsExactlyElementsOf(expectedRules);
                assertThat(jdbc.queryForList("SELECT code FROM sys_message_template ORDER BY code", String.class))
                    .containsExactlyElementsOf(expectedTemplates);

                // 再次执行应校验通过且不重复写入历史记录
                migrationRunner.migrate(baseFlyway);
                assertThat(appliedSqlScripts(baseFlyway)).containsExactlyElementsOf(BASE_TEST_SCRIPTS);
                for (ModuleMigrationSpec spec : installed) {
                    assertThat(appliedSqlScripts(moduleFlyway(source, spec.module())))
                        .containsExactlyElementsOf(spec.testScripts());
                }
            } finally {
                jdbc.execute("SHUTDOWN");
            }
        });
    }

    private List<ModuleMigrationDescriptor> installedDescriptors() throws ReflectiveOperationException {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AssignableTypeFilter(ModuleMigrationDescriptor.class));
        List<ModuleMigrationDescriptor> found = new ArrayList<>();
        for (var bean : scanner.findCandidateComponents("cn.zclabs.panova")) {
            Class<? extends ModuleMigrationDescriptor> type =
                Class.forName(bean.getBeanClassName()).asSubclass(ModuleMigrationDescriptor.class);
            if (!type.isMemberClass()) {
                found.add(type.getConstructor().newInstance());
            }
        }
        // 逆序传入，验证生产迁移运行器能按声明顺序重排
        found.sort(Comparator.comparingInt(ModuleMigrationDescriptor::order).reversed());
        return found;
    }

    private void verifyModuleData(JdbcTemplate jdbc, ModuleMigrationSpec spec, boolean installed) {
        String history = ModuleFlywayMigrationRunner.HISTORY_TABLE_PREFIX + spec.module();
        assertThat(tableExists(jdbc, history)).as(history).isEqualTo(installed);
        for (String table : spec.tables()) {
            assertThat(tableExists(jdbc, table)).as(table).isEqualTo(installed);
        }
        for (String dict : spec.dicts()) {
            assertThat(dictCount(jdbc, dict)).as(dict).isEqualTo(installed ? 1 : 0);
        }
        for (var item : spec.dictItems()) {
            assertThat(dictItemCount(jdbc, item)).as("字典项 %s", item).isEqualTo(installed ? 1 : 0);
        }
    }

    private Set<String> discoverMigrationDirectories() throws Exception {
        Set<String> modules = new TreeSet<>();
        for (Path root : ModuleSources.roots()) {
            Path dir = Path.of(root.toString(), "src/main/resources/db/module-migration");
            if (Files.isDirectory(dir)) {
                try (Stream<Path> children = Files.list(dir)) {
                    children.filter(Files::isDirectory)
                        .map(path -> path.getFileName().toString())
                        .forEach(modules::add);
                }
            }
        }
        return modules;
    }

    private ApplicationContextRunner baseRunner(String prefix) {
        String dbName = prefix + "-" + UUID.randomUUID();
        return new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DataSourceAutoConfiguration.class, FlywayAutoConfiguration.class))
            .withPropertyValues(
                "spring.datasource.url=jdbc:h2:mem:" + dbName + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
                "spring.datasource.username=sa",
                "spring.datasource.driver-class-name=org.h2.Driver",
                "spring.flyway.enabled=true",
                "spring.flyway.locations=classpath:db/test-migration/base",
                "spring.flyway.baseline-on-migrate=true",
                "spring.flyway.baseline-version=0",
                "spring.flyway.validate-on-migrate=true");
    }

    private boolean tableExists(JdbcTemplate jdbc, String tableName) {
        Integer count = jdbc.queryForObject(
            "SELECT count(*) FROM information_schema.tables WHERE lower(table_name) = ?",
            Integer.class,
            tableName.toLowerCase());
        return count != null && count > 0;
    }

    private Integer dictCount(JdbcTemplate jdbc, String dictCode) {
        return jdbc.queryForObject("SELECT count(*) FROM sys_dict WHERE code = ?", Integer.class, dictCode);
    }

    private Integer dictItemCount(JdbcTemplate jdbc, ModuleMigrationSpec.DictItemExpectation item) {
        return jdbc.queryForObject(
            "SELECT count(*) FROM sys_dict_item WHERE dict_code = ? AND val = ?",
            Integer.class,
            item.dictCode(),
            item.value());
    }

    private Flyway moduleFlyway(DataSource dataSource, String module) {
        return Flyway.configure()
            .dataSource(dataSource)
            .locations("classpath:db/test-migration/" + module)
            .table(ModuleFlywayMigrationRunner.HISTORY_TABLE_PREFIX + module)
            .load();
    }

    private List<String> appliedSqlScripts(Flyway flyway) {
        return Arrays.stream(flyway.info().applied())
            .filter(info -> info.getType() == CoreMigrationType.SQL)
            .map(MigrationInfo::getScript)
            .toList();
    }

    private static ModuleMigrationDescriptor testDescriptor(String module, int order) {
        return new ModuleMigrationDescriptor() {
            @Override
            public String module() {
                return module;
            }

            @Override
            public int order() {
                return order;
            }

            @Override
            public List<String> locations() {
                return List.of("classpath:db/test-migration/" + module);
            }
        };
    }
}
